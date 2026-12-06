package com.d3fault.rules;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/** Locks the legacy rules GUI: no item movement, and the barrier button closes it. */
public final class GuiListener implements Listener {

    private final D3faultRulesPlugin plugin;

    public GuiListener(D3faultRulesPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean isRulesGui(Inventory inventory) {
        return inventory != null && inventory.getHolder(false) instanceof LegacyGuiRuleView.RulesHolder;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!isRulesGui(event.getView().getTopInventory())) {
            return;
        }

        event.setCancelled(true);

        if (event.getClickedInventory() != null
                && isRulesGui(event.getClickedInventory())
                && event.getRawSlot() == LegacyGuiRuleView.CLOSE_SLOT
                && event.getWhoClicked() instanceof Player player) {
            plugin.getServer().getScheduler().runTask(plugin, () -> player.closeInventory());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (isRulesGui(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }
}
