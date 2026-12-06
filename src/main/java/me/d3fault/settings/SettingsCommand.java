package me.d3fault.settings;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /settings, /settings &lt;category&gt;, /settings toggle &lt;id&gt;, /settings reload. */
final class SettingsCommand implements TabExecutor {
    private final SettingsPlugin plugin;

    SettingsCommand(SettingsPlugin plugin) { this.plugin = plugin; }

    private void tell(CommandSender sender, String message) {
        sender.sendMessage(plugin.cfg().prefix + Text.color(message));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Cfg cfg = plugin.cfg();
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("d3faultsettings.reload")) {
                tell(sender, cfg.message("reload-denied"));
                return true;
            }
            plugin.reload();
            tell(sender, plugin.cfg().message("reloaded").replace("%toggles%",
                    String.valueOf(plugin.cfg().toggles.size())));
            return true;
        }
        if (!(sender instanceof Player)) {
            tell(sender, cfg.message("only-players"));
            return true;
        }
        Player player = (Player) sender;
        if (!player.hasPermission("d3faultsettings.use")) {
            tell(player, cfg.message("no-permission"));
            plugin.menus().deny(player);
            return true;
        }
        if (args.length == 0) {
            plugin.menus().open(player, null);
            return true;
        }
        if (args[0].equalsIgnoreCase("toggle")) {
            Toggle toggle = args.length >= 2 ? cfg.toggles.get(args[1].toLowerCase(Locale.ROOT)) : null;
            if (toggle == null) {
                plugin.menus().open(player, null);
                return true;
            }
            plugin.menus().toggle(player, toggle);
            plugin.menus().open(player, cfg.categoryOf(toggle));
            return true;
        }
        plugin.menus().open(player, cfg.categories.get(args[0].toLowerCase(Locale.ROOT)));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Cfg cfg = plugin.cfg();
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(cfg.categories.keySet());
            if (sender.hasPermission("d3faultsettings.reload")) out.add("reload");
            if (sender.hasPermission("d3faultsettings.use")) out.add("toggle");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("toggle")) {
            out.addAll(cfg.toggles.keySet());
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.startsWith(typed));
        return out;
    }
}
