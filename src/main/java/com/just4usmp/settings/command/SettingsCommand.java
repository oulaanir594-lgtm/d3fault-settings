package com.just4usmp.settings.command;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.config.SettingsConfig;
import com.just4usmp.settings.model.MenuMode;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SettingsCommand implements CommandExecutor, TabCompleter {

    private final Just4USettingsPlugin plugin;

    public SettingsCommand(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        SettingsConfig cfg = plugin.settings();

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("just4usettings.reload") && !sender.hasPermission("sksettings.reload")) {
                sender.sendMessage(TextUtil.component(cfg.prefix() + cfg.message("reload-denied", "&#FF2121You may not reload the settings&f.")));
                return true;
            }
            plugin.reloadSettings();
            SettingsConfig updated = plugin.settings();
            String msg = updated.message("reloaded", "&#71F521Reloaded&f. &7%toggles% switches across %categories% categories.")
                    .replace("%toggles%", String.valueOf(updated.toggles().size()))
                    .replace("%categories%", String.valueOf(updated.categories().size()));
            sender.sendMessage(TextUtil.component(updated.prefix() + msg));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.component(cfg.prefix() + cfg.message("only-players", "&#FF2121Only players have settings&f.")));
            return true;
        }

        if (!player.hasPermission("just4usettings.use")) {
            player.sendMessage(TextUtil.component(cfg.prefix() + cfg.message("no-permission", "&#FF2121You may not open the settings menu&f.")));
            return true;
        }

        if (args.length == 0) {
            plugin.menuManager().open(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "gui" -> plugin.menuManager().openGuiMain(player);
            case "dialog" -> plugin.menuManager().openDialogMain(player);
            case "mode" -> {
                if (args.length < 2) {
                    player.sendMessage(TextUtil.component(cfg.prefix() + "&7Usage: &f/settings mode <auto|gui|dialog>"));
                    return true;
                }
                MenuMode mode = MenuMode.parse(args[1], null);
                if (mode == null) {
                    player.sendMessage(TextUtil.component(cfg.prefix() + "&7Usage: &f/settings mode <auto|gui|dialog>"));
                    return true;
                }
                plugin.dataStore().setMenuMode(player.getUniqueId(), mode);
                String msg = cfg.message("mode-changed", "&#71F521Menu mode set to &f%mode%&#71F521.")
                        .replace("%mode%", mode.name());
                player.sendMessage(TextUtil.component(cfg.prefix() + msg));
            }
            case "toggle" -> {
                if (args.length < 2) {
                    player.sendMessage(TextUtil.component(cfg.prefix() + "&7Usage: &f/settings toggle <id>"));
                    return true;
                }
                ToggleDefinition toggle = cfg.toggles().get(args[1].toLowerCase(Locale.ROOT));
                if (toggle == null) {
                    String msg = cfg.message("toggle-not-found", "&#FF2121Unknown setting: &f%toggle%")
                            .replace("%toggle%", args[1]);
                    player.sendMessage(TextUtil.component(cfg.prefix() + msg));
                    return true;
                }
                plugin.toggleService().flip(player, toggle);
            }
            default -> {
                if (cfg.categories().containsKey(sub)) {
                    plugin.menuManager().openDialogCategory(player, sub);
                } else {
                    plugin.menuManager().open(player);
                }
            }
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String opt : List.of("gui", "dialog", "mode", "toggle", "reload")) {
                if (opt.equals("reload") && !sender.hasPermission("just4usettings.reload") && !sender.hasPermission("sksettings.reload")) {
                    continue;
                }
                if (opt.startsWith(prefix)) out.add(opt);
            }
            return out;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("mode")) {
                for (String m : List.of("auto", "gui", "dialog")) {
                    if (m.startsWith(prefix)) out.add(m);
                }
            } else if (sub.equals("toggle")) {
                for (String id : plugin.settings().toggles().keySet()) {
                    if (id.startsWith(prefix)) out.add(id);
                }
            }
        }
        return out;
    }
}
