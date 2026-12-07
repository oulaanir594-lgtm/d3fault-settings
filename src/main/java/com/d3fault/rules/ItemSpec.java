package com.d3fault.rules;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.List;
import java.util.Map;

/**
 * A configurable item definition. In config.yml it can be written either as a plain
 * material name ({@code NETHERITE_SWORD}) or as a section:
 * <pre>
 * material: PAPER
 * custom-model-data: 1001
 * item-model: "myserver:rules/hacks"
 * glow: true
 * </pre>
 */
public record ItemSpec(Material material, Integer customModelData, NamespacedKey itemModel, boolean glow) {

    /** Parses a config value (string, section or map). Invalid or missing materials use the fallback. */
    public static ItemSpec parse(Object raw, Material fallback) {
        Map<?, ?> map = null;
        String materialName = null;

        if (raw instanceof ConfigurationSection section) {
            map = section.getValues(false);
        } else if (raw instanceof Map<?, ?> m) {
            map = m;
        } else if (raw != null) {
            materialName = String.valueOf(raw);
        }

        Integer customModelData = null;
        NamespacedKey itemModel = null;
        boolean glow = false;

        if (map != null) {
            Object mat = map.get("material");
            if (mat != null) {
                materialName = String.valueOf(mat);
            }
            if (map.get("custom-model-data") instanceof Number number) {
                customModelData = number.intValue();
            }
            Object model = map.get("item-model");
            if (model != null) {
                itemModel = NamespacedKey.fromString(String.valueOf(model));
            }
            if (map.get("glow") instanceof Boolean bool) {
                glow = bool;
            }
        }

        Material material = materialName == null ? null : Material.matchMaterial(materialName);
        if (material == null || material.isAir() || !material.isItem()) {
            material = fallback;
        }
        return new ItemSpec(material, customModelData, itemModel, glow);
    }

    /** Builds a fresh ItemStack with all configured custom properties applied. */
    public ItemStack build() {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        if (customModelData != null) {
            CustomModelDataComponent component = meta.getCustomModelDataComponent();
            component.setFloats(List.of(customModelData.floatValue()));
            meta.setCustomModelDataComponent(component);
        }
        if (itemModel != null) {
            meta.setItemModel(itemModel);
        }
        if (glow) {
            meta.setEnchantmentGlintOverride(true);
        }

        item.setItemMeta(meta);
        return item;
    }
}
