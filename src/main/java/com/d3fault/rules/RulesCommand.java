package com.d3fault.rules;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class RulesCommand implements CommandExecutor, TabCompleter {

    private static final String PERM_USE = "d3faultrules.use";
    private static final String PERM_ADMIN = "d3faultrules.admin";

    private final D3faultRulesPlugin plugin;

    public RulesCommand(D3faultRulesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            return handleOpen(sender);
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> handleReload(sender);
            case "mode" -> handleMode(sender, args);
            default -> sender.sendMessage(plugin.message("usage"));
        }
        return true;
    }

    private boolean handleOpen(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.message("players-only"));
            return true;
        }
        if (!player.hasPermission(PERM_USE)) {
            player.sendMessage(plugin.message("no-permission"));
            return true;
        }
        open(player);
        return true;
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission(PERM_ADMIN)) {
            sender.sendMessage(plugin.message("no-permission"));
            return;
        }
        plugin.reloadSettings();
        sender.sendMessage(plugin.message("reloaded", plugin.getDisplayMode().id()));
    }

    private void handleMode(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERM_ADMIN)) {
            sender.sendMessage(plugin.message("no-permission"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(plugin.message("usage"));
            return;
        }
        D3faultRulesPlugin.DisplayMode mode = D3faultRulesPlugin.DisplayMode.parse(args[1]);
        if (mode == null) {
            sender.sendMessage(plugin.message("invalid-mode"));
            return;
        }
        plugin.setDisplayMode(mode);
        sender.sendMessage(plugin.message("mode-set", mode.id()));
    }

    /** Opens the rules UI for a player according to the configured display mode. */
    private void open(Player player) {
        boolean useDialog = switch (plugin.getDisplayMode()) {
            case LEGACY -> false;
            case DIALOG -> ClientSupportUtil.isDialogApiAvailable()
                    && !ClientSupportUtil.isBedrockPlayer(player);
            case AUTO -> ClientSupportUtil.canUseNativeDialog(player);
        };

        if (useDialog) {
            try {
                plugin.getDialogView().open(player);
                return;
            } catch (Throwable throwable) {
                plugin.getLogger().warning("Failed to open the Dialog UI, falling back to the chest GUI: "
                        + throwable.getMessage());
            }
        }
        plugin.getLegacyView().open(player);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        List<String> suggestions = new ArrayList<>();
        if (!sender.hasPermission(PERM_ADMIN)) {
            return suggestions;
        }

        if (args.length == 1) {
            suggestions.add("reload");
            suggestions.add("mode");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("mode")) {
            for (D3faultRulesPlugin.DisplayMode mode : D3faultRulesPlugin.DisplayMode.values()) {
                suggestions.add(mode.id());
            }
        } else {
            return suggestions;
        }

        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        suggestions.removeIf(s -> !s.startsWith(prefix));
        return suggestions;
    }
}
