package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Player state on disk. A file exists exactly while a player's real state is replaced. The set of
 * files is kept in memory, so joins and respawns never touch the disk unless there is something to restore.
 */
final class SnapshotStore {
    private final TierPlugin plugin;
    private final File folder;
    private final Set<UUID> files = ConcurrentHashMap.newKeySet();
    /** Restores whose teleport has not finished yet. */
    private final Set<UUID> restoring = ConcurrentHashMap.newKeySet();

    SnapshotStore(TierPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "snapshots");
        folder.mkdirs();
        String[] names = folder.list();
        if (names == null) return;
        for (String name : names) {
            if (!name.endsWith(".yml")) continue;
            try {
                files.add(UUID.fromString(name.substring(0, name.length() - 4)));
            } catch (IllegalArgumentException ignored) {
                // not ours
            }
        }
    }

    private File file(UUID id) { return new File(folder, id + ".yml"); }

    boolean has(Player player) { return files.contains(player.getUniqueId()); }

    void joined(Player player) { restoring.remove(player.getUniqueId()); }

    /** Written synchronously on purpose: it must be on disk before the inventory is touched. */
    boolean save(Player p) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("contents", java.util.Arrays.asList(p.getInventory().getContents()));
        y.set("armor", java.util.Arrays.asList(p.getInventory().getArmorContents()));
        Location l = p.getLocation();
        y.set("world", l.getWorld().getName());
        y.set("x", l.getX());
        y.set("y", l.getY());
        y.set("z", l.getZ());
        y.set("yaw", (double) l.getYaw());
        y.set("pitch", (double) l.getPitch());
        y.set("gamemode", p.getGameMode().name());
        y.set("health", p.getHealth());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("level", p.getLevel());
        y.set("exp", (double) p.getExp());
        y.set("effects", new ArrayList<>(p.getActivePotionEffects()));
        try {
            y.save(file(p.getUniqueId()));
            files.add(p.getUniqueId());
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save the state of " + p.getName(), e);
            return false;
        }
    }

    /**
     * After this the saved inventory is never given back: the player keeps what they have (the winner)
     * or lost it (the loser). Position, mode and health are still restored.
     */
    synchronized void markNoItems(UUID id) {
        File file = file(id);
        if (!files.contains(id) || !file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        y.set("noitems", true);
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not update " + file, e);
        }
    }

    @SuppressWarnings("deprecation")
    void restore(Player p) {
        if (!files.contains(p.getUniqueId()) || !restoring.add(p.getUniqueId())) return;
        File file = file(p.getUniqueId());
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Unreadable snapshot, kept for manual recovery: " + file, e);
            // Stays in "restoring" so the sweep does not retry every second.
            return;
        }
        boolean items = !y.getBoolean("noitems");
        p.closeInventory();
        if (items) {
            p.getInventory().clear();
            p.getInventory().setContents(items(y.getList("contents")));
            p.getInventory().setArmorContents(items(y.getList("armor")));
        }
        org.bukkit.World world = plugin.getServer().getWorld(y.getString("world", ""));
        if (world == null) world = plugin.getServer().getWorlds().get(0);
        Location target = new Location(world, y.getDouble("x"), y.getDouble("y"), y.getDouble("z"),
                (float) y.getDouble("yaw"), (float) y.getDouble("pitch"));
        p.setGameMode(GameMode.valueOf(y.getString("gamemode", "SURVIVAL")));
        p.setHealth(Math.max(1, Math.min(p.getMaxHealth(), y.getDouble("health", 20))));
        p.setFoodLevel(y.getInt("food", 20));
        p.setSaturation((float) y.getDouble("saturation", 5));
        if (items) {
            p.setLevel(y.getInt("level"));
            p.setExp((float) y.getDouble("exp"));
        }
        clearEffects(p);
        List<?> effects = y.getList("effects");
        if (effects != null) {
            for (Object effect : effects) {
                if (effect instanceof PotionEffect) p.addPotionEffect((PotionEffect) effect);
            }
        }
        p.setFireTicks(0);
        p.updateInventory();
        // The snapshot is only deleted once the player has really been moved back.
        p.teleportAsync(target).whenComplete((moved, error) -> {
            if (!Boolean.TRUE.equals(moved)) {
                restoring.remove(p.getUniqueId());
                return;
            }
            plugin.sched().entity(p, () -> {
                p.setFallDistance(0);
                p.saveData();
                if (file.delete()) files.remove(p.getUniqueId());
                else plugin.getLogger().severe("Could not delete " + file);
                restoring.remove(p.getUniqueId());
            }, () -> restoring.remove(p.getUniqueId()));
        });
    }

    static void clearEffects(Player player) {
        for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
            player.removePotionEffect(effect.getType());
        }
    }

    private static ItemStack[] items(List<?> list) {
        if (list == null) return new ItemStack[0];
        ItemStack[] result = new ItemStack[list.size()];
        for (int i = 0; i < result.length; i++) {
            Object value = list.get(i);
            if (value instanceof ItemStack) result[i] = (ItemStack) value;
        }
        return result;
    }
}
