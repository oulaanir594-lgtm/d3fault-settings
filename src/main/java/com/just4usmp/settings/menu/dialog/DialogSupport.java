package com.just4usmp.settings.menu.dialog;

import net.kyori.adventure.audience.Audience;

public final class DialogSupport {

    private static final boolean AVAILABLE = detect();

    private DialogSupport() {
    }

    private static boolean detect() {
        try {
            Class<?> dialogLike = Class.forName("io.papermc.paper.dialog.DialogLike");
            Class.forName("io.papermc.paper.dialog.Dialog");
            Class.forName("io.papermc.paper.event.player.PlayerCustomClickEvent");
            Audience.class.getMethod("showDialog", dialogLike);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }
}
