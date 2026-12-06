package me.d3fault.settings;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.List;

/** An icon from menu-settings.yml: how it looks in the chest GUI and in the dialog. */
final class ItemDef {
    final String material;
    final String name;
    final List<String> lore;
    final String sprite;
    /** Command run (as the player) when clicked, or empty for none. */
    final String command;

    ItemDef(String material, String name, List<String> lore, String sprite, String command) {
        this.material = material == null ? "PAPER" : material;
        this.name = name == null ? "" : name;
        this.lore = lore == null ? Collections.<String>emptyList() : lore;
        this.sprite = sprite == null ? "" : sprite;
        this.command = command == null ? "" : command;
    }

    /** First candidate of "A|B:data" that this server knows. */
    @SuppressWarnings("deprecation")
    ItemStack stack() {
        for (String candidate : material.split("\\|")) {
            String name = candidate.trim();
            short data = 0;
            int colon = name.indexOf(':');
            if (colon > 0) {
                try {
                    data = Short.parseShort(name.substring(colon + 1).trim());
                } catch (NumberFormatException ignored) {
                    // keep 0
                }
                name = name.substring(0, colon);
            }
            Material found = Material.matchMaterial(name.trim());
            if (found != null && found != Material.AIR) {
                return data == 0 ? new ItemStack(found) : new ItemStack(found, 1, data);
            }
        }
        Material fallback = Material.matchMaterial("PAPER");
        return new ItemStack(fallback == null ? Material.STONE : fallback);
    }
}
