package me.d3fault.tierlist.hologram;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.rank.SortType;
import me.d3fault.tierlist.util.Compat;
import me.d3fault.tierlist.util.Text;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Definitions live in holograms.yml; entities are recreated from them. Entity ids are saved too,
 * so leftovers from a crash are removed when their chunk loads.
 */
public final class HologramManager implements Listener {
    private final TierPlugin plugin;
    private final File file;
    private final YamlConfiguration yaml;
    private final Map<String, List<Entity>> spawned = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<UUID> stale = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean dirty;

    public HologramManager(TierPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "holograms.yml");
        this.yaml = YamlConfiguration.loadConfiguration(file);
        for (String id : yaml.getStringList("entities")) stale.add(UUID.fromString(id));
    }

    public List<String> names() {
        ConfigurationSection section = yaml.getConfigurationSection("holograms");
        return section == null ? new ArrayList<String>() : new ArrayList<>(section.getKeys(false));
    }

    public boolean create(String name, String type, Location location) {
        SortType sort = SortType.parse(type);
        if (sort == null || !name.matches("[A-Za-z0-9_-]+") || names().contains(name)) return false;
        String path = "holograms." + name + ".";
        yaml.set(path + "type", sort.id());
        yaml.set(path + "world", location.getWorld().getName());
        yaml.set(path + "x", location.getX());
        yaml.set(path + "y", location.getY() + 2.5);
        yaml.set(path + "z", location.getZ());
        dirty = true;
        update();
        return true;
    }

    public boolean remove(String name) {
        if (!names().contains(name)) return false;
        yaml.set("holograms." + name, null);
        despawn(name);
        dirty = true;
        save();
        return true;
    }

    public void update() {
        for (String name : names()) {
            String path = "holograms." + name + ".";
            SortType sort = SortType.parse(yaml.getString(path + "type"));
            Location at = location(yaml.getString(path + "world"), yaml.getDouble(path + "x"),
                    yaml.getDouble(path + "y"), yaml.getDouble(path + "z"));
            if (sort != null && at != null) {
                List<String> lines = lines(sort);
                loaded(at, () -> text(name, at, lines));
            }
        }
        podium();
        save();
    }

    private Location location(String name, double x, double y, double z) {
        World world = name == null ? null : plugin.getServer().getWorld(name);
        return world == null ? null : new Location(world, x, y, z);
    }

    /** Runs on the region that owns the spot, and only while its chunk is loaded. */
    private void loaded(Location at, Runnable task) {
        plugin.sched().region(at, () -> {
            if (at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) task.run();
        });
    }

    private List<String> lines(SortType sort) {
        List<String> lines = new ArrayList<>();
        lines.add("§b§lTop " + plugin.settings().gamemode + " - " + sort.id());
        List<PlayerData> board = plugin.rankings().board(sort);
        for (int i = 0; i < Math.min(10, board.size()); i++) {
            PlayerData p = board.get(i);
            lines.add(Text.position(i + 1) + " §f" + p.name() + " " + plugin.settings().colored(p.tier())
                    + " §7" + plugin.rankings().value(p, sort));
        }
        if (board.isEmpty()) lines.add(plugin.settings().message("top-empty"));
        return lines;
    }

    private boolean valid(List<Entity> entities, int size) {
        if (entities == null || entities.size() != size) return false;
        for (Entity entity : entities) {
            if (!entity.isValid()) return false;
        }
        return true;
    }

    private void text(String name, Location top, List<String> lines) {
        boolean display = Compat.atLeast(1, 19, 4);
        List<Entity> entities = spawned.get(name);
        if (!valid(entities, display ? 1 : lines.size())) {
            despawn(name);
            sweep(top);
            entities = new ArrayList<>();
            if (display) {
                Entity entity = textDisplay(top);
                if (entity == null) return;
                entities.add(entity);
            } else {
                for (int i = 0; i < lines.size(); i++) entities.add(stand(top.clone().add(0, -0.28 * i, 0), true));
            }
            spawned.put(name, entities);
        }
        if (display) {
            invoke(entities.get(0), "setText", String.class, String.join("\n", lines));
        } else {
            for (int i = 0; i < lines.size(); i++) {
                ArmorStand line = (ArmorStand) entities.get(i);
                line.setCustomName(lines.get(i));
                line.setCustomNameVisible(true);
            }
        }
    }

    private Entity textDisplay(Location at) {
        try {
            Entity entity = at.getWorld().spawnEntity(at, EntityType.valueOf("TEXT_DISPLAY"));
            transientEntity(entity);
            Class<?> billboard = Class.forName("org.bukkit.entity.Display$Billboard");
            for (Object constant : billboard.getEnumConstants()) {
                if (((Enum<?>) constant).name().equals("CENTER")) invoke(entity, "setBillboard", billboard, constant);
            }
            invoke(entity, "setLineWidth", int.class, 1000);
            return entity;
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not spawn text display", e);
            return null;
        }
    }

    private void invoke(Object target, String method, Class<?> type, Object value) {
        try {
            Class<?> api = target.getClass();
            api.getMethod(method, type).invoke(target, value);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().fine("Missing method " + method);
        }
    }

    private ArmorStand stand(Location at, boolean invisible) {
        ArmorStand stand = (ArmorStand) at.getWorld().spawnEntity(at, EntityType.ARMOR_STAND);
        stand.setGravity(false);
        stand.setBasePlate(false);
        stand.setVisible(!invisible);
        stand.setMarker(invisible);
        transientEntity(stand);
        return stand;
    }

    /** Entity#setPersistent does not exist on old versions. */
    private void transientEntity(Entity entity) {
        invoke(entity, "setPersistent", boolean.class, false);
    }

    private void podium() {
        if (!plugin.getConfig().getBoolean("podium.enabled")) {
            despawn("#podium");
            return;
        }
        Location center = location(plugin.getConfig().getString("podium.world"), plugin.getConfig().getDouble("podium.x"),
                plugin.getConfig().getDouble("podium.y"), plugin.getConfig().getDouble("podium.z"));
        if (center == null) return;
        loaded(center, () -> placePodium(center));
    }

    private void placePodium(Location center) {
        List<PlayerData> board = plugin.rankings().board(SortType.TIER);
        int size = Math.min(3, board.size());
        List<Entity> entities = spawned.get("#podium");
        if (!valid(entities, size)) {
            despawn("#podium");
            sweep(center);
            entities = new ArrayList<>();
            double[][] offsets = {{0, 0.8}, {-1.5, 0.4}, {1.5, 0}};
            for (int i = 0; i < size; i++) {
                entities.add(stand(center.clone().add(offsets[i][0], offsets[i][1], 0), false));
            }
            spawned.put("#podium", entities);
        }
        for (int i = 0; i < size; i++) {
            PlayerData p = board.get(i);
            ArmorStand stand = (ArmorStand) entities.get(i);
            stand.getEquipment().setHelmet(Compat.head(p.id(), p.name(), p.name()));
            stand.setCustomName(Text.position(i + 1) + " §f" + p.name() + " " + plugin.settings().colored(p.tier()));
            stand.setCustomNameVisible(true);
        }
    }

    private void despawn(String name) {
        List<Entity> entities = spawned.remove(name);
        if (entities == null) return;
        for (Entity entity : entities) {
            // Remembered until it is really removed, in case its chunk is unloaded.
            UUID id = entity.getUniqueId();
            stale.add(id);
            plugin.sched().entity(entity, () -> {
                entity.remove();
                stale.remove(id);
            });
        }
    }

    /** Removes old copies that were saved with the chunk (legacy versions). */
    private void sweep(Location at) {
        for (Entity entity : at.getChunk().getEntities()) removeStale(entity);
    }

    public void removeEntities() {
        for (String name : new ArrayList<>(spawned.keySet())) despawn(name);
        save();
    }

    public synchronized void save() {
        Set<String> ids = new HashSet<>();
        for (UUID id : stale) ids.add(id.toString());
        for (List<Entity> list : spawned.values()) {
            for (Entity entity : list) ids.add(entity.getUniqueId().toString());
        }
        List<String> sorted = new ArrayList<>(ids);
        java.util.Collections.sort(sorted);
        if (!dirty && sorted.equals(yaml.getStringList("entities"))) return;
        yaml.set("entities", sorted);
        dirty = false;
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save holograms", e);
        }
    }

    private void removeStale(Entity entity) {
        if (stale.contains(entity.getUniqueId())) entity.remove();
    }

    private boolean ours(Entity entity) {
        for (List<Entity> list : spawned.values()) {
            if (list.contains(entity)) return true;
        }
        return false;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity entity : e.getEntities()) removeStale(entity);
    }

    @EventHandler
    public void onManipulate(PlayerArmorStandManipulateEvent e) {
        if (ours(e.getRightClicked())) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (ours(e.getEntity())) e.setCancelled(true);
    }
}
