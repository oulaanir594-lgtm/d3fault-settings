package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

final class SafeLocationFinder {
    private static final String[] UNSAFE = {"WATER", "LAVA", "LEAVES", "CACTUS", "MAGMA", "FIRE", "CAMPFIRE",
            "ICE", "KELP", "SEAGRASS", "BAMBOO", "POWDER_SNOW", "BERRY", "WEB", "DRIPSTONE"};
    private static final int ATTEMPTS = 80;
    private final TierPlugin plugin;

    SafeLocationFinder(TierPlugin plugin) { this.plugin = plugin; }

    /** Calls back with two spots 10 blocks apart, or nulls. */
    void find(World world, BiConsumer<Location, Location> done) { attempt(world, done, 0); }

    private void attempt(World world, BiConsumer<Location, Location> done, int tries) {
        if (tries >= ATTEMPTS) {
            done.accept(null, null);
            return;
        }
        WorldBorder border = world.getWorldBorder();
        double half = Math.max(1, border.getSize() / 2 - 16);
        Location spawn = world.getSpawnLocation();
        int radius = plugin.settings().radius;
        int x = pick(spawn.getBlockX(), radius, border.getCenter().getX(), half);
        int z = pick(spawn.getBlockZ(), radius, border.getCenter().getZ(), half);
        // Each spot is read by the region that owns its chunk.
        load(world, x, z, () -> {
            Location a = safe(world, x, z);
            if (a == null) {
                retry(world, done, tries, x, z);
                return;
            }
            load(world, x + 10, z, () -> {
                Location b = safe(world, x + 10, z);
                if (b != null && Math.abs(a.getY() - b.getY()) <= 3) {
                    a.setYaw(-90f);
                    b.setYaw(90f);
                    done.accept(a, b);
                } else {
                    retry(world, done, tries, x + 10, z);
                }
            });
        });
    }

    private void retry(World world, BiConsumer<Location, Location> done, int tries, int x, int z) {
        plugin.sched().regionLater(world, x >> 4, z >> 4, () -> attempt(world, done, tries + 1), 2L);
    }

    private static int pick(int origin, int radius, double borderCenter, double borderHalf) {
        double min = Math.max(origin - radius, borderCenter - borderHalf);
        double max = Math.min(origin + radius, borderCenter + borderHalf);
        if (min >= max) return (int) borderCenter;
        return (int) Math.floor(ThreadLocalRandom.current().nextDouble(min, max));
    }

    private void load(World world, int x, int z, Runnable next) {
        world.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> plugin.sched().region(world, x >> 4, z >> 4, next));
    }

    private Location safe(World world, int x, int z) {
        int y = Math.min(world.getHighestBlockYAt(x, z) + 1, world.getMaxHeight() - 3);
        while (y > 1 && world.getBlockAt(x, y, z).isEmpty()) y--;
        if (y <= 1) return null;
        Block ground = world.getBlockAt(x, y, z);
        if (!ground.getType().isSolid() || unsafe(ground)) return null;
        for (int up = 1; up <= 2; up++) {
            Block above = world.getBlockAt(x, y + up, z);
            if (above.getType().isSolid() || unsafe(above)) return null;
        }
        return new Location(world, x + 0.5, y + 1, z + 0.5);
    }

    private static boolean unsafe(Block block) {
        String name = block.getType().name();
        for (String bad : UNSAFE) {
            if (name.contains(bad)) return true;
        }
        return false;
    }
}
