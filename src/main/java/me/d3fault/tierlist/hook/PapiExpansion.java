package me.d3fault.tierlist.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.rank.SortType;
import me.d3fault.tierlist.tier.Tier;
import org.bukkit.OfflinePlayer;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads only thread-safe state, because requests may be asynchronous. */
public final class PapiExpansion extends PlaceholderExpansion {
    private static final Pattern TOP = Pattern.compile("top_(?:(kills|wins|points|ratio|tier)_)?(\\d+)_(\\w+)");
    private final TierPlugin plugin;

    public PapiExpansion(TierPlugin plugin) { this.plugin = plugin; }

    @Override
    public String getIdentifier() { return "tiers"; }

    @Override
    public String getAuthor() { return "d3fault"; }

    @Override
    public String getVersion() { return plugin.getDescription().getVersion(); }

    @Override
    public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        Settings s = plugin.settings();
        if (params.startsWith("count_")) {
            Tier tier = Tier.parse(params.substring(6));
            return tier == null ? null : String.valueOf(plugin.rankings().tier(tier).size());
        }
        Matcher m = TOP.matcher(params);
        if (m.matches()) return top(m);
        if (params.equals("gamemode")) return s.gamemode;
        if (params.equals("queue_size")) return String.valueOf(plugin.duels().queueSize());
        if (player == null) return "";
        if (params.equals("in_queue")) return String.valueOf(plugin.duels().queued(player.getUniqueId()));
        PlayerData data = plugin.data().find(player.getUniqueId());
        if (data == null) data = new PlayerData(player.getUniqueId(), "");
        Tier tier = data.tier();
        Tier next = Tier.after(tier);
        switch (params) {
            case "tier": return tier == null ? "Unranked" : tier.name();
            case "tier_colored": return s.colored(tier);
            case "tier_color": return s.color(tier);
            case "prefix": return tier == null ? "" : s.color(tier) + "[" + tier.name() + "] ";
            case "kills": return String.valueOf(data.kills());
            case "wins": return String.valueOf(data.wins());
            case "losses": return String.valueOf(data.losses());
            case "points": return String.valueOf(s.points(tier));
            case "rank": return String.valueOf(plugin.rankings().rank(player.getUniqueId(), SortType.TIER));
            case "progress": return String.valueOf((int) Math.round(plugin.progress().fraction(data) * 100));
            case "progress_bar": return plugin.progress().textBar(plugin.progress().fraction(data));
            case "next_tier": return next == null ? "-" : next.name();
            case "kills_needed":
                return String.valueOf(next == null || !s.killsMode ? 0 : Math.max(0, s.kills(next) - data.kills()));
            default: return null;
        }
    }

    private String top(Matcher m) {
        SortType sort = m.group(1) == null ? SortType.TIER : SortType.parse(m.group(1));
        List<PlayerData> board = plugin.rankings().board(sort);
        int index;
        try {
            index = Integer.parseInt(m.group(2)) - 1;
        } catch (NumberFormatException e) {
            return null;
        }
        if (index < 0 || index >= board.size()) return "-";
        PlayerData p = board.get(index);
        switch (m.group(3)) {
            case "name": return p.name();
            case "tier": return p.tier() == null ? "Unranked" : p.tier().name();
            case "tier_colored": return plugin.settings().colored(p.tier());
            case "kills": return String.valueOf(p.kills());
            case "wins": return String.valueOf(p.wins());
            case "points": return String.valueOf(plugin.settings().points(p.tier()));
            case "value": return plugin.rankings().value(p, sort);
            default: return null;
        }
    }
}
