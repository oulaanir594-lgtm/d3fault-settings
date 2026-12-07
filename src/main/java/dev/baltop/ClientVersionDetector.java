package dev.baltop;

import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;

import java.util.UUID;

/**
 * Detects whether a viewer can be shown the native Dialog UI.
 * ViaVersion / Floodgate are optional and only touched through isolated holder classes.
 */
public final class ClientVersionDetector {

    /** Protocol number of Minecraft 1.21.6, the first version with dialogs. */
    public static final int PROTOCOL_1_21_6 = 771;

    private final boolean dialogApi;
    private final boolean via;
    private final boolean floodgate;

    public ClientVersionDetector(BaltopPlugin plugin) {
        PluginManager pm = plugin.getServer().getPluginManager();
        this.dialogApi = classExists("io.papermc.paper.dialog.Dialog");
        this.via = pm.isPluginEnabled("ViaVersion");
        this.floodgate = pm.isPluginEnabled("floodgate");
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, ClientVersionDetector.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when the running server has the Dialog API (Paper 1.21.6+). */
    public boolean isDialogApiAvailable() {
        return dialogApi;
    }

    public boolean hasVia() {
        return via;
    }

    public boolean hasFloodgate() {
        return floodgate;
    }

    public boolean isBedrock(Player player) {
        UUID id = player.getUniqueId();
        if (floodgate) {
            try {
                if (FloodgateHook.isBedrock(id)) return true;
            } catch (Throwable ignored) {
                // Floodgate API not usable, fall through
            }
        }
        // Floodgate/Geyser-style UUIDs start with 00000000-0000-0000
        return id.getMostSignificantBits() == 0L;
    }

    /** Client protocol version, or -1 when it cannot be determined (no ViaVersion). */
    public int clientProtocol(Player player) {
        if (!via) return -1;
        try {
            return ViaHook.protocol(player.getUniqueId());
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Whether this specific client can render the native Dialog UI. */
    public boolean clientSupportsDialogs(Player player) {
        if (!dialogApi) return false;
        if (isBedrock(player)) return false;
        int protocol = clientProtocol(player);
        // Without ViaVersion the client must match the server, which already has dialogs.
        return protocol == -1 || protocol >= PROTOCOL_1_21_6;
    }

    private static final class ViaHook {
        static int protocol(UUID id) {
            return com.viaversion.viaversion.api.Via.getAPI().getPlayerVersion(id);
        }
    }

    private static final class FloodgateHook {
        static boolean isBedrock(UUID id) {
            return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(id);
        }
    }
}
