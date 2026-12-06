package me.d3fault.settings;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Reads and flips switches. This class holds no feature logic: a permission switch runs the
 * grant or revoke command, a command switch runs the feature's own toggle command.
 *
 * A permission plugin applies a change a moment after its command ran, so a flip is remembered
 * for a few seconds and shown right away. It is forgotten as soon as the real state agrees.
 */
final class Toggles {
    enum State { ON, OFF, UNKNOWN }

    enum Result { OK, FAILED, COOLDOWN }

    private static final long PENDING_MILLIS = 3000L;

    private static final class Pending {
        final State state;
        final long until;

        Pending(State state, long until) {
            this.state = state;
            this.until = until;
        }
    }

    private final SettingsPlugin plugin;
    private final Map<UUID, Map<String, Pending>> pending = new HashMap<>();
    private final Map<UUID, Long> lastFlip = new HashMap<>();
    /** Seconds still to wait after a COOLDOWN result. */
    private int waitSeconds;

    Toggles(SettingsPlugin plugin) { this.plugin = plugin; }

    int waitSeconds() { return waitSeconds; }

    State state(Player player, Toggle toggle) {
        State actual = actual(player, toggle);
        Map<String, Pending> mine = pending.get(player.getUniqueId());
        Pending p = mine == null ? null : mine.get(toggle.id);
        if (p == null) return actual;
        if (System.currentTimeMillis() > p.until || actual == p.state) {
            mine.remove(toggle.id);
            return actual;
        }
        return p.state;
    }

    private State actual(Player player, Toggle toggle) {
        if (toggle.type == Toggle.Type.PERMISSION) {
            boolean has = player.hasPermission(toggle.permission);
            return (has != toggle.inverted) ? State.ON : State.OFF;
        }
        if (toggle.statePlaceholder.isEmpty() || !plugin.papi()) return State.UNKNOWN;
        String value;
        try {
            value = Papi.apply(player, toggle.statePlaceholder);
        } catch (Throwable t) {
            return State.UNKNOWN;
        }
        if (value == null) return State.UNKNOWN;
        value = Text.strip(value).trim().toLowerCase(Locale.ROOT);
        switch (value) {
            case "true": case "on": case "enabled": case "enable": case "yes": case "1":
                return State.ON;
            case "false": case "off": case "disabled": case "disable": case "no": case "0":
                return State.OFF;
            default:
                return State.UNKNOWN;
        }
    }

    /** Flips the switch for an online player. */
    Result flip(Player player, Toggle toggle) {
        Cfg cfg = plugin.cfg();
        long now = System.currentTimeMillis();
        if (cfg.cooldownEnabled && cfg.cooldownSeconds > 0) {
            Long last = lastFlip.get(player.getUniqueId());
            if (last != null && now - last < cfg.cooldownSeconds * 1000L) {
                waitSeconds = (int) Math.max(1, (cfg.cooldownSeconds * 1000L - (now - last) + 999) / 1000);
                return Result.COOLDOWN;
            }
        }
        State current = state(player, toggle);
        boolean ok;
        State target = State.UNKNOWN;
        if (toggle.type == Toggle.Type.PERMISSION) {
            target = current == State.ON ? State.OFF : State.ON;
            // ON means "has the permission" unless inverted, where ON means "does not have it".
            boolean wantPermission = (target == State.ON) != toggle.inverted;
            String template = wantPermission ? cfg.grant : cfg.revoke;
            ok = console(template.replace("%permission%", toggle.permission), player);
        } else {
            String line = toggle.command;
            ok = toggle.console ? console(line, player)
                    : player.performCommand(line.replace("%player%", player.getName()));
            if (current != State.UNKNOWN) target = current == State.ON ? State.OFF : State.ON;
        }
        if (!ok) {
            plugin.getLogger().warning("Could not flip '" + toggle.id + "' for " + player.getName()
                    + ": the server does not know the command: "
                    + (toggle.type == Toggle.Type.PERMISSION
                    ? (target == State.ON != toggle.inverted ? cfg.grant : cfg.revoke) : toggle.command));
            return Result.FAILED;
        }
        lastFlip.put(player.getUniqueId(), now);
        if (target != State.UNKNOWN) {
            pending.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
                    .put(toggle.id, new Pending(target, now + PENDING_MILLIS));
        }
        return Result.OK;
    }

    private boolean console(String template, Player player) {
        String line = template.replace("%player%", player.getName());
        if (line.startsWith("/")) line = line.substring(1);
        try {
            return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
        } catch (Exception e) {
            plugin.getLogger().warning("Command failed: " + line + " (" + e + ")");
            return false;
        }
    }

    void forget(UUID id) {
        pending.remove(id);
        lastFlip.remove(id);
    }
}
