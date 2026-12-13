package me.d3fault.tierlist.command;

import me.d3fault.tierlist.TierPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /stats [player], a shortcut for /tierlist stats. */
public final class StatsCommand implements TabExecutor {
    private final TierListCommand delegate;
    private final TierPlugin plugin;

    public StatsCommand(TierPlugin plugin) {
        this.plugin = plugin;
        this.delegate = new TierListCommand(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String[] forwarded = args.length == 0 ? new String[]{"stats"} : new String[]{"stats", args[0]};
        return delegate.onCommand(sender, command, label, forwarded);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> names = new ArrayList<>();
        if (args.length != 1) return names;
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                names.add(player.getName());
            }
        }
        return names;
    }
}
