package me.d3fault.tierlist.tier;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import org.bukkit.entity.Player;

import java.net.InetSocketAddress;

/** Decides whether a kill or duel win may be credited. */
public final class AntiFarm {
    private final TierPlugin plugin;

    public AntiFarm(TierPlugin plugin) { this.plugin = plugin; }

    /** Returns null if the win counts (and records it), otherwise the reason it does not. */
    public String reject(Player winner, Player loser) {
        Settings s = plugin.settings();
        if (s.blockSameIp && sameAddress(winner, loser)) return "both accounts share an IP address";
        PlayerData winnerData = plugin.data().get(winner);
        long window = s.repeatMinutes * 60000L;
        if (s.blockTradeBack && plugin.data().get(loser).beatRecently(winner.getUniqueId(), window)) {
            return "taking turns with the same opponent";
        }
        if (!winnerData.claimWin(loser.getUniqueId(), window)) return "you beat this player too recently";
        return null;
    }

    private static boolean sameAddress(Player a, Player b) {
        InetSocketAddress first = a.getAddress();
        InetSocketAddress second = b.getAddress();
        return first != null && second != null && first.getAddress() != null
                && first.getAddress().equals(second.getAddress());
    }
}
