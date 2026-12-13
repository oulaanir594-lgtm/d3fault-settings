package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.util.Compat;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Queue and duel lifecycle. Mutated on the main thread only; queued() is safe anywhere. */
public final class DuelManager {
    public static final int NOT_FIGHTING = 0, OFFERED = 1, ACCEPTED = 2;
    private static final long DRAW_OFFER_MILLIS = 30000L;
    /** Chunks around the arena centre that are searched for leftover crystals and items. */
    private static final int CLEANUP_CHUNKS = 6;

    private final TierPlugin plugin;
    private final SnapshotStore snapshots;
    private final KitService kits;
    private final SafeLocationFinder finder;
    private final Set<UUID> queue = Collections.synchronizedSet(new LinkedHashSet<UUID>());
    private final Set<UUID> pending = new HashSet<>();
    private final Map<UUID, Duel> duels = new HashMap<>();
    /** Arena searches in progress. Each may load chunks, so only a few run at once. */
    private int searching;

    public DuelManager(TierPlugin plugin) {
        this.plugin = plugin;
        this.snapshots = new SnapshotStore(plugin);
        this.kits = new KitService(plugin);
        this.finder = new SafeLocationFinder(plugin);
    }

    public boolean queued(UUID id) { return queue.contains(id); }
    public int queueSize() { return queue.size(); }
    Duel duel(UUID id) { return duels.get(id); }
    SnapshotStore snapshots() { return snapshots; }

    /** True when somebody is in the queue or waiting for an arena. Main thread. */
    boolean hasWaiting() { return !queue.isEmpty() || !pending.isEmpty(); }

    boolean anyDuel() { return !duels.isEmpty(); }

    /** The duel whose arena contains this spot, or null. Cheap when no duel is running. */
    Duel arenaAt(Location at) {
        if (duels.isEmpty()) return null;
        for (Duel duel : duels.values()) {
            if (duel.near(at)) return duel;
        }
        return null;
    }

    /** Players still waiting: in the queue, or matched while the arena is being searched. Main thread. */
    List<UUID> waiting() {
        List<UUID> result;
        synchronized (queue) {
            result = new ArrayList<>(queue);
        }
        result.addAll(pending);
        return result;
    }

    List<Duel> active() { return new ArrayList<>(new HashSet<>(duels.values())); }

    public void join(Player player) {
        Settings s = plugin.settings();
        UUID id = player.getUniqueId();
        if (queue.contains(id) || pending.contains(id) || duels.containsKey(id)
                || snapshots.has(player) || player.isDead()) {
            player.sendMessage(s.prefixed("already"));
            return;
        }
        queue.add(id);
        player.sendMessage(s.prefixed("joined"));
        match();
    }

    public void leave(Player player) {
        boolean removed = queue.remove(player.getUniqueId());
        player.sendMessage(plugin.settings().prefixed(removed ? "left" : "not-queued"));
    }

