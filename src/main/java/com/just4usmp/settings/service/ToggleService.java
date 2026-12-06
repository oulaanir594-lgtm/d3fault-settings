package com.just4usmp.settings.service;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.config.SettingsConfig;
import com.just4usmp.settings.hook.PlaceholderHook;
import com.just4usmp.settings.model.CategoryDefinition;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.model.ToggleState;
import com.just4usmp.settings.util.SoundUtil;
import com.just4usmp.settings.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ToggleService {

    private final Just4USettingsPlugin plugin;
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    public ToggleService(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    public ToggleState getState(Player player, ToggleDefinition toggle) {
        return switch (toggle.type()) {
            case PERMISSION -> {
                if (toggle.permission().isBlank()) yield ToggleState.UNKNOWN;
                boolean has = player.hasPermission(toggle.permission());
                boolean enabled = toggle.inverted() != has;
                yield enabled ? ToggleState.ON : ToggleState.OFF;
            }
            case COMMAND -> {
                if (!toggle.statePlaceholder().isBlank() && PlaceholderHook.isAvailable()) {
                    String resolved = PlaceholderHook.setPlaceholders(player, toggle.statePlaceholder());
                    ToggleState parsed = parsePlaceholderState(resolved, toggle.statePlaceholder());
                    if (parsed != ToggleState.UNKNOWN) {
                        yield parsed;
                    }
                }
                Boolean stored = plugin.dataStore().getToggleState(player.getUniqueId(), toggle.id());
                yield stored == null ? ToggleState.UNKNOWN : (stored ? ToggleState.ON : ToggleState.OFF);
            }
            case INTERNAL -> {
                Boolean stored = plugin.dataStore().getToggleState(player.getUniqueId(), toggle.id());
                yield (stored == null || stored) ? ToggleState.ON : ToggleState.OFF;
            }
        };
    }

    public boolean flip(Player player, ToggleDefinition toggle) {
        SettingsConfig cfg = plugin.settings();
        if (cfg.cooldownEnabled() && cfg.cooldownSeconds() > 0) {
            long now = System.currentTimeMillis();
            long expires = cooldowns.getOrDefault(player.getUniqueId(), 0L);
            if (now < expires) {
                long left = Math.max(1L, (expires - now + 999L) / 1000L);
                SoundUtil.play(player, cfg.denySound());
                String msg = cfg.message("cooldown", "&#FF2121Wait %time%s before changing another setting&f.")
                        .replace("%time%", String.valueOf(left));
                player.sendMessage(TextUtil.component(cfg.prefix() + msg));
                return false;
            }
            cooldowns.put(player.getUniqueId(), now + cfg.cooldownSeconds() * 1000L);
        }

        ToggleState current = getState(player, toggle);
        boolean success = switch (toggle.type()) {
            case PERMISSION -> flipPermission(player, toggle, current);
            case COMMAND -> flipCommand(player, toggle, current);
            case INTERNAL -> {
                boolean next = current != ToggleState.ON;
                plugin.dataStore().setToggleState(player.getUniqueId(), toggle.id(), next);
                yield true;
            }
        };

        if (!success) {
            SoundUtil.play(player, cfg.denySound());
            String fail = format(cfg.message("toggle-failed", "&#FF2121That switch could not be flipped - tell an admin."), toggle);
            player.sendMessage(TextUtil.component(cfg.prefix() + fail));
            return false;
        }

        SoundUtil.play(player, cfg.clickSound());
        ToggleState updated = toggle.type() == ToggleDefinition.ToggleType.PERMISSION
                ? (current == ToggleState.ON ? ToggleState.OFF : ToggleState.ON)
                : getState(player, toggle);

        sendFeedback(player, toggle, updated);
        return true;
    }

    private boolean flipPermission(Player player, ToggleDefinition toggle, ToggleState current) {
        if (toggle.permission().isBlank()) return false;
        SettingsConfig cfg = plugin.settings();
        boolean currentlyEnabled = (current == ToggleState.ON);
        boolean targetEnabled = !currentlyEnabled;

        // If inverted: enabled = does NOT have permission (revoke). disabled = HAS permission (grant).
        boolean shouldGrant = toggle.inverted() != targetEnabled;
        String template = shouldGrant ? cfg.grantCommand() : cfg.revokeCommand();
        String cmd = template
                .replace("%player%", player.getName())
                .replace("%permission%", toggle.permission())
                .replaceFirst("^/", "");
        return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    private boolean flipCommand(Player player, ToggleDefinition toggle, ToggleState current) {
        if (toggle.command().isBlank()) return false;
        String cmd = toggle.command()
                .replace("%player%", player.getName())
                .replaceFirst("^/", "");
        boolean dispatched;
        if (toggle.console()) {
            dispatched = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        } else {
            dispatched = player.performCommand(cmd);
        }
        if (dispatched && toggle.statePlaceholder().isBlank()) {
            boolean next = current != ToggleState.ON;
            plugin.dataStore().setToggleState(player.getUniqueId(), toggle.id(), next);
        }
        return dispatched;
    }

    private void sendFeedback(Player player, ToggleDefinition toggle, ToggleState updated) {
        SettingsConfig cfg = plugin.settings();
        if (toggle.type() == ToggleDefinition.ToggleType.COMMAND) {
            String chatKey = updated == ToggleState.ON ? "command-enabled" : "command-disabled";
            String chatMsg = cfg.message(chatKey, "");
            if (!chatMsg.isBlank()) {
                player.sendMessage(TextUtil.component(cfg.prefix() + format(chatMsg, toggle)));
            }
        } else {
            String chatKey = updated == ToggleState.ON ? "enabled" : "disabled";
            String chatMsg = cfg.message(chatKey, "");
            if (!chatMsg.isBlank()) {
                player.sendMessage(TextUtil.component(cfg.prefix() + format(chatMsg, toggle)));
            }
        }

        String barKey = switch (updated) {
            case ON -> "actionbar-enabled";
            case OFF -> "actionbar-disabled";
            case UNKNOWN -> "actionbar-toggled";
        };
        String bar = cfg.message(barKey, "");
        if (!bar.isBlank()) {
            player.sendActionBar(TextUtil.component(format(bar, toggle)));
        }
    }

    public String format(String template, ToggleDefinition toggle) {
        CategoryDefinition cat = plugin.settings().categories().get(toggle.categoryId());
        String catName = cat != null ? cat.name() : toggle.categoryId();
        return template
                .replace("%toggle%", toggle.name())
                .replace("%label%", toggle.name())
                .replace("%category%", catName);
    }

    private static ToggleState parsePlaceholderState(String value, String rawPlaceholder) {
        if (value == null || value.equals(rawPlaceholder)) return ToggleState.UNKNOWN;
        String clean = TextUtil.strip(value).trim().toLowerCase();
        if (clean.equals("true") || clean.equals("yes") || clean.equals("on") || clean.equals("enabled")) {
            return ToggleState.ON;
        }
        if (clean.equals("false") || clean.equals("no") || clean.equals("off") || clean.equals("disabled")) {
            return ToggleState.OFF;
        }
        return ToggleState.UNKNOWN;
    }
}
