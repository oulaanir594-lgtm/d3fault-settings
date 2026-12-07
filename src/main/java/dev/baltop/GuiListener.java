package dev.baltop;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/**
 * Locks every Baltop chest GUI completely: any click type (including shift-click, number-key hotbar
 * swaps, offhand swaps, double-click collection, drops) and any drag is cancelled, whichever
 * inventory (top or player) the interaction targets.
 */
public final class GuiListener implements Listener {

    private final GuiRouter router;

    public GuiListener(GuiRouter router) {
        this.router = router;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof LegacyChestGui.Holder holder)) return;

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != top) return;

        ClickType type = event.getClick();
        if (type != ClickType.LEFT && type != ClickType.RIGHT) return;

        router.legacy().handleClick(player, holder, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof LegacyChestGui.Holder) {
            event.setCancelled(true);
        }
    }
}
