package dev.baltop;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.baltop.BaltopPlugin.ph;

public final class BaltopCommand implements CommandExecutor, TabCompleter {

    private final BaltopPlugin plugin;
    private final EconomyCacheManager cache;
    private final GuiRouter router;

    public BaltopCommand(BaltopPlugin plugin, EconomyCacheManager cache, GuiRouter router) {
        this.plugin = plugin;
        this.cache = cache;
        this.router = router;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("mode")) {
                handleMode(sender, args);
                return true;
            }
            if (sub.equals("reload")) {
                if (!sender.hasPermission("economy.admin")) {
                    plugin.send(sender, "no-permission");
                    return true;
                }
                plugin.reload();
                plugin.send(sender, "reloaded");
                return true;
            }
        }

        if (!sender.hasPermission("economy.baltop")) {
            plugin.send(sender, "no-permission");
            return true;
        }

        int pages = cache.totalPages();
        int page = 1;
        if (args.length >= 1) {
            try {
                page = Integer.parseInt(args[0]);
            } catch (NumberFormatException ex) {
                page = -1;
            }
            if (page < 1 || page > pages) {
                plugin.send(sender, "invalid-page", ph("pages", String.valueOf(pages)));
                return true;
            }
        }

        if (sender instanceof Player player) {
            router.open(player, page);
        } else {
            sender.sendMessage(plugin.text("messages.console-header"));
            List<EconomyCacheManager.Entry> top = cache.page(1);
            for (int i = 0; i < Math.min(10, top.size()); i++) {
                sender.sendMessage(plugin.text("messages.console-line",
                        GuiRouter.entryResolver(cache, i + 1, top.get(i))));
            }
        }
        return true;
    }

    private void handleMode(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.send(sender, "players-only");
            return;
        }
        if (!player.hasPermission("economy.baltop.mode")) {
            plugin.send(player, "no-permission");
            return;
        }
        if (!plugin.getConfig().getBoolean("allow-player-toggle", true)) {
            plugin.send(player, "toggle-disabled");
            return;
        }

        GuiRouter.Mode next;
        if (args.length >= 2) {
            next = GuiRouter.Mode.parse(args[1]);
            if (next == null) {
                plugin.send(player, "invalid-mode");
                return;
            }
        } else {
            // cycle AUTO -> DIALOG -> CHEST, skipping DIALOG when this client can't render it
            GuiRouter.Mode current = router.playerMode(player);
            next = GuiRouter.Mode.values()[(current.ordinal() + 1) % GuiRouter.Mode.values().length];
            if (next == GuiRouter.Mode.DIALOG && !router.canRenderDialog(player)) next = GuiRouter.Mode.CHEST;
        }

        if (next == GuiRouter.Mode.DIALOG && !router.canRenderDialog(player)) {
            plugin.send(player, "mode-unsupported");
            return;
        }

        router.setPlayerMode(player, next);
        plugin.send(player, "mode-changed",
                ph("mode", next.name()),
                ph("active", router.activeMode(player).name()));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            if (sender.hasPermission("economy.baltop.mode") && "mode".startsWith(p)) out.add("mode");
            if (sender.hasPermission("economy.admin") && "reload".startsWith(p)) out.add("reload");
            for (int i = 1; i <= cache.totalPages(); i++) {
                String s = String.valueOf(i);
                if (s.startsWith(p)) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("mode")) {
            String p = args[1].toLowerCase(Locale.ROOT);
            for (String m : List.of("auto", "dialog", "chest")) {
                if (m.startsWith(p)) out.add(m);
            }
        }
        return out;
    }
}
