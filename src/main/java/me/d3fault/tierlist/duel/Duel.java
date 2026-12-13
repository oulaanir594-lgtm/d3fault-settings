package me.d3fault.tierlist.duel;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.InventoryHolder;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

final class Duel {
    final UUID first, second;
    final Location center;
    /** Block position to the state it had before the duel touched it. Restored when the duel closes. */
    final Map<Location, BlockState> placed = new LinkedHashMap<>();
    int countdown;
    int elapsed;
    /** Nobody can be hurt any more (a lethal hit landed, or the result is decided). */
    boolean finished;
    /** The result is decided. The winner may still be looting. */
    boolean over;
    UUID winner;
    /** Seconds of looting left for the winner. */
    int loot;
    UUID drawOffer;
    long drawTime;

    Duel(UUID first, UUID second, Location center, int countdown) {
        this.first = first;
        this.second = second;
        this.center = center;
        this.countdown = countdown;
    }

    UUID opponent(UUID id) { return id.equals(first) ? second : first; }

    boolean near(Location location) {
        return location.getWorld().equals(center.getWorld()) && location.distanceSquared(center) < 150 * 150;
    }

    /**
     * Remembers a block before it changes. False when it must not change: containers and spawners
     * cannot be restored safely, and the change limit protects memory and the restore time.
     */
    boolean track(Block block, int max) {
        Location at = block.getLocation();
        if (placed.containsKey(at)) return true;
        if (placed.size() >= max) return false;
        BlockState state = block.getState();
        if (state instanceof InventoryHolder || state.getType().name().contains("SPAWNER")) return false;
        placed.put(at, state);
        return true;
    }
}
