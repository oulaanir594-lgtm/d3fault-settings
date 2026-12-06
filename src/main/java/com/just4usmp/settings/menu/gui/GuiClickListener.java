package com.just4usmp.settings.menu.gui;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.model.MenuMode;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.util.SoundUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class GuiClickListener implements Listener {

    private final Just4USettingsPlugin plugin;

    public GuiClickListener(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SettingsMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) {
            return;
        }
        ItemMeta meta = clicked.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String action = pdc.get(GuiMenuHandler.ACTION_KEY, PersistentDataType.STRING);
        String value = pdc.getOrDefault(GuiMenuHandler.VALUE_KEY, PersistentDataType.STRING, "");
        if (action == null) {
            return;
        }

        switch (action) {
            case "open_category" -> {
                SoundUtil.play(player, plugin.settings().clickSound());
                plugin.menuManager().gui().openCategory(player, value);
            }
            case "back" -> {
                SoundUtil.play(player, plugin.settings().clickSound());
                plugin.menuManager().gui().openMain(player);
            }
            case "close" -> {
                SoundUtil.play(player, plugin.settings().clickSound());
                player.closeInventory();
            }
            case "switch_dialog" -> {
                SoundUtil.play(player, plugin.settings().clickSound());
                plugin.dataStore().setMenuMode(player.getUniqueId(), MenuMode.DIALOG);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.menuManager().openDialogMain(player), 1L);
            }
            case "toggle" -> {
                ToggleDefinition toggle = plugin.settings().toggles().get(value);
                if (toggle == null) return;
                plugin.toggleService().flip(player, toggle);
                String categoryId = holder.categoryId();
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() instanceof SettingsMenuHolder) {
                        plugin.menuManager().gui().openCategory(player, categoryId);
                    }
                }, 2L);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof SettingsMenuHolder) {
            event.setCancelled(true);
        }
    }
}
