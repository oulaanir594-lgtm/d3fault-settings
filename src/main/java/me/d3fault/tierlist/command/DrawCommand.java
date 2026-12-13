package me.d3fault.tierlist.command;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.duel.DuelManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

/** /draw: offer a draw to your opponent, or accept their offer. A draw restores both players. */
public final class DrawCommand implements TabExecutor {
    private final TierPlugin plugin;

    public DrawCommand(TierPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(plugin.settings().prefixed("players-only"));
        } else if (!sender.hasPermission("d3faulttierlist.test")) {
            sender.sendMessage(plugin.settings().prefixed("no-permission"));
        } else {
            draw((Player) sender);
        }
        return true;
    }

    /** Shared with /tiertest draw. */
    void draw(Player player) {
        int result = plugin.duels().draw(player);
        if (result == DuelManager.NOT_FIGHTING) player.sendMessage(plugin.settings().prefixed("draw-none"));
        else if (result == DuelManager.OFFERED) player.sendMessage(plugin.settings().prefixed("draw-sent"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return Collections.emptyList();
    }
}