    /** Admin: hand out the duel kit. Refused for players in a duel or without room to be safe. */
    public boolean giveKit(Player player) {
        if (duels.containsKey(player.getUniqueId()) || snapshots.has(player)) return false;
        for (org.bukkit.inventory.ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() != org.bukkit.Material.AIR) return false;
        }
        kits.give(player);
        return true;
    }

    /** The player gives up; the opponent wins. */
    public boolean forfeit(Player player) {
        Duel duel = duels.get(player.getUniqueId());
        if (duel == null || duel.over) return false;
        end(duel, duel.opponent(player.getUniqueId()));
        return true;
    }

    /** Admin cancel without a winner. */
    public boolean forceEnd(Player player) {
        Duel duel = duels.get(player.getUniqueId());
        if (duel == null) return false;
        abort(duel);
        return true;
    }

    /** /draw: offer a draw, or accept the opponent's offer (valid for 30 seconds). */
    public int draw(Player player) {
        UUID me = player.getUniqueId();
        Duel duel = duels.get(me);
        if (duel == null || duel.over) return NOT_FIGHTING;
        long now = System.currentTimeMillis();
        if (duel.drawOffer != null && !duel.drawOffer.equals(me) && now - duel.drawTime < DRAW_OFFER_MILLIS) {
            end(duel, null);
            return ACCEPTED;
        }
        duel.drawOffer = me;
        duel.drawTime = now;
        Player other = plugin.getServer().getPlayer(duel.opponent(me));
        if (other != null) other.sendMessage(plugin.settings().prefixed("draw-offered", "player", player.getName()));
        return OFFERED;
    }

    public boolean fighting(UUID id) { return duels.containsKey(id); }
    public int duelCount() { return duels.size() / 2; }

    // ---------------------------------------------------------------- queue

    /** Starts as many matches as the limits allow. The waiting player at the front gets the closest tier. */
    private void match() {
        Settings s = plugin.settings();
        World world = null;
        for (int made = 0; made < s.maxMatches && searching < s.maxSearches; made++) {
            UUID[] pair = pollPair();
            if (pair == null) return;
            if (world == null) {
                world = plugin.getServer().getWorld(s.duelWorld);
                if (world == null) world = plugin.getServer().getWorlds().get(0);
            }
            UUID a = pair[0];
            UUID b = pair[1];
            pending.add(a);
            pending.add(b);
            searching++;
            tell(a, "searching");
            tell(b, "searching");
            finder.find(world, (first, second) -> start(a, b, first, second));
        }
    }

    private UUID[] pollPair() {
        synchronized (queue) {
            if (queue.size() < 2) return null;
            Iterator<UUID> it = queue.iterator();
            UUID a = it.next();
            int wanted = order(a);
            UUID best = null;
            int bestGap = Integer.MAX_VALUE;
            for (int i = 0; i < 40 && it.hasNext(); i++) {
                UUID candidate = it.next();
                int gap = Math.abs(order(candidate) - wanted);
                if (gap < bestGap) {
                    best = candidate;
                    bestGap = gap;
                    if (gap == 0) break;
                }
            }
            queue.remove(a);
            queue.remove(best);
            return new UUID[]{a, best};
        }
    }

    private int order(UUID id) {
        PlayerData data = plugin.data().find(id);
        return data == null || data.tier() == null ? -1 : data.tier().ordinal();
    }

    private void tell(UUID id, String key) {
        Player player = plugin.getServer().getPlayer(id);
        if (player != null) player.sendMessage(plugin.settings().prefixed(key));
    }

    private void start(UUID a, UUID b, Location first, Location second) {
        if (searching > 0) searching--;
        // A player who quit while searching was already removed from pending.
        boolean aWaiting = pending.remove(a);
        boolean bWaiting = pending.remove(b);
        Player one = plugin.getServer().getPlayer(a);
        Player two = plugin.getServer().getPlayer(b);
        boolean aReady = aWaiting && one != null && !one.isDead();
        boolean bReady = bWaiting && two != null && !two.isDead();
        if (!aReady || !bReady) {
            if (aReady) join(one);
            if (bReady) join(two);
            return;
        }
        if (first == null) {
            // No arena found: keep both in the queue instead of dropping them.
            tell(a, "no-location");
            tell(b, "no-location");
            join(one);
            join(two);
            return;
        }
        one.closeInventory();
        two.closeInventory();
        one.leaveVehicle();
        two.leaveVehicle();
        if (!snapshots.save(one)) return;
        if (!snapshots.save(two)) {
            snapshots.restore(one);
            return;
        }
        Duel duel = new Duel(a, b, first.clone().add(5, 0, 0), plugin.settings().countdown);
        prepare(one, first);
        prepare(two, second);
        duels.put(a, duel);
        duels.put(b, duel);
    }

    @SuppressWarnings("deprecation")
    private void prepare(Player p, Location location) {
        Settings s = plugin.settings();
        p.teleport(location);
        p.setGameMode(GameMode.SURVIVAL);
        p.setFlying(false);
        p.setAllowFlight(false);
        SnapshotStore.clearEffects(p);
        // A kit that is handed out and then kept would be free loot, so real losses always use own gear.
        boolean own = s.useOwnKit || !s.keepInventory;
        if (!own) {
            p.getInventory().clear();
            p.getInventory().setArmorContents(new org.bukkit.inventory.ItemStack[4]);
            kits.give(p);
        }
        p.setHealth(p.getMaxHealth());
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setFireTicks(0);
        p.updateInventory();
    }

    // ---------------------------------------------------------------- running duels

    /** Once per second. */
    public void tick() {
        Settings s = plugin.settings();
        for (Duel duel : active()) {
            if (duel.over) {
                if (duel.winner != null && --duel.loot <= 0) closeLoot(duel);
                continue;
            }
            if (duel.countdown > 0) {
                announce(duel, duel.first, s);
                announce(duel, duel.second, s);
                duel.countdown--;
                continue;
            }
            if (duel.elapsed == 0) {
                fight(duel.first, s);
                fight(duel.second, s);
            }
            if (++duel.elapsed > s.timeout) end(duel, null);
        }
        match();
    }

    private void announce(Duel duel, UUID id, Settings s) {
        Player p = plugin.getServer().getPlayer(id);
        Player other = plugin.getServer().getPlayer(duel.opponent(id));
        if (p == null || other == null) return;
        Compat.title(p, s.message("count-title", "seconds", duel.countdown),
                s.message("count-subtitle", "player", other.getName()));
        Compat.sound(p, plugin.getConfig().getString("sounds.countdown.modern"),
                plugin.getConfig().getString("sounds.countdown.legacy"));
    }

    private void fight(UUID id, Settings s) {
        Player p = plugin.getServer().getPlayer(id);
        if (p != null) Compat.title(p, s.message("fight-title"), "");
    }

    /**
     * Ends a duel. winnerId is null for a draw or cancellation: everything is restored. With a winner and
     * keep-inventory off, the loser dies for real (their items drop) and the winner keeps what they carry
     * and may loot for a few seconds before going back.
     */
    void end(Duel duel, UUID winnerId) {
        if (duel.over) return;
        duel.over = true;
        duel.finished = true;
        Settings s = plugin.settings();
        if (winnerId == null || s.keepInventory) {
            duels.remove(duel.first);
            duels.remove(duel.second);
            Player one = plugin.getServer().getPlayer(duel.first);
            Player two = plugin.getServer().getPlayer(duel.second);
            cleanup(duel);
            // Restore before rewards so titles and toasts appear after the teleport.
            restore(one);
            restore(two);
            if (winnerId == null) {
                tell(duel.first, "draw");
                tell(duel.second, "draw");
            } else {
                reward(winnerId, duel.opponent(winnerId), duel.elapsed);
            }
            return;
        }
        UUID loserId = duel.opponent(winnerId);
        Player winner = plugin.getServer().getPlayer(winnerId);
        Player loser = plugin.getServer().getPlayer(loserId);
        snapshots.markNoItems(winnerId);
        snapshots.markNoItems(loserId);
        // Dying runs through the death listener, which keeps the drops. Already dead players are left alone.
        if (loser != null && !loser.isDead() && loser.getHealth() > 0) loser.setHealth(0.0);
        duels.remove(loserId);
        reward(winnerId, loserId, duel.elapsed);
        if (winner != null) {
            duel.winner = winnerId;
            duel.loot = s.lootSeconds;
        } else {
            duels.remove(winnerId);
            cleanup(duel);
        }
    }

    /** Looting is over: clean the arena and send the winner back with what they have. */
    private void closeLoot(Duel duel) {
        UUID id = duel.winner;
        if (id == null) return;
        duel.winner = null;
        duels.remove(id);
        cleanup(duel);
        restore(plugin.getServer().getPlayer(id));
    }

    private void abort(Duel duel) {
        if (duel.over) closeLoot(duel);
        else end(duel, null);
    }

    private void restore(Player player) {
        // Dead players are restored when they respawn (or on their next join).
        if (player != null && !player.isDead() && player.getHealth() > 0) snapshots.restore(player);
    }

    private void reward(UUID winnerId, UUID loserId, int elapsed) {
        Settings s = plugin.settings();
        Player winner = plugin.getServer().getPlayer(winnerId);
        Player loser = plugin.getServer().getPlayer(loserId);
        if (winner == null || loser == null) return;
        PlayerData winnerData = plugin.data().get(winner);
        PlayerData loserData = plugin.data().get(loser);
        winner.sendMessage(s.prefixed("won", "player", loser.getName()));
        loser.sendMessage(s.prefixed("lost", "player", winner.getName()));
        String reason = elapsed < s.minDuelSeconds ? "the duel was too short"
                : plugin.tiers().antiFarm().reject(winner, loser);
        if (reason == null) plugin.tiers().recordWin(winner, winnerData, loserData);
        else winner.sendMessage(s.prefixed("not-counted", "reason", reason));
    }

    /** Puts every changed block back (spread over several ticks when there are many) and removes leftovers. */
    private void cleanup(Duel duel) {
        List<BlockState> states = new ArrayList<>(duel.placed.values());
        Collections.reverse(states);
        duel.placed.clear();
        restoreBlocks(states);
        World world = duel.center.getWorld();
        int cx = duel.center.getBlockX() >> 4;
        int cz = duel.center.getBlockZ() >> 4;
        for (int x = cx - CLEANUP_CHUNKS; x <= cx + CLEANUP_CHUNKS; x++) {
            for (int z = cz - CLEANUP_CHUNKS; z <= cz + CLEANUP_CHUNKS; z++) {
                if (!world.isChunkLoaded(x, z)) continue;
                Chunk chunk = world.getChunkAt(x, z);
                for (Entity entity : chunk.getEntities()) {
                    if ((entity instanceof EnderCrystal || entity instanceof Item) && duel.near(entity.getLocation())) {
                        entity.remove();
                    }
                }
            }
        }
    }

    private void restoreBlocks(List<BlockState> states) {
        if (states.size() <= 150 || !plugin.isEnabled()) {
            for (BlockState state : states) state.update(true, false);
            return;
        }
        Iterator<BlockState> it = states.iterator();
        BukkitTask[] task = new BukkitTask[1];
        task[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (int i = 0; i < 150 && it.hasNext(); i++) it.next().update(true, false);
            if (!it.hasNext()) task[0].cancel();
        }, 1L, 1L);
    }

    void quit(Player player) {
        UUID id = player.getUniqueId();
        queue.remove(id);
        pending.remove(id);
        Duel duel = duels.get(id);
        if (duel == null) return;
        if (duel.over) {
            if (id.equals(duel.winner)) closeLoot(duel);
            return;
        }
        // Leaving during the countdown cancels the duel. Leaving after it started is a loss.
        if (!plugin.settings().keepInventory && duel.countdown > 0) end(duel, null);
        else end(duel, duel.opponent(id));
    }

    public void cancelAll() {
        for (Duel duel : active()) abort(duel);
        queue.clear();
        pending.clear();
        searching = 0;
        for (Player player : plugin.getServer().getOnlinePlayers()) restore(player);
    }
}
