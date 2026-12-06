package com.just4usmp.settings.menu.dialog;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.model.MenuMode;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.util.SoundUtil;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class DialogClickListener implements Listener {

    private final Just4USettingsPlugin plugin;

    public DialogClickListener(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onCustomClick(PlayerCustomClickEvent event) {
        Key id = event.getIdentifier();
        if (!DialogMenuHandler.NAMESPACE.equals(id.namespace())) {
            return;
        }
        if (!(event.getCommonConnection() instanceof PlayerGameConnection connection)) {
            return;
        }
        Player player = connection.getPlayer();
        String value = id.value();

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (value.equals("close")) {
                SoundUtil.play(player, plugin.settings().clickSound());
                player.closeDialog();
                return;
            }
            if (value.equals("back")) {
                SoundUtil.play(player, plugin.settings().clickSound());
                plugin.menuManager().openDialogMain(player);
                return;
            }
            if (value.equals("switch_gui")) {
                SoundUtil.play(player, plugin.settings().clickSound());
                plugin.dataStore().setMenuMode(player.getUniqueId(), MenuMode.GUI);
                player.closeDialog();
                Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.menuManager().openGuiMain(player), 1L);
                return;
            }
            if (value.startsWith("cat/")) {
                String catId = value.substring(4);
                SoundUtil.play(player, plugin.settings().clickSound());
                plugin.menuManager().openDialogCategory(player, catId);
                return;
            }
            if (value.startsWith("toggle/")) {
                String toggleId = value.substring(7);
                ToggleDefinition toggle = plugin.settings().toggles().get(toggleId);
                if (toggle == null) {
                    return;
                }
                plugin.toggleService().flip(player, toggle);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        plugin.menuManager().openDialogCategory(player, toggle.categoryId());
                    }
                }, 2L);
            }
        });
    }
}
