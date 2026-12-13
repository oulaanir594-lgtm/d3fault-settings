package me.d3fault.tierlist.tier;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.util.Notifier;
import org.bukkit.entity.Player;

public final class TierService {
    private final TierPlugin plugin;
    private final Notifier notifier;
    private final AntiFarm antiFarm;

    public TierService(TierPlugin plugin, Notifier notifier) {
        this.plugin = plugin;
        this.notifier = notifier;
        this.antiFarm = new AntiFarm(plugin);
    }

    /** Applies the result of a counted tier-test win. */
    public void recordWin(Player winner, PlayerData winnerData, PlayerData loserData) {
        Tier winnerTier = winnerData.tier();
        Tier loserTier = loserData.tier();
        double before = plugin.progress().fraction(winnerData);
        winnerData.addWin();
        winnerData.addKill();
        loserData.addLoss();
        if (plugin.settings().killsMode) {
            promoteByKills(winner, winnerData);
        } else if (order(loserTier) >= order(winnerTier)) {
            Tier next = Tier.after(winnerTier);
            if (next != null) change(winner, winnerData, next);
        }
        plugin.progress().afterKill(winner, winnerData, winnerTier, before);
        plugin.rankings().rebuildAsync();
    }

    public AntiFarm antiFarm() { return antiFarm; }

    public void recordNormalKill(Player killer, Player victim) {
        Settings settings = plugin.settings();
        if (!settings.killsMode || !settings.countNormalKills) return;
        if (antiFarm.reject(killer, victim) != null) return;
        PlayerData data = plugin.data().get(killer);
        Tier tierBefore = data.tier();
        double before = plugin.progress().fraction(data);
        data.addKill();
        promoteByKills(killer, data);
        plugin.progress().afterKill(killer, data, tierBefore, before);
    }

    private void promoteByKills(Player player, PlayerData data) {
        Tier earned = null;
        for (Tier tier : Tier.values()) {
            if (data.kills() >= plugin.settings().kills(tier)) earned = tier;
        }
        if (order(earned) > order(data.tier())) change(player, data, earned);
    }

    private void change(Player player, PlayerData data, Tier tier) {
        data.setTier(tier);
        notifier.tierUp(player, tier);
        plugin.rankings().rebuildAsync();
    }

    /** Admin override. The effects also play when re-setting a tier, so they can be tested. */
    public void set(PlayerData data, Player online, Tier tier) {
        data.setTier(tier);
        if (online != null && tier != null) notifier.tierUp(online, tier);
        plugin.rankings().rebuildAsync();
    }

    /** Admin edit of the kill count. In KILLS mode this can promote, never demote. */
    public void setKills(PlayerData data, Player online, int kills) {
        Tier tierBefore = data.tier();
        double before = plugin.progress().fraction(data);
        data.setKills(kills);
        if (online != null && plugin.settings().killsMode) {
            promoteByKills(online, data);
            plugin.progress().afterKill(online, data, tierBefore, before);
        }
        plugin.rankings().rebuildAsync();
    }

    public void reset(PlayerData data) {
        data.reset();
        plugin.rankings().rebuildAsync();
    }

    private static int order(Tier tier) {
        return tier == null ? -1 : tier.ordinal();
    }
}
