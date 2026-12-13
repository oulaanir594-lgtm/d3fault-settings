package me.d3fault.tierlist.rank;

import me.d3fault.tierlist.data.PlayerData;

import java.util.Comparator;
import java.util.Locale;

public enum SortType {
    TIER, KILLS, WINS, POINTS, RATIO;

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static SortType parse(String text) {
        for (SortType type : values()) {
            if (type.name().equalsIgnoreCase(text)) return type;
        }
        return null;
    }

    public static double ratio(PlayerData p) { return p.wins() / (double) Math.max(1, p.losses()); }

    private static int order(PlayerData p) { return p.tier() == null ? -1 : p.tier().ordinal(); }

    /** Best first. Operates on private copies, so values cannot change while sorting. */
    Comparator<PlayerData> comparator(java.util.function.ToIntFunction<PlayerData> points) {
        Comparator<PlayerData> base = Comparator.<PlayerData>comparingInt(SortType::order)
                .thenComparingInt(PlayerData::kills).thenComparingInt(PlayerData::wins);
        Comparator<PlayerData> main;
        switch (this) {
            case KILLS: main = Comparator.<PlayerData>comparingInt(PlayerData::kills).thenComparing(base); break;
            case WINS: main = Comparator.<PlayerData>comparingInt(PlayerData::wins).thenComparing(base); break;
            case POINTS: main = Comparator.<PlayerData>comparingInt(points).thenComparing(base); break;
            case RATIO: main = Comparator.<PlayerData>comparingDouble(SortType::ratio).thenComparing(base); break;
            default: main = base;
        }
        return main.reversed();
    }
}
