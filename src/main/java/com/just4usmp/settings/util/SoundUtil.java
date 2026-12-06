package com.just4usmp.settings.util;

import com.just4usmp.settings.config.SettingsConfig;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.entity.Player;

public final class SoundUtil {

    private SoundUtil() {
    }

    public static void play(Player player, SettingsConfig.SoundSpec spec) {
        if (player == null || spec == null || spec.volume() <= 0.0f || spec.sound() == null || spec.sound().isBlank()) {
            return;
        }
        try {
            String keyStr = spec.sound().trim().toLowerCase();
            if (!keyStr.contains(":")) {
                keyStr = "minecraft:" + keyStr;
            }
            Sound sound = Sound.sound(Key.key(keyStr), Sound.Source.MASTER, spec.volume(), spec.pitch());
            player.playSound(sound);
        } catch (Throwable ignored) {
            // Ignore malformed sound keys gracefully
        }
    }
}
