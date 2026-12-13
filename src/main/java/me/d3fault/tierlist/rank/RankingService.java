package me.d3fault.tierlist.rank;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.tier.Tier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cached leaderboards. One immutable snapshot holds the sorted boards, a position index
 * (O(1) rank lookups) and the players grouped by tier. Entries are copies and read only.
 */
public final class RankingService {
    private static final class Snapshot {
        final Map<SortType, List<PlayerData>> boards = new EnumMap<>(SortType.class);
        final Map<SortType, Map<UUID, Integer>> ranks = new EnumMap<>(SortType.class);
        final Map<Tier, List<PlayerData>> tiers = new EnumMap<>(Tier.class);
        final long time = System.currentTimeMillis();
    }

    private final TierPlugin plugin;
    private final AtomicBoolean queued = new AtomicBoolean();
    private volatile Snapshot snapshot = new Snapshot();

    public RankingService(TierPlugin plugin) { this.plugin = plugin; }

    /** Coalesced: many calls in a row (a duel win, a tier change) trigger a single rebuild. */
    public void rebuildAsync() {
        if (!plugin.isEnabled() || !queued.compareAndSet(false, true)) return;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            queued.set(false);
            rebuildNow();
        });
    }

    /** Call after cancelling tasks: a cancelled rebuild would otherwise stay marked as queued forever. */
    public void resetQueue() { queued.set(false); }

    public synchronized void rebuildNow() {
        Settings settings = plugin.settings();
        List<PlayerData> copies = new ArrayList<>();
        for (PlayerData data : plugin.data().all()) {
            PlayerData copy = data.copy();
            if (copy.tier() != null || copy.kills() + copy.wins() + copy.losses() > 0) copies.add(copy);
        }
        Snapshot next = new Snapshot();
        for (SortType type : SortType.values()) {
            List<PlayerData> list = new ArrayList<>(copies);
            list.sort(type.comparator(p -> settings.points(p.tier())));
            Map<UUID, Integer> index = new HashMap<>(list.size() * 2);
            for (int i = 0; i < list.size(); i++) index.put(list.get(i).id(), i + 1);
            next.boards.put(type, Collections.unmodifiableList(list));
            next.ranks.put(type, index);
            if (type == SortType.TIER) {
                for (Tier tier : Tier.values()) next.tiers.put(tier, new ArrayList<PlayerData>());
                for (PlayerData p : list) {
                    if (p.tier() != null) next.tiers.get(p.tier()).add(p);
                }
                for (Tier tier : Tier.values()) next.tiers.put(tier, Collections.unmodifiableList(next.tiers.get(tier)));
            }
        }
        snapshot = next;
    }

    public List<PlayerData> board(SortType type) {
        List<PlayerData> list = snapshot.boards.get(type);
        return list == null ? Collections.<PlayerData>emptyList() : list;
    }

    /** Players of one tier, best first. */
    public List<PlayerData> tier(Tier tier) {
        List<PlayerData> list = tier == null ? null : snapshot.tiers.get(tier);
        return list == null ? Collections.<PlayerData>emptyList() : list;
    }

    /** 1-based position, 0 if unranked. */
    public int rank(UUID id, SortType type) {
        Map<UUID, Integer> index = snapshot.ranks.get(type);
        Integer rank = index == null ? null : index.get(id);
        return rank == null ? 0 : rank;
    }

    /** Seconds since the boards were last rebuilt. */
    public long ageSeconds() { return Math.max(0, (System.currentTimeMillis() - snapshot.time) / 1000L); }

    public String value(PlayerData p, SortType type) {
        switch (type) {
            case KILLS: return String.valueOf(p.kills());
            case WINS: return String.valueOf(p.wins());
            case POINTS: return String.valueOf(plugin.settings().points(p.tier()));
            case RATIO: return String.format(Locale.ROOT, "%.2f", SortType.ratio(p));
            default: return p.kills() + " kills";
        }
    }
}
