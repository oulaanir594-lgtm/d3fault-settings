package com.just4usmp.settings.model;

import org.bukkit.Material;

import java.util.List;

public record CategoryDefinition(
        String id,
        String name,
        String dialogIcon,
        int guiSlot,
        Material guiMaterial,
        int customModelData,
        String itemModel,
        String description,
        List<String> lore
) {
}
