package com.just4usmp.settings.model;

public enum MenuMode {
    AUTO,
    DIALOG,
    GUI;

    public static MenuMode parse(String raw, MenuMode fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return MenuMode.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
