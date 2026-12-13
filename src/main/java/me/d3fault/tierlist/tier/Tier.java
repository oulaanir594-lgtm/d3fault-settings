package me.d3fault.tierlist.tier;

/** Declared lowest to highest. */
public enum Tier {
    LT5, HT5, LT4, HT4, LT3, HT3, LT2, HT2, LT1, HT1;

    public static Tier parse(String name) {
        if (name == null) return null;
        for (Tier tier : values()) {
            if (tier.name().equalsIgnoreCase(name)) return tier;
        }
        return null;
    }

    /** The tier above the given one; null input means unranked. Returns null above HT1. */
    public static Tier after(Tier tier) {
        int next = tier == null ? 0 : tier.ordinal() + 1;
        return next < values().length ? values()[next] : null;
    }
}
