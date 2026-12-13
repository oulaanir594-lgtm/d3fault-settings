package me.d3fault.tierlist.command;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class TierTestCommand implements TabExecutor {
    private final TierPlugin plugin;

    public TierTestCommand(TierPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(plugin.settings().prefixed("players-only"));
        } else if (!sender.hasPermission("d3faulttierlist.test")) {
            sender.sendMessage(plugin.settings().prefixed("no-permission"));
        } else if (args.length > 0 && args[0].equalsIgnoreCase("join")) {
            plugin.duels().join((Player) sender);
        } else if (args.length > 0 && args[0].equalsIgnoreCase("leave")) {
            plugin.duels().leave((Player) sender);
        } else if (args.length > 0 && args[0].equalsIgnoreCase("forfeit")) {
            if (!plugin.duels().forfeit((Player) sender)) sender.sendMessage("\u00a7cYou are not in a duel.");
        } else if (args.length > 0 && args[0].equalsIgnoreCase("draw")) {
            new DrawCommand(plugin).draw((Player) sender);
        } else if (args.length > 0 && args[0].equalsIgnoreCase("status")) {
            Player player = (Player) sender;
            String state = plugin.duels().fighting(player.getUniqueId()) ? "fighting"
                    : plugin.duels().queued(player.getUniqueId()) ? "queued" : "idle";
            sender.sendMessage("\u00a77You: \u00a7f" + state + " \u00a77| Queue: \u00a7f" + plugin.duels().queueSize()
                    + " \u00a77| Duels: \u00a7f" + plugin.duels().duelCount());
        } else {
            plugin.menus().test((Player) sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            for (String option : new String[]{"join", "leave", "forfeit", "draw", "status"}) {
                if (option.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) result.add(option);
            }
        }
        return result;
    }
}
