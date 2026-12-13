package me.d3fault.tierlist.config;

import me.d3fault.tierlist.tier.Tier;
import me.d3fault.tierlist.util.Text;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Immutable snapshot of config.yml, safe to read from any thread. */
public final class Settings {
    public final String gamemode, menuMode, duelWorld;
    public final boolean killsMode, countNormalKills;
    public final int refreshSeconds, saveSeconds, radius, countdown, timeout, repeatMinutes;
    public final List<String> whitelist;
    public final boolean chatPrefix, tabPrefix, blockSameIp, blockTradeBack;
    public final int minDuelSeconds;
    public final String kitName;
    /** Colored server name from the prefix: setting. Used in chat messages, menu titles and the help. */
    public final String name;
    public final boolean keepInventory, useOwnKit, breakBlocks;
    public final int lootSeconds, maxChangedBlocks, maxMatches, maxSearches;
    private final Map<Tier, String> icons = new EnumMap<>(Tier.class);
    private final Map<Tier, String> colors = new EnumMap<>(Tier.class);
    private final Map<Tier, Integer> kills = new EnumMap<>(Tier.class);
    private final Map<Tier, Integer> points = new EnumMap<>(Tier.class);
    private final Map<Tier, Integer> models = new EnumMap<>(Tier.class);
    private final Map<Tier, String> prefixes = new EnumMap<>(Tier.class);
    private final Map<String, String> messages;
    public final boolean progressEnabled;
    public final int progressSeconds, completeSeconds, barLength, guiRefreshSeconds;
    public final String barFilled, barEmpty, tagFormat;

