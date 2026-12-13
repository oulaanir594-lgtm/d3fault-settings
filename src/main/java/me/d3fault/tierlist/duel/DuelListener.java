package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.util.Compat;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Duel rules. Arenas are open world like a random teleport queue: blocks can be broken and placed, and
 * respawn anchors and crystals explode. Every changed block is remembered and put back when the duel ends.
 * Most handlers return immediately when no duel is running.
 */
public final class DuelListener implements Listener {
    private static final BlockFace[] FACES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH,
            BlockFace.EAST, BlockFace.WEST};
    private final TierPlugin plugin;

    public DuelListener(TierPlugin plugin) { this.plugin = plugin; }

    private Duel duel(Player player) { return plugin.duels().duel(player.getUniqueId()); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (plugin.data().find(p.getUniqueId()) != null) plugin.data().get(p);
        plugin.duels().snapshots().joined(p);
        later(p);
    }

    /** Recovers a saved state (after a crash, a death or a disconnect). Nothing is scheduled without one. */
    private void later(Player p) {
        if (!plugin.duels().snapshots().has(p)) return;
        plugin.sched().entityLater(p, () -> {
            if (p.isOnline() && !p.isDead() && duel(p) == null) plugin.duels().snapshots().restore(p);
        }, 1L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.duels().restorePop(e.getPlayer());
        plugin.duels().quit(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        later(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        Duel duel = duel(p);
        if (duel != null) {
            e.setDeathMessage(null);
            if (plugin.settings().keepInventory) {
                e.getDrops().clear();
                e.setDroppedExp(0);
                e.setKeepInventory(true);
                e.setKeepLevel(true);
            } else {
                // A real death, even if the server has the keepInventory rule on.
                e.setKeepInventory(false);
                e.setKeepLevel(false);
            }
            plugin.duels().end(duel, duel.opponent(p.getUniqueId()));
        } else if (p.getKiller() != null && p.getKiller() != p && duel(p.getKiller()) == null) {
            plugin.tiers().recordNormalKill(p.getKiller(), p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player) || !plugin.duels().anyDuel()) return;
        Player attacker = null;
        if (e instanceof EntityDamageByEntityEvent) {
            Entity source = ((EntityDamageByEntityEvent) e).getDamager();
            if (source instanceof Player) attacker = (Player) source;
            else if (source instanceof Projectile && ((Projectile) source).getShooter() instanceof Player) {
                attacker = (Player) ((Projectile) source).getShooter();
            }
        }
        Duel attacking = attacker == null ? null : duel(attacker);
        Player victim = (Player) e.getEntity();
        Duel duel = duel(victim);
        if (attacker != null && attacker != victim && duel != attacking) {
            e.setCancelled(true);
            return;
        }
        if (duel == null) return;
        if (duel.countdown > 0 || duel.finished) {
            e.setCancelled(true);
            return;
        }
        // Keep-inventory mode ends the duel just before a lethal hit so nobody dies. Otherwise death is real.
        if (plugin.settings().keepInventory && e.getFinalDamage() >= victim.getHealth() && !holdsTotem(victim)) {
            e.setCancelled(true);
            duel.finished = true;
            plugin.sched().entityLater(victim,
                    () -> plugin.duels().end(duel, duel.opponent(victim.getUniqueId())), 1L);
        }
    }

    @SuppressWarnings("deprecation")
    private boolean holdsTotem(Player p) {
        if (!Compat.atLeast(1, 11, 0)) return false;
        return isTotem(p.getInventory().getItemInMainHand()) || isTotem(p.getInventory().getItemInOffHand());
    }

    private boolean isTotem(ItemStack item) {
        return item != null && item.getType().name().startsWith("TOTEM");
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null || (from.getX() == to.getX() && from.getZ() == to.getZ())) return;
        if (!plugin.duels().anyDuel()) return;
        Duel duel = duel(e.getPlayer());
        if (duel == null || duel.countdown <= 0) return;
        Location back = from.clone();
        back.setYaw(to.getYaw());
        back.setPitch(to.getPitch());
        e.setTo(back);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (!plugin.duels().anyDuel()) return;
        Duel duel = duel(e.getPlayer());
        if (duel != null && (duel.countdown > 0 || leavesItemBehind(e.getItem()))) e.setCancelled(true);
    }

    /** Items that become entities would stay in the world after the duel. */
    private static boolean leavesItemBehind(ItemStack item) {
        if (item == null) return false;
        String name = item.getType().name();
        return name.equals("ARMOR_STAND") || name.endsWith("ITEM_FRAME") || name.equals("PAINTING")
                || name.contains("MINECART") || name.contains("BOAT") || name.endsWith("_RAFT")
                || name.endsWith("SPAWN_EGG") || name.equals("MONSTER_EGG");
    }

    @EventHandler
    public void onInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (plugin.duels().anyDuel() && duel(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onArmorStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent e) {
        if (plugin.duels().anyDuel() && duel(e.getPlayer()) != null) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- blocks

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!plugin.duels().anyDuel()) return;
        Duel duel = duel(e.getPlayer());
        Location at = e.getBlock().getLocation();
        if (duel == null) {
            if (plugin.duels().arenaAt(at) != null) e.setCancelled(true);
            return;
        }
        if (duel.countdown > 0 || !duel.near(at)) {
            e.setCancelled(true);
            return;
        }
        if (duel.placed.containsKey(at)) return;
        if (duel.placed.size() >= plugin.settings().maxChangedBlocks) {
            e.setCancelled(true);
            return;
        }
        duel.placed.put(at, e.getBlockReplacedState());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!plugin.duels().anyDuel()) return;
        Duel duel = duel(e.getPlayer());
        Block block = e.getBlock();
        if (duel == null) {
            if (plugin.duels().arenaAt(block.getLocation()) != null) e.setCancelled(true);
            return;
        }
        Settings s = plugin.settings();
        if (duel.countdown > 0 || !canChange(duel, block, s) || !duel.track(block, s.maxChangedBlocks)) {
            e.setCancelled(true);
            return;
        }
        // Doors, plants and attached blocks fall with it, so the neighbours are remembered too.
        for (BlockFace face : FACES) duel.track(block.getRelative(face), s.maxChangedBlocks);
        // Natural drops would be free items on top of the restored block.
        if (Compat.atLeast(1, 12, 0)) e.setDropItems(false);
    }

    private static boolean canChange(Duel duel, Block block, Settings s) {
        Location at = block.getLocation();
        return duel.near(at) && (s.breakBlocks || duel.placed.containsKey(at));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (plugin.duels().anyDuel() && protect(e.getLocation(), e.blockList())) e.setYield(0f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (plugin.duels().anyDuel() && protect(e.getBlock().getLocation(), e.blockList())) e.setYield(0f);
    }

    /** Crystals and respawn anchors may destroy blocks inside an arena; they are remembered and restored. */
    private boolean protect(Location at, List<Block> blocks) {
        Duel duel = plugin.duels().arenaAt(at);
        if (duel == null) return false;
        Settings s = plugin.settings();
        for (Iterator<Block> it = blocks.iterator(); it.hasNext(); ) {
            Block block = it.next();
            if (!canChange(duel, block, s) || !duel.track(block, s.maxChangedBlocks)) it.remove();
        }
        return true;
    }

    /** Falling sand and gravel changing the world. */
    @EventHandler(ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent e) {
        Duel duel = plugin.duels().arenaAt(e.getBlock().getLocation());
        if (duel != null && !duel.track(e.getBlock(), plugin.settings().maxChangedBlocks)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (plugin.duels().arenaAt(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (plugin.duels().arenaAt(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (plugin.duels().arenaAt(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (plugin.duels().anyDuel() && duel(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (plugin.duels().anyDuel() && duel(e.getPlayer()) != null) e.setCancelled(true);
    }

    // ---------------------------------------------------------------- items and commands

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (plugin.duels().anyDuel() && duel(e.getPlayer()) != null) e.setCancelled(true);
    }

    /** Only the winner may pick things up, and only once the fight is decided. */
    @EventHandler
    @SuppressWarnings("deprecation")
    public void onPickup(PlayerPickupItemEvent e) {
        if (!plugin.duels().anyDuel()) return;
        Duel duel = duel(e.getPlayer());
        if (duel != null && !duel.finished) e.setCancelled(true);
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        // Stops kit items being stored in ender chests or other containers.
        if (plugin.duels().anyDuel() && e.getPlayer() instanceof Player && duel((Player) e.getPlayer()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent e) {
        if (plugin.duels().anyDuel() && duel(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!plugin.duels().anyDuel() || duel(e.getPlayer()) == null) return;
        String label = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (label.equals("draw")) return;
        for (String allowed : plugin.settings().whitelist) {
            if (allowed.equalsIgnoreCase(label)) return;
        }
        e.setCancelled(true);
        e.getPlayer().sendMessage(plugin.settings().prefixed("blocked-command"));
    }
}
