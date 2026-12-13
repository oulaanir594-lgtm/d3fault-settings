package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;

import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

final class SafeLocationFinder {
    private static final String[] UNSAFE = {"WATER", "LAVA", "LEAVES", "CACTUS", "MAGMA", "FIRE", "CAMPFIRE",
            "ICE", "KELP", "SEAGRASS", "BAMBOO", "POWDER_SNOW", "BERRY", "WEB", "DRIPSTONE"};
    private static final int ATTEMPTS = 80;
    /** Paper loads chunks without blocking the server. Plain Spigot generates them on the main thread. */
    private static final Method ASYNC = async();
    private final TierPlugin plugin;

    SafeLocationFinder(TierPlugin plugin) { this.plugin = plugin; }

    private static Method async() {
        try {
            return World.class.getMethod("getChunkAtAsync", int.class, int.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** Calls back on the main thread with two spots 10 blocks apart, or nulls. */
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
        int px = 0;
        int pz = 0;
        // Without async loading, prefer chunks that already exist so no terrain is generated on the main thread.
        for (int i = 0; i < (ASYNC != null ? 1 : 12); i++) {
            px = pick(spawn.getBlockX(), radius, border.getCenter().getX(), half);
            pz = pick(spawn.getBlockZ(), radius, border.getCenter().getZ(), half);
            if (ASYNC != null || (world.isChunkGenerated(px >> 4, pz >> 4)
                    && world.isChunkGenerated((px + 10) >> 4, pz >> 4))) break;
        }
        final int x = px;
        final int z = pz;
        load(world, x >> 4, z >> 4, () -> load(world, (x + 10) >> 4, z >> 4, () -> {
            Location a = safe(world, x, z);
            Location b = a == null ? null : safe(world, x + 10, z);
            if (b != null && Math.abs(a.getY() - b.getY()) <= 3) {
                a.setYaw(-90f);
                b.setYaw(90f);
                done.accept(a, b);
            } else {
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> attempt(world, done, tries + 1), 2L);
            }
        }));
    }

    private static int pick(int origin, int radius, double borderCenter, double borderHalf) {
        double min = Math.max(origin - radius, borderCenter - borderHalf);
        double max = Math.min(origin + radius, borderCenter + borderHalf);
        if (min >= max) return (int) borderCenter;
        return (int) Math.floor(ThreadLocalRandom.current().nextDouble(min, max));
    }

    private void load(World world, int x, int z, Runnable next) {
        if (ASYNC == null) {
            world.getChunkAt(x, z).load(true);
            next.run();
            return;
        }
        try {
            CompletableFuture<?> future = (CompletableFuture<?>) ASYNC.invoke(world, x, z);
            future.whenComplete((chunk, error) -> {
                if (plugin.isEnabled()) plugin.getServer().getScheduler().runTask(plugin, next);
            });
        } catch (ReflectiveOperationException e) {
            world.getChunkAt(x, z).load(true);
            next.run();
        }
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
