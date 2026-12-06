package com.just4usmp.settings.menu;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.menu.dialog.DialogMenuHandler;
import com.just4usmp.settings.menu.dialog.DialogSupport;
import com.just4usmp.settings.menu.gui.GuiMenuHandler;
import com.just4usmp.settings.model.MenuMode;
import com.just4usmp.settings.util.TextUtil;
import org.bukkit.entity.Player;

public final class MenuManager {

    private final Just4USettingsPlugin plugin;
    private final GuiMenuHandler guiHandler;
    private final DialogMenuHandler dialogHandler;

    public MenuManager(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
        this.guiHandler = new GuiMenuHandler(plugin);
        this.dialogHandler = DialogSupport.isAvailable() ? new DialogMenuHandler(plugin) : null;
    }

    public GuiMenuHandler gui() {
        return guiHandler;
    }

    public void open(Player player) {
        MenuMode mode = plugin.dataStore().getMenuMode(player.getUniqueId(), plugin.settings().defaultMenuMode());
        switch (mode) {
            case GUI -> guiHandler.openMain(player);
            case DIALOG -> {
                if (dialogHandler != null) {
                    dialogHandler.openMain(player);
                } else {
                    player.sendMessage(TextUtil.component(
                            plugin.settings().prefix() + plugin.settings().message("dialog-unsupported",
                                    "&#FF2121Dialog menus require Minecraft 1.21.7+. Opening Chest GUI instead.")
                    ));
                    guiHandler.openMain(player);
                }
            }
            case AUTO -> {
                if (dialogHandler != null) {
                    dialogHandler.openMain(player);
                } else {
                    guiHandler.openMain(player);
                }
            }
        }
    }

    public void openGuiMain(Player player) {
        guiHandler.openMain(player);
    }

    public void openDialogMain(Player player) {
        if (dialogHandler != null) {
            dialogHandler.openMain(player);
        } else {
            player.sendMessage(TextUtil.component(
                    plugin.settings().prefix() + plugin.settings().message("dialog-unsupported",
                            "&#FF2121Dialog menus require Minecraft 1.21.7+. Opening Chest GUI instead.")
            ));
            guiHandler.openMain(player);
        }
    }

    public void openDialogCategory(Player player, String categoryId) {
        if (dialogHandler != null) {
            dialogHandler.openCategory(player, categoryId);
        } else {
            guiHandler.openCategory(player, categoryId);
        }
    }
}
