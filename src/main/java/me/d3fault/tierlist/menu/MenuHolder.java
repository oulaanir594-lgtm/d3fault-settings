package me.d3fault.tierlist.menu;

import me.d3fault.tierlist.rank.SortType;
import me.d3fault.tierlist.tier.Tier;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/** Identifies our chest menus and maps slots to commands. */
final class MenuHolder implements InventoryHolder {
    final Map<Integer, String> actions = new HashMap<>();
    /** Set on the leaderboard (sort is non null) so it can be refreshed in place. */
    SortType sort;
    Tier tier;
    int page;
    private Inventory inventory;

    void bind(Inventory inventory) { this.inventory = inventory; }

    @Override
    public Inventory getInventory() { return inventory; }
}
