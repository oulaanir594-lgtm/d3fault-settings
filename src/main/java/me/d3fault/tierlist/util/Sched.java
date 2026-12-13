package me.d3fault.tierlist.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import me.d3fault.tierlist.TierPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Folia / Canvas scheduling. There is no main thread: an entity, a chunk and the server-wide
 * state each have their own owner, and only the owner may touch them.
 */
public final class Sched {
    private final TierPlugin plugin;

    public Sched(TierPlugin plugin) { this.plugin = plugin; }

    /** Runs now if this thread owns the entity, otherwise on the entity's thread. */
    public void entity(Entity entity, Runnable task) { entity(entity, task, null); }

    public void entity(Entity entity, Runnable task, Runnable gone) {
        if (Bukkit.isOwnedByCurrentRegion(entity)) {
            task.run();
        } else if (plugin.isEnabled()) {
            if (entity.getScheduler().run(plugin, t -> task.run(), gone) == null && gone != null) gone.run();
        }
    }

    public ScheduledTask entityLater(Entity entity, Runnable task, long ticks) {
        if (!plugin.isEnabled()) return null;
        return entity.getScheduler().runDelayed(plugin, t -> task.run(), null, Math.max(1L, ticks));
    }

    public ScheduledTask entityTimer(Entity entity, Consumer<ScheduledTask> task, long delay, long period) {
        if (!plugin.isEnabled()) return null;
        return entity.getScheduler().runAtFixedRate(plugin, task, null, Math.max(1L, delay), Math.max(1L, period));
    }

    public void global(Runnable task) {
        if (Bukkit.isGlobalTickThread()) task.run();
        else if (plugin.isEnabled()) Bukkit.getGlobalRegionScheduler().execute(plugin, task);
    }

    public void globalTimer(Runnable task, long delay, long period) {
        Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> task.run(),
                Math.max(1L, delay), Math.max(1L, period));
    }

    public void region(World world, int chunkX, int chunkZ, Runnable task) {
        if (Bukkit.isOwnedByCurrentRegion(world, chunkX, chunkZ)) task.run();
        else if (plugin.isEnabled()) Bukkit.getRegionScheduler().execute(plugin, world, chunkX, chunkZ, task);
    }

    public void region(Location at, Runnable task) {
        region(at.getWorld(), at.getBlockX() >> 4, at.getBlockZ() >> 4, task);
    }

    public void regionLater(World world, int chunkX, int chunkZ, Runnable task, long ticks) {
        if (!plugin.isEnabled()) return;
        Bukkit.getRegionScheduler().runDelayed(plugin, world, chunkX, chunkZ, t -> task.run(), Math.max(1L, ticks));
    }

    public void async(Runnable task) {
        if (plugin.isEnabled()) Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
    }

    public void asyncTimer(Runnable task, long periodTicks) {
        long millis = Math.max(1L, periodTicks) * 50L;
        Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> task.run(), millis, millis, TimeUnit.MILLISECONDS);
    }

    public void cancelTimers() {
        Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
        Bukkit.getAsyncScheduler().cancelTasks(plugin);
    }
}
