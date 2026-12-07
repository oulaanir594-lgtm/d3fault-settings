package dev.baltop;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

import static dev.baltop.BaltopPlugin.ph;

public final class BalCommand implements CommandExecutor, TabCompleter {

    private final BaltopPlugin plugin;
    private final EconomyCacheManager cache;
    private final Economy economy;

    public BalCommand(BaltopPlugin plugin, EconomyCacheManager cache, Economy economy) {
        this.plugin = plugin;
        this.cache = cache;
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // Own balance
        if (args.length == 0) {
            if (!(sender instanceof Player self)) {
                plugin.send(sender, "players-only");
                return true;
            }
            if (!self.hasPermission("economy.bal")) {
                plugin.send(sender, "no-permission");
                return true;
            }
            showOnline(sender, self, true);
            return true;
        }

        // Someone else's balance
        if (!sender.hasPermission("economy.bal.others")) {
            plugin.send(sender, "no-permission");
            return true;
        }

        String name = args[0];
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            showOnline(sender, online, online.equals(sender));
            return true;
        }

        EconomyCacheManager.Entry cached = cache.findByName(name);
        OfflinePlayer offline = cached != null
                ? Bukkit.getOfflinePlayer(cached.uuid())
                : Bukkit.getOfflinePlayerIfCached(name);
        if (offline == null) {
            plugin.send(sender, "player-not-found", ph("player", name));
            return true;
        }

        final String display = offline.getName() != null ? offline.getName() : name;
        // Offline lookups run off the main thread
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (!economy.hasAccount(offline)) {
                    plugin.send(sender, "player-not-found", ph("player", display));
                    return;
                }
                double bal = economy.getBalance(offline);
                cache.touch(offline, bal);
                show(sender, display, bal, cache.rankOf(offline.getUniqueId()), false);
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Balance lookup failed for " + display, ex);
            }
        });
        return true;
    }

    private void showOnline(CommandSender to, Player target, boolean self) {
        double bal = economy.getBalance(target);
        cache.touch(target, bal);
        show(to, target.getName(), bal, cache.rankOf(target.getUniqueId()), self);
    }

    private void show(CommandSender to, String name, double balance, int rank, boolean self) {
        plugin.sendLines(to, self ? "messages.balance-self" : "messages.balance-other",
                ph("player", name),
                ph("balance", cache.formatShort(balance)),
                ph("exact", cache.formatExact(balance)),
                ph("rank", GuiRouter.rankText(plugin, rank)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1 || !sender.hasPermission("economy.bal.others")) return List.of();
        String prefix = args[0];
        Set<String> out = new LinkedHashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().regionMatches(true, 0, prefix, 0, prefix.length())) out.add(p.getName());
        }
        if (out.size() < 30) out.addAll(cache.namesStartingWith(prefix, 30 - out.size()));
        return new ArrayList<>(out);
    }
}