    public Settings(FileConfiguration c) {
        gamemode = c.getString("gamemode", "CPVP");
        menuMode = c.getString("menu-mode", "AUTO").toUpperCase(java.util.Locale.ROOT);
        killsMode = !"QUEUE".equalsIgnoreCase(c.getString("progression-mode"));
        countNormalKills = c.getBoolean("count-normal-kills");
        refreshSeconds = Math.max(5, c.getInt("leaderboard-refresh-seconds", 60));
        saveSeconds = Math.max(30, c.getInt("save-seconds", 300));
        duelWorld = c.getString("duel.world", "world");
        radius = Math.max(50, c.getInt("duel.radius", 10000));
        countdown = Math.max(1, c.getInt("duel.countdown-seconds", 5));
        timeout = Math.max(30, c.getInt("duel.timeout-seconds", 600));
        repeatMinutes = Math.max(0, c.getInt("duel.repeat-win-minutes", 30));
        whitelist = Collections.unmodifiableList(c.getStringList("duel.command-whitelist"));
        chatPrefix = c.getBoolean("chat-prefix", true);
        tabPrefix = c.getBoolean("tab-prefix", true);
        blockSameIp = c.getBoolean("anti-farm.block-same-ip", true);
        blockTradeBack = c.getBoolean("anti-farm.block-trade-back", true);
        minDuelSeconds = Math.max(0, c.getInt("anti-farm.min-duel-seconds", 8));
        keepInventory = c.getBoolean("duel.keep-inventory", false);
        useOwnKit = c.getBoolean("duel.use-own-kit", true);
        lootSeconds = Math.max(0, c.getInt("duel.loot-seconds", 8));
        breakBlocks = c.getBoolean("duel.break-blocks", true);
        maxChangedBlocks = Math.max(100, c.getInt("duel.max-changed-blocks", 3000));
        maxMatches = Math.max(1, c.getInt("queue.max-matches-per-second", 4));
        maxSearches = Math.max(1, c.getInt("queue.max-searches", 3));
        name = Text.color(c.getString("prefix", "&c&lDF3TIERS"));
        kitName = Text.color(c.getString("duel.kit-name", "&b&lCPVP"));
        progressEnabled = c.getBoolean("progress.enabled", true);
        progressSeconds = Math.max(1, c.getInt("progress.show-seconds", 5));
        completeSeconds = Math.max(1, c.getInt("progress.completed-seconds", 4));
        barLength = Math.max(5, Math.min(40, c.getInt("progress.bar-length", 20)));
        barFilled = c.getString("progress.filled", "\u2588");
        barEmpty = c.getString("progress.empty", "\u2591");
        guiRefreshSeconds = Math.max(1, c.getInt("leaderboard-gui-refresh-seconds", 5));
        tagFormat = c.getString("tag-format", "&8[{tier}&8] &r");
        String[] iconDefaults = {"COAL", "FLINT", "IRON_INGOT", "GOLD_INGOT", "REDSTONE", "EMERALD", "DIAMOND",
                "DIAMOND_BLOCK", "END_CRYSTAL|NETHER_STAR", "NETHER_STAR"};
        int[] defaults = {8, 15, 25, 40, 60, 85, 115, 150, 190, 240};
        for (Tier tier : Tier.values()) {
            String path = "tiers." + tier.name() + ".";
            icons.put(tier, c.getString(path + "icon", iconDefaults[tier.ordinal()]));
            colors.put(tier, Text.color(c.getString(path + "color", "&7")));
            kills.put(tier, c.getInt(path + "kills", defaults[tier.ordinal()]));
            points.put(tier, c.getInt(path + "points", tier.ordinal() + 1));
            models.put(tier, c.getInt(path + "model", 0));
        }
        for (Tier tier : Tier.values()) {
            prefixes.put(tier, Text.color(tagFormat.replace("{tier}", colors.get(tier) + tier.name())));
        }
        Map<String, String> map = new HashMap<>();
        String[][] messageDefaults = {
                {"not-counted", "&eThis fight does not count: {reason}."},
                {"progress-title", "&b\u2694 {tier} &7\u279c {next} &8| &f{kills}&7/&f{goal} &8(&a{percent}%&8)"},
                {"progress-fill", "&b\u2694 {tier} &8(&a{percent}%&8)"},
                {"progress-max", "&6\u2605 {tier} &7- highest tier reached &6\u2605"},
                {"progress-completed", "&a&l\u2714 COMPLETED &8| {tier}"},
                {"progress-chat", "&b\u2694 {bar} &f{kills}&7/&f{goal} &7to {next}"},
                {"refreshed", "&a\u21bb Leaderboards refreshed."},
                {"refresh-wait", "&cPlease wait a moment before refreshing again."},
                {"updated-ago", "&7Updated {seconds}s ago"},
                {"draw-offered", "&e{player} offers a draw. Type &f/draw &eto accept."},
                {"draw-sent", "&eDraw offered. It expires in 30 seconds."},
                {"draw-none", "&cYou are not in a duel."},
                {"loot", "&aPick up the loot. You return in {seconds}s."},
                {"tier-up-title", "&b&l\u25c6 TIER UP \u25c6"},
                {"tier-up-broadcast", "&b\u25c6 &6&lTIER UP &8\u00bb &f{player} &7reached tier {tier}&7!"},
                {"match-title", "&b&l\u25c6 MATCH FOUND \u25c6"},
                {"match-subtitle", "&7vs &f{player}"},
                {"queue-bar", "&c&lDF3TIERS &7Searching... &f{seconds}s &8| &7In queue: &f{size}"},
        };
        for (String[] pair : messageDefaults) map.put(pair[0], Text.color(pair[1]));
        if (c.getConfigurationSection("messages") != null) {
            for (String key : c.getConfigurationSection("messages").getKeys(false)) {
                map.put(key, Text.color(c.getString("messages." + key, key)));
            }
        }
        // Servers upgrading from 1.4 still have the old default prefix in their config.yml.
        map.put("prefix", name + Text.color(" &r"));
        messages = Collections.unmodifiableMap(map);
    }

    public String color(Tier tier) { return tier == null ? Text.color("&8") : colors.get(tier); }
    public String colored(Tier tier) { return color(tier) + (tier == null ? "Unranked" : tier.name()); }
    public String icon(Tier tier) { return tier == null ? "PAPER" : icons.get(tier); }

    /** CustomModelData for the tier icon (resource pack items and blocks), 0 when unset. */
    public int model(Tier tier) { return tier == null ? 0 : models.get(tier); }

    /** "[HT1] " in the tier color, or empty when unranked. Precomputed. */
    public String prefix(Tier tier) { return tier == null ? "" : prefixes.get(tier); }

    public int kills(Tier tier) { return kills.get(tier); }
    public int points(Tier tier) { return tier == null ? 0 : points.get(tier); }

    /** Message by key; pairs are placeholder name followed by value. */
    public String message(String key, Object... pairs) {
        String text = messages.containsKey(key) ? messages.get(key) : key;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            text = text.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        }
        return text;
    }

    public String prefixed(String key, Object... pairs) {
        return message("prefix") + message(key, pairs);
    }
}
