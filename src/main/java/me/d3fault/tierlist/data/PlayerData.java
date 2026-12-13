package me.d3fault.tierlist.data;

import me.d3fault.tierlist.tier.Tier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mutable player record. All access is synchronized. */
public final class PlayerData {
    private final UUID id;
    private String name;
    private Tier tier;
    private int kills, wins, losses;
    private final Map<UUID, Long> recentWins = new HashMap<>();

    public PlayerData(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    public PlayerData(UUID id, String name, Tier tier, int kills, int wins, int losses, Map<UUID, Long> recent) {
        this(id, name);
        this.tier = tier;
        this.kills = kills;
        this.wins = wins;
        this.losses = losses;
        recentWins.putAll(recent);
    }

    public UUID id() { return id; }
    public synchronized String name() { return name; }
    public synchronized Tier tier() { return tier; }
    public synchronized int kills() { return kills; }
    public synchronized int wins() { return wins; }
    public synchronized int losses() { return losses; }
    public synchronized Map<UUID, Long> recentWins() { return new HashMap<>(recentWins); }
    public synchronized void setName(String name) { this.name = name; }
    public synchronized void setTier(Tier tier) { this.tier = tier; }
    public synchronized void addKill() { kills++; }
    public synchronized void setKills(int value) { kills = Math.max(0, value); }

    /** Clears tier, statistics and the repeat-win history. */
    public synchronized void reset() {
        tier = null;
        kills = 0;
        wins = 0;
        losses = 0;
        recentWins.clear();
    }
    public synchronized void addWin() { wins++; }
    public synchronized void addLoss() { losses++; }

    /** Returns false if this opponent was already beaten inside the window; otherwise records the win. */
    public synchronized boolean claimWin(UUID opponent, long windowMillis) {
        long now = System.currentTimeMillis();
        recentWins.values().removeIf(time -> now - time >= windowMillis);
        if (recentWins.containsKey(opponent)) return false;
        recentWins.put(opponent, now);
        return true;
    }

    /** True if this player was credited against the opponent inside the window. */
    public synchronized boolean beatRecently(UUID opponent, long windowMillis) {
        Long time = recentWins.get(opponent);
        return time != null && System.currentTimeMillis() - time < windowMillis;
    }

    public synchronized PlayerData copy() {
        return new PlayerData(id, name, tier, kills, wins, losses, recentWins);
    }
}
