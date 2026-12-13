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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Queue and duel lifecycle. Called from several region threads, so shared state is concurrent. */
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
    private final Set<UUID> pending = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Map<UUID, Duel> duels = new java.util.concurrent.ConcurrentHashMap<>();
    /** Off-hand items that are swapped out for a moment while the crystal pop plays. */
    private final Map<UUID, org.bukkit.inventory.ItemStack> popBackup = new java.util.concurrent.ConcurrentHashMap<>();
    /** Arena searches in progress. Each may load chunks, so only a few run at once. */
    private final java.util.concurrent.atomic.AtomicInteger searching = new java.util.concurrent.atomic.AtomicInteger();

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
    private synchronized void match() {
        Settings s = plugin.settings();
        World world = null;
        for (int made = 0; made < s.maxMatches && searching.get() < s.maxSearches; made++) {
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
            searching.incrementAndGet();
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
        searching.updateAndGet(n -> Math.max(0, n - 1));
        // A player who quit while searching was already removed from pending.
        boolean aWaiting = pending.remove(a);
        boolean bWaiting = pending.remove(b);
        Player one = plugin.getServer().getPlayer(a);
        Player two = plugin.getServer().getPlayer(b);
        boolean aReady = aWaiting && one != null && !one.isDead();
        boolean bReady = bWaiting && two != null && !two.isDead();
        if (!aReady || !bReady || first == null) {
            // Keep whoever is still here in the queue instead of dropping them.
            if (first == null) {
                tell(a, "no-location");
                tell(b, "no-location");
            }
            if (aReady) requeue(one);
            if (bReady) requeue(two);
            return;
        }
        Duel duel = new Duel(a, b, first.clone().add(5, 0, 0), plugin.settings().countdown);
        // Registered before any state is saved, so the recovery sweep leaves both players alone.
        duels.put(a, duel);
        duels.put(b, duel);
        matchFound(one, two);
        matchFound(two, one);
        // The pop plays first and the teleport follows, because a world change cancels the animation.
        // At least 8 ticks, so the real off-hand item is back before the inventory snapshot is taken.
        long delay = Math.max(8, plugin.getConfig().getInt("match-delay-ticks", 30));
        plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task -> {
            Player p1 = plugin.getServer().getPlayer(a);
            Player p2 = plugin.getServer().getPlayer(b);
            // A player who quit meanwhile already ended the duel; enter() checks that.
            if (p1 != null) enter(duel, p1, first);
            if (p2 != null) enter(duel, p2, second);
        }, delay);
    }

    /**
     * Totem-style pop with an end crystal when a queue match is found. The client plays the totem animation with
     * the item in a hand that has death protection, so for three ticks the off hand holds a totem that uses the
     * end crystal model. The real item is put back right after (and on quit).
     */
    private void matchFound(Player player, Player opponent) {
        plugin.sched().entity(player, () -> {
            Settings s = plugin.settings();
            Compat.title(player, s.message("match-title"), s.message("match-subtitle", "player", opponent.getName()));
            player.sendMessage(s.prefixed("match-subtitle", "player", opponent.getName()));
            try {
                org.bukkit.inventory.ItemStack fake = new org.bukkit.inventory.ItemStack(org.bukkit.Material.TOTEM_OF_UNDYING);
                fake.setData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL,
                        net.kyori.adventure.key.Key.key("minecraft:end_crystal"));
                org.bukkit.inventory.ItemStack original = player.getInventory().getItemInOffHand().clone();
                if (popBackup.putIfAbsent(player.getUniqueId(), original) != null) return;
                player.getInventory().setItemInOffHand(fake);
                plugin.sched().entityLater(player, () -> player.playEffect(org.bukkit.EntityEffect.TOTEM_RESURRECT), 1L);
                plugin.sched().entityLater(player, () -> restorePop(player), 4L);
            } catch (Throwable t) {
                restorePop(player);
                plugin.getLogger().warning("Crystal pop failed: " + t);
            }
        });
    }

    /** Puts the real off-hand item back after the crystal pop. Safe to call more than once. */
    public void restorePop(Player player) {
        org.bukkit.inventory.ItemStack original = popBackup.remove(player.getUniqueId());
        if (original != null) player.getInventory().setItemInOffHand(original);
    }

    private void requeue(Player player) {
        plugin.sched().entity(player, () -> join(player));
    }

    private void enter(Duel duel, Player player, Location location) {
        plugin.sched().entity(player, () -> {
            if (duel.over) return;
            player.closeInventory();
            player.leaveVehicle();
            if (!snapshots.save(player)) {
                end(duel, null);
                return;
            }
            prepare(player, location);
        }, () -> end(duel, null));
    }

    @SuppressWarnings("deprecation")
    private void prepare(Player p, Location location) {
        Settings s = plugin.settings();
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
        p.teleportAsync(location);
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
        recover();
    }

    /**
     * Gives back any saved state whose duel is over. Folia does not reliably fire respawn events,
     * so dead losers are picked up here.
     */
    private void recover() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (snapshots.has(player) && !duels.containsKey(player.getUniqueId())) restore(player);
        }
    }

    private void announce(Duel duel, UUID id, Settings s) {
        Player p = plugin.getServer().getPlayer(id);
        Player other = plugin.getServer().getPlayer(duel.opponent(id));
        if (p == null || other == null) return;
        int seconds = duel.countdown;
        plugin.sched().entity(p, () -> {
            Compat.title(p, s.message("count-title", "seconds", seconds),
                    s.message("count-subtitle", "player", other.getName()));
            Compat.sound(p, plugin.getConfig().getString("sounds.countdown.modern"),
                    plugin.getConfig().getString("sounds.countdown.legacy"));
        });
    }

    private void fight(UUID id, Settings s) {
        Player p = plugin.getServer().getPlayer(id);
        if (p != null) plugin.sched().entity(p, () -> Compat.title(p, s.message("fight-title"), ""));
    }

    /**
     * Ends a duel. winnerId is null for a draw or cancellation: everything is restored. With a winner and
     * keep-inventory off, the loser dies for real (their items drop) and the winner keeps what they carry
     * and may loot for a few seconds before going back.
     */
    void end(Duel duel, UUID winnerId) {
        if (!duel.claimEnd()) return;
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
        reward(winnerId, loserId, duel.elapsed);
        if (winner != null) {
            duel.winner = winnerId;
            duel.loot = s.lootSeconds;
        } else {
            duels.remove(winnerId);
            cleanup(duel);
        }
        // Dying runs through the death listener, which keeps the drops. Already dead players are left alone.
        if (loser == null) {
            duels.remove(loserId);
        } else {
            plugin.sched().entity(loser, () -> {
                if (!loser.isDead() && loser.getHealth() > 0) loser.setHealth(0.0);
                duels.remove(loserId);
            }, () -> duels.remove(loserId));
        }
    }

    /** Looting is over: clean the arena and send the winner back with what they have. */
    private synchronized void closeLoot(Duel duel) {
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
        // Dead players are restored after they respawn (or on their next join).
        if (player == null) return;
        plugin.sched().entity(player, () -> {
            if (!player.isDead() && player.getHealth() > 0) snapshots.restore(player);
        });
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
        if (reason == null) plugin.sched().entity(winner, () -> plugin.tiers().recordWin(winner, winnerData, loserData));
        else winner.sendMessage(s.prefixed("not-counted", "reason", reason));
    }

    /**
     * Puts every changed block back and removes leftovers. Each chunk is handled by the region that
     * owns it, a few hundred blocks per tick at most.
     */
    private void cleanup(Duel duel) {
        if (!plugin.isEnabled()) return;
        List<BlockState> states;
        synchronized (duel.placed) {
            states = new ArrayList<>(duel.placed.values());
            duel.placed.clear();
        }
        Collections.reverse(states);
        World world = duel.center.getWorld();
        Map<Long, List<BlockState>> chunks = new java.util.LinkedHashMap<>();
        for (BlockState state : states) {
            long key = ((long) (state.getX() >> 4) << 32) | ((state.getZ() >> 4) & 0xffffffffL);
            chunks.computeIfAbsent(key, k -> new ArrayList<>()).add(state);
        }
        int queued = 0;
        for (List<BlockState> list : chunks.values()) {
            BlockState head = list.get(0);
            plugin.sched().regionLater(world, head.getX() >> 4, head.getZ() >> 4, () -> {
                for (BlockState state : list) state.update(true, false);
            }, 1L + queued / 150);
            queued += list.size();
        }
        int cx = duel.center.getBlockX() >> 4;
        int cz = duel.center.getBlockZ() >> 4;
        for (int x = cx - CLEANUP_CHUNKS; x <= cx + CLEANUP_CHUNKS; x++) {
            for (int z = cz - CLEANUP_CHUNKS; z <= cz + CLEANUP_CHUNKS; z++) {
                int chunkX = x;
                int chunkZ = z;
                plugin.sched().region(world, chunkX, chunkZ, () -> {
                    if (!world.isChunkLoaded(chunkX, chunkZ)) return;
                    Chunk chunk = world.getChunkAt(chunkX, chunkZ);
                    for (Entity entity : chunk.getEntities()) {
                        if ((entity instanceof EnderCrystal || entity instanceof Item)
                                && duel.near(entity.getLocation())) {
                            entity.remove();
                        }
                    }
                });
            }
        }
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
        searching.set(0);
        for (Player player : plugin.getServer().getOnlinePlayers()) restore(player);
    }
}
