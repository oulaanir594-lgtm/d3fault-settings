package me.d3fault.settings;

import org.bukkit.Bukkit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Server version, read once from Bukkit.getBukkitVersion() such as 1.21.10-R0.1-SNAPSHOT. */
final class Version {
    private static final int MINOR, PATCH;

    static {
        int minor = 8, patch = 0;
        Matcher m = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matcher(Bukkit.getBukkitVersion());
        if (m.find()) {
            minor = Integer.parseInt(m.group(2));
            patch = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        }
        MINOR = minor;
        PATCH = patch;
    }

    private Version() { }

    /** True when the server is at least 1.minor.patch. */
    static boolean atLeast(int minor, int patch) {
        return MINOR > minor || (MINOR == minor && PATCH >= patch);
    }
}
