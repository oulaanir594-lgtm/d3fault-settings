package dev.baltop;

import com.destroystokyo.paper.profile.PlayerProfile;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitTask;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Thread-safe, immutable-snapshot leaderboard cache.
 * Readers (GUI, commands) only ever touch the volatile snapshot; writers swap it atomically.
 */
public final class EconomyCacheManager {

    public static final int PAGE_SIZE = 28;
    public static final int HARD_MAX_PAGES = 8;
    private static final long MANUAL_COOLDOWN_MS = 5_000L;

    public record Entry(UUID uuid, String name, double balance) {}

    public record Standing(int rank, double balance) {}

    private record Snapshot(List<Entry> sorted, Map<UUID, Integer> ranks, Map<UUID, Entry> byId) {}

    private static final Snapshot EMPTY = new Snapshot(List.of(), Map.of(), Map.of());

    private final BaltopPlugin plugin;
    private final Economy economy;

    private volatile Snapshot snapshot = EMPTY;
    private final Object lock = new Object();

    private final Map<UUID, PlayerProfile> profiles = new ConcurrentHashMap<>();
    private final Set<UUID> fetching = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private volatile long lastRefresh = 0L;
    private BukkitTask task;

    // settings (volatile: reloaded from the main thread, read from async threads)
    private volatile double minBalance;
    private volatile long maxInactiveMillis;
    private volatile Set<String> excluded = Set.of();
    private volatile boolean prefetchHeads;
    private volatile int maxHeadFetches;
    private volatile String symbol;
    private volatile int shortDecimals;
    private volatile List<String> suffixes;
    private volatile String exactPattern;

    public EconomyCacheManager(BaltopPlugin plugin, Economy economy) {
        this.plugin = plugin;
        this.economy = economy;
        reloadSettings();
    }

    // ------------------------------------------------------------ lifecycle

    public void reloadSettings() {
        FileConfiguration c = plugin.getConfig();
        minBalance = c.getDouble("cache.min-balance", 0.01D);
        maxInactiveMillis = Math.max(0, c.getLong("cache.max-inactive-days", 0L)) * 86_400_000L;
        Set<String> ex = new HashSet<>();
        for (String s : c.getStringList("cache.exclude-names")) ex.add(s.toLowerCase(Locale.ROOT));
        excluded = ex;
        prefetchHeads = c.getBoolean("cache.prefetch-heads", true);
        maxHeadFetches = Math.max(1, c.getInt("cache.max-head-fetches-per-cycle", 30));
        symbol = c.getString("format.currency-symbol", "$");
        shortDecimals = Math.max(0, Math.min(4, c.getInt("format.short-decimals", 2)));
        List<String> suf = c.getStringList("format.suffixes");
        suffixes = suf.isEmpty() ? List.of("", "K", "M", "B", "T", "Q") : List.copyOf(suf);
        exactPattern = c.getString("format.exact-pattern", "#,##0.00");
    }

    public void start() {
        refreshAsync(null, true);
        restartTask();
    }

    public void restartTask() {
        if (task != null) task.cancel();
        long ticks = Math.max(5L, plugin.getConfig().getLong("cache.refresh-seconds", 60L)) * 20L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> refreshAsync(null, true), ticks, ticks);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    // ------------------------------------------------------------ refresh

