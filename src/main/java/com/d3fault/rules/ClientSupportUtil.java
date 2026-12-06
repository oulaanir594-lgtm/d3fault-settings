package com.d3fault.rules;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Soft-dependency helpers. Everything here uses reflection so the plugin
 * has no compile-time or runtime dependency on Floodgate or ViaVersion.
 */
public final class ClientSupportUtil {

    /** Protocol version of Minecraft Java 1.21.6, the first version with the Dialog UI. */
    public static final int MIN_DIALOG_PROTOCOL = 771;

    private static Boolean dialogApiAvailable;

    private ClientSupportUtil() {
    }

    /** Whether this server exposes Paper's Dialog API (Paper 1.21.7+). */
    public static synchronized boolean isDialogApiAvailable() {
        if (dialogApiAvailable == null) {
            boolean available;
            try {
                Class.forName("io.papermc.paper.dialog.Dialog");
                Class<?> dialogLike = Class.forName("net.kyori.adventure.dialog.DialogLike");
                Player.class.getMethod("showDialog", dialogLike);
                available = true;
            } catch (ReflectiveOperationException | LinkageError ex) {
                available = false;
            }
            dialogApiAvailable = available;
        }
        return dialogApiAvailable;
    }

    public static boolean isFloodgateAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("floodgate");
    }

    public static boolean isViaVersionAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("ViaVersion");
    }

    /** Whether the player joined through Geyser/Floodgate (Bedrock Edition). */
    public static boolean isBedrockPlayer(Player player) {
        if (!isFloodgateAvailable()) {
            return false;
        }
        try {
            Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            Object result = apiClass.getMethod("isFloodgatePlayer", UUID.class)
                    .invoke(api, player.getUniqueId());
            return result instanceof Boolean b && b;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            return false;
        }
    }

    /**
     * Resolves the player's client protocol version.
     * Order: ViaVersion (reflection) -> Player#getProtocolVersion (reflection) -> -1 (unknown).
     */
    public static int getProtocolVersion(Player player) {
        if (isViaVersionAvailable()) {
            try {
                Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
                Class<?> viaApi = Class.forName("com.viaversion.viaversion.api.ViaAPI");
                Object api = via.getMethod("getAPI").invoke(null);
                Object version = viaApi.getMethod("getPlayerVersion", UUID.class)
                        .invoke(api, player.getUniqueId());
                if (version instanceof Integer i && i > 0) {
                    return i;
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                // fall through to the next strategy
            }
        }

        try {
            Method method = Player.class.getMethod("getProtocolVersion");
            Object version = method.invoke(player);
            if (version instanceof Integer i && i > 0) {
                return i;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // method not present on this server
        }

        return -1;
    }

    /**
     * Whether the player can be shown the native Dialog UI:
     * the server supports it, the player is not on Bedrock, and the client is 1.21.6+.
     * If the protocol cannot be determined, the player is assumed to match the server version,
     * which is safe because the server itself already supports the Dialog API.
     */
    public static boolean canUseNativeDialog(Player player) {
        if (!isDialogApiAvailable()) {
            return false;
        }
        if (isBedrockPlayer(player)) {
            return false;
        }
        int protocol = getProtocolVersion(player);
        return protocol == -1 || protocol >= MIN_DIALOG_PROTOCOL;
    }
}
