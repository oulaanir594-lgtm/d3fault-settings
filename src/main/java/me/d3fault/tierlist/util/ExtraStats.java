package me.d3fault.tierlist.util;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

/**
 * Money, server rank, deaths and playtime for the stats menu.
 * Money and rank come from Vault through reflection, so Vault stays an optional dependency.
 * Deaths and playtime come from the vanilla statistics.
 */
public final class ExtraStats {
    private ExtraStats() { }

    // ---------------------------------------------------------------- money

    /** Balance from the Vault economy, or null when there is no economy plugin. */
    public static Double balance(UUID id) {
        try {
            Object economy = service("net.milkbowl.vault.economy.Economy");
            if (economy == null) return null;
            Class<?> type = Class.forName("net.milkbowl.vault.economy.Economy");
            Method method = type.getMethod("getBalance", OfflinePlayer.class);
            Object value = method.invoke(economy, Bukkit.getOfflinePlayer(id));
            return value instanceof Number ? ((Number) value).doubleValue() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 950, 12.5K, 1.9M, 3.2B, 4.1T. */
    public static String shortMoney(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount)) return "0";
        String sign = amount < 0 ? "-" : "";
        double abs = Math.abs(amount);
        String[] suffix = {"", "K", "M", "B", "T", "Q"};
        int index = 0;
        while (abs >= 1000 && index < suffix.length - 1) {
            abs /= 1000;
            index++;
        }
        String number = index == 0 ? trim(String.format(Locale.US, "%.2f", abs))
                : trim(String.format(Locale.US, "%.1f", abs));
        return sign + number + suffix[index];
    }

    private static String trim(String number) {
        if (number.indexOf('.') < 0) return number;
        number = number.replaceAll("0+$", "");
        return number.endsWith(".") ? number.substring(0, number.length() - 1) : number;
    }

    // ---------------------------------------------------------------- server rank

    /** Primary permission group from Vault (LuckPerms, PermissionsEx, ...), or null. */
    public static String group(UUID id) {
        try {
            Object permission = service("net.milkbowl.vault.permission.Permission");
            if (permission == null) return null;
            Class<?> type = Class.forName("net.milkbowl.vault.permission.Permission");
            OfflinePlayer player = Bukkit.getOfflinePlayer(id);
            Object value;
            try {
                value = type.getMethod("getPrimaryGroup", String.class, OfflinePlayer.class)
                        .invoke(permission, (String) null, player);
            } catch (NoSuchMethodException e) {
                if (player.getName() == null) return null;
                value = type.getMethod("getPrimaryGroup", String.class, String.class)
                        .invoke(permission, (String) null, player.getName());
            }
            if (!(value instanceof String) || ((String) value).isEmpty()) return null;
            String name = (String) value;
            return Character.toUpperCase(name.charAt(0)) + name.substring(1);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object service(String className) throws Exception {
        Class<?> type = Class.forName(className);
        @SuppressWarnings({"unchecked", "rawtypes"})
        org.bukkit.plugin.RegisteredServiceProvider<?> provider =
                Bukkit.getServicesManager().getRegistration((Class) type);
        return provider == null ? null : provider.getProvider();
    }

    // ---------------------------------------------------------------- statistics

    /** Vanilla death count, or -1 if it cannot be read (offline player on an old server). */
    public static int deaths(UUID id) {
        return statistic(id, "DEATHS");
    }

    /** Playtime in seconds, or -1 if it cannot be read. */
    public static long playtimeSeconds(UUID id) {
        int ticks = statistic(id, "PLAY_ONE_MINUTE");
        if (ticks < 0) ticks = statistic(id, "PLAY_ONE_TICK");
        return ticks < 0 ? -1 : ticks / 20L;
    }

    private static int statistic(UUID id, String name) {
        try {
            Statistic statistic = Statistic.valueOf(name);
            Player online = Bukkit.getPlayer(id);
            if (online != null) return online.getStatistic(statistic);
            OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
            // OfflinePlayer#getStatistic only exists on newer servers, so it is called by reflection.
            Method method = OfflinePlayer.class.getMethod("getStatistic", Statistic.class);
            Object value = method.invoke(offline, statistic);
            return value instanceof Number ? ((Number) value).intValue() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 6d 4h, 4h 12m, 12m. */
    public static String duration(long seconds) {
        if (seconds < 0) return "-";
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }
}
