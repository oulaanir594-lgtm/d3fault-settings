package com.just4usmp.settings.model;

import org.bukkit.Material;

import java.util.List;

public record ToggleDefinition(
        String id,
        String categoryId,
        String name,
        String dialogIcon,
        Material guiMaterial,
        int customModelData,
        String itemModel,
        ToggleType type,
        String permission,
        boolean inverted,
        String command,
        boolean console,
        String statePlaceholder,
        List<String> lore
) {
    public enum ToggleType {
        PERMISSION,
        COMMAND,
        INTERNAL;

        public static ToggleType parse(String raw) {
            if (raw == null) return INTERNAL;
            return switch (raw.trim().toLowerCase()) {
                case "permission", "perm" -> PERMISSION;
                case "command", "cmd" -> COMMAND;
                default -> INTERNAL;
            };
        }
    }
}
