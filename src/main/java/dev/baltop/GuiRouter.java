package dev.baltop;

import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;
import java.util.logging.Level;

import static dev.baltop.BaltopPlugin.ph;

/** Chooses between the Dialog and Chest renderers per player. */
public final class GuiRouter {

    public enum Mode {
        AUTO, DIALOG, CHEST;

        public static Mode parse(String s) {
            if (s == null) return null;
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
    }

    public interface LeaderboardGui {
        void open(Player player, int page);
    }

    private final BaltopPlugin plugin;
    private final EconomyCacheManager cache;
    private final ClientVersionDetector detector;
    private final NamespacedKey modeKey;
    private final LegacyChestGui legacy;
    private final LeaderboardGui modern; // null when the Dialog API is unavailable

    public GuiRouter(BaltopPlugin plugin, EconomyCacheManager cache, ClientVersionDetector detector) {
        this.plugin = plugin;
        this.cache = cache;
        this.detector = detector;
        this.modeKey = new NamespacedKey(plugin, "gui_mode");
        this.legacy = new LegacyChestGui(plugin, cache, this);

        LeaderboardGui dialog = null;
        if (detector.isDialogApiAvailable()) {
            try {
                dialog = new ModernDialogGui(plugin, cache, this);
            } catch (Throwable t) { // LinkageError on API mismatch
                plugin.getLogger().log(Level.WARNING, "Dialog GUI unavailable, using chest GUI only", t);
            }
        }
        this.modern = dialog;
    }

    public LegacyChestGui legacy() {
        return legacy;
    }

    // ------------------------------------------------------------ mode logic

    public Mode serverMode() {
        Mode m = Mode.parse(plugin.getConfig().getString("gui-mode", "AUTO"));
        return m == null ? Mode.AUTO : m;
    }

    /** The mode the player asked for (their own choice if allowed, else the server default). */
    public Mode playerMode(Player player) {
        if (plugin.getConfig().getBoolean("allow-player-toggle", true)) {
            String stored = player.getPersistentDataContainer().get(modeKey, PersistentDataType.STRING);
            Mode m = Mode.parse(stored);
            if (m != null) return m;
        }
        return serverMode();
    }

    public void setPlayerMode(Player player, Mode mode) {
        player.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, mode.name());
    }

    public boolean canRenderDialog(Player player) {
        return modern != null && detector.clientSupportsDialogs(player);
    }

    /** The interface that will actually be shown: DIALOG or CHEST. */
    public Mode activeMode(Player player) {
        if (playerMode(player) == Mode.CHEST) return Mode.CHEST;
        return canRenderDialog(player) ? Mode.DIALOG : Mode.CHEST;
    }

    // ------------------------------------------------------------ opening

    public void open(Player player, int page) {
        if (activeMode(player) == Mode.DIALOG) {
            try {
                modern.open(player, page);
                return;
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Dialog failed for " + player.getName() + ", falling back to chest", t);
            }
        }
        legacy.open(player, page);
    }

    /** Shared behaviour of the "your rank" button in both renderers. */
    public void handleRankClick(Player player, int rank, int currentPage) {
        click(player);
        if (rank > 0) {
            int target = cache.pageOfRank(rank);
            if (target <= cache.totalPages() && target != currentPage) {
                open(player, target);
                return;
            }
        }
        cache.refreshAsync(() -> {
            if (player.isOnline()) open(player, currentPage);
        }, false);
    }

    public void click(Player player) {
        String sound = plugin.getConfig().getString("sounds.click", "ui.button.click");
        if (sound != null && !sound.isBlank()) {
            player.playSound(player.getLocation(), sound, 0.6f, 1.2f);
        }
    }

    // ------------------------------------------------------------ placeholders

    static String rankText(BaltopPlugin plugin, int rank) {
        return rank > 0 ? "#" + rank : plugin.getConfig().getString("messages.unranked", "unranked");
    }

    static TagResolver viewerResolver(BaltopPlugin plugin, EconomyCacheManager cache,
                                      EconomyCacheManager.Standing st, int page, int pages) {
        return TagResolver.resolver(
                ph("page", String.valueOf(page)),
                ph("pages", String.valueOf(pages)),
                ph("total", String.valueOf(cache.size())),
                ph("your_rank", rankText(plugin, st.rank())),
                ph("your_balance", cache.formatShort(st.balance())),
                ph("your_exact", cache.formatExact(st.balance()))
        );
    }

    static TagResolver entryResolver(EconomyCacheManager cache, int rank, EconomyCacheManager.Entry e) {
        return TagResolver.resolver(
                ph("rank", String.valueOf(rank)),
                ph("player", e.name()),
                ph("balance", cache.formatShort(e.balance())),
                ph("exact", cache.formatExact(e.balance()))
        );
    }

    static TagResolver actionResolver(BaltopPlugin plugin, EconomyCacheManager cache,
                                      EconomyCacheManager.Standing st, int page) {
        boolean jump = st.rank() > 0
                && cache.pageOfRank(st.rank()) <= cache.totalPages()
                && cache.pageOfRank(st.rank()) != page;
        String text = plugin.getConfig().getString(jump ? "gui.texts.jump" : "gui.texts.refresh", "");
        return ph("action", text);
    }
}