    /**
     * Rebuilds the snapshot asynchronously. {@code onDoneMainThread} runs on the main thread
     * (immediately if the refresh was skipped by the cooldown or is already running).
     */
    public void refreshAsync(Runnable onDoneMainThread, boolean force) {
        long now = System.currentTimeMillis();
        boolean throttled = !force && now - lastRefresh < MANUAL_COOLDOWN_MS;
        if (throttled || !plugin.isEnabled() || !refreshing.compareAndSet(false, true)) {
            if (onDoneMainThread != null) onDoneMainThread.run();
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                rebuild();
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Leaderboard refresh failed", t);
            } finally {
                lastRefresh = System.currentTimeMillis();
                refreshing.set(false);
            }
            if (onDoneMainThread != null) plugin.sync(onDoneMainThread);
        });
    }

    private void rebuild() {
        long now = System.currentTimeMillis();
        long inactive = maxInactiveMillis;
        double min = minBalance;
        Set<String> ex = excluded;

        List<Entry> list = new ArrayList<>();
        for (OfflinePlayer op : Bukkit.getOfflinePlayers()) {
            String name = op.getName();
            if (name == null) continue;
            if (ex.contains(name.toLowerCase(Locale.ROOT))) continue;
            if (inactive > 0 && !op.isOnline() && now - op.getLastPlayed() > inactive) continue;
            try {
                if (!economy.hasAccount(op)) continue;
                double bal = economy.getBalance(op);
                if (bal < min) continue;
                list.add(new Entry(op.getUniqueId(), name, bal));
            } catch (Exception ignored) {
                // a misbehaving economy backend must not break the whole refresh
            }
        }
        synchronized (lock) {
            publish(list);
        }
        if (prefetchHeads) prefetchHeads();
    }

    private void publish(List<Entry> list) {
        List<Entry> sorted = new ArrayList<>(list);
        sorted.sort((a, b) -> {
            int c = Double.compare(b.balance(), a.balance());
            return c != 0 ? c : a.name().compareToIgnoreCase(b.name());
        });
        Map<UUID, Integer> ranks = new HashMap<>(sorted.size() * 2);
        Map<UUID, Entry> byId = new HashMap<>(sorted.size() * 2);
        for (int i = 0; i < sorted.size(); i++) {
            Entry e = sorted.get(i);
            ranks.put(e.uuid(), i + 1);
            byId.put(e.uuid(), e);
        }
        snapshot = new Snapshot(Collections.unmodifiableList(sorted), ranks, byId);
    }

    /** Applies a freshly read balance to the snapshot (cheap no-op when nothing changed). */
    public void touch(OfflinePlayer op, double balance) {
        String name = op.getName();
        if (name == null) return;
        UUID id = op.getUniqueId();
        Entry old = snapshot.byId().get(id);
        if (old != null && Double.compare(old.balance(), balance) == 0) return;
        if (old == null && balance < minBalance) return;
        synchronized (lock) {
            List<Entry> list = new ArrayList<>(snapshot.sorted());
            list.removeIf(e -> e.uuid().equals(id));
            if (balance >= minBalance && !excluded.contains(name.toLowerCase(Locale.ROOT))) {
                list.add(new Entry(id, name, balance));
            }
            publish(list);
        }
    }

    // ------------------------------------------------------------ queries

    public int size() {
        return snapshot.sorted().size();
    }

    public int maxPages() {
        return Math.max(1, Math.min(HARD_MAX_PAGES, plugin.getConfig().getInt("leaderboard.max-pages", HARD_MAX_PAGES)));
    }

    public int totalPages() {
        int visible = size();
        int pages = (int) Math.ceil(visible / (double) PAGE_SIZE);
        return Math.max(1, Math.min(maxPages(), pages));
    }

    public int pageOfRank(int rank) {
        return (rank - 1) / PAGE_SIZE + 1;
    }

    /** Entries of a 1-based page. The absolute rank of entry i is (page-1)*PAGE_SIZE+i+1. */
    public List<Entry> page(int page) {
        List<Entry> all = snapshot.sorted();
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(all.size(), Math.min(from + PAGE_SIZE, maxPages() * PAGE_SIZE));
        if (from >= to) return List.of();
        return all.subList(from, to);
    }

    public int rankOf(UUID uuid) {
        Integer r = snapshot.ranks().get(uuid);
        return r == null ? -1 : r;
    }

    public Entry find(UUID uuid) {
        return snapshot.byId().get(uuid);
    }

    public Entry findByName(String name) {
        for (Entry e : snapshot.sorted()) {
            if (e.name().equalsIgnoreCase(name)) return e;
        }
        return null;
    }

    public List<String> namesStartingWith(String prefix, int limit) {
        List<String> out = new ArrayList<>();
        for (Entry e : snapshot.sorted()) {
            if (e.name().regionMatches(true, 0, prefix, 0, prefix.length())) {
                out.add(e.name());
                if (out.size() >= limit) break;
            }
        }
        return out;
    }

    /** Main thread only: reads the viewer's live balance and updates the snapshot. */
    public Standing standing(Player player) {
        double bal = economy.getBalance(player);
        touch(player, bal);
        return new Standing(rankOf(player.getUniqueId()), bal);
    }

    // ------------------------------------------------------------ heads

    /** Main thread only. Uses cached textures when available. */
    public ItemStack head(UUID uuid, String name) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        PlayerProfile profile = profiles.get(uuid);
        if (profile == null) {
            Player online = Bukkit.getPlayer(uuid);
            profile = online != null ? online.getPlayerProfile() : Bukkit.createProfile(uuid, name);
        }
        meta.setPlayerProfile(profile);
        item.setItemMeta(meta);
        return item;
    }

    private void prefetchHeads() {
        List<Entry> sorted = snapshot.sorted();
        int limit = Math.min(sorted.size(), maxPages() * PAGE_SIZE);
        int budget = maxHeadFetches;
        for (int i = 0; i < limit && budget > 0; i++) {
            Entry e = sorted.get(i);
            UUID id = e.uuid();
            if (profiles.containsKey(id) || !fetching.add(id)) continue;
            budget--;
            PlayerProfile profile = Bukkit.createProfile(id, e.name());
            if (profile.hasTextures()) {
                profiles.put(id, profile);
                fetching.remove(id);
                continue;
            }
            try {
                profile.update().whenComplete((result, error) -> {
                    // On failure keep the unresolved profile: the client resolves it by UUID.
                    profiles.put(id, error == null && result != null ? result : profile);
                    fetching.remove(id);
                });
            } catch (Throwable t) {
                profiles.put(id, profile);
                fetching.remove(id);
            }
        }
    }

    // ------------------------------------------------------------ formatting

    /** 1540000 -> $1.54M, 250400 -> $250.4K */
    public String formatShort(double value) {
        boolean negative = value < 0;
        double abs = Math.abs(value);
        List<String> suf = suffixes;
        int idx = 0;
        while (abs >= 1000D && idx < suf.size() - 1) {
            abs /= 1000D;
            idx++;
        }
        String num = BigDecimal.valueOf(abs)
                .setScale(shortDecimals, RoundingMode.DOWN)
                .stripTrailingZeros()
                .toPlainString();
        return (negative ? "-" : "") + symbol + num + suf.get(idx);
    }

    public String formatExact(double value) {
        DecimalFormat df;
        try {
            df = new DecimalFormat(exactPattern, DecimalFormatSymbols.getInstance(Locale.US));
        } catch (IllegalArgumentException ex) {
            df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        }
        return symbol + df.format(value);
    }
}
