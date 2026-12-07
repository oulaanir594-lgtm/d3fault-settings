package com.d3fault.rules;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/** Locks the legacy rules GUI: no item movement; handles page arrows and the close button. */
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
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof LegacyGuiRuleView.RulesHolder holder)) {
            return;
        }

        event.setCancelled(true);

        if (!isRulesGui(event.getClickedInventory())) {
            return;
        }

        switch (event.getRawSlot()) {
            case LegacyGuiRuleView.CLOSE_SLOT -> {
                if (event.getWhoClicked() instanceof Player player) {
                    plugin.getServer().getScheduler().runTask(plugin, () -> player.closeInventory());
                }
            }
            case LegacyGuiRuleView.PREVIOUS_SLOT -> plugin.getLegacyView().changePage(holder, -1);
            case LegacyGuiRuleView.NEXT_SLOT -> plugin.getLegacyView().changePage(holder, 1);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (isRulesGui(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }
}
