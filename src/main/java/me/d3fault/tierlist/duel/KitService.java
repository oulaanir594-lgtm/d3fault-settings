package me.d3fault.tierlist.duel;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.util.Compat;
import me.d3fault.tierlist.util.Text;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class KitService {
    private final TierPlugin plugin;
    private final Map<String, String> legacy = new HashMap<>();

    KitService(TierPlugin plugin) {
        this.plugin = plugin;
        legacy.put("SHARPNESS", "DAMAGE_ALL");
        legacy.put("PROTECTION", "PROTECTION_ENVIRONMENTAL");
        legacy.put("BLAST_PROTECTION", "PROTECTION_EXPLOSIONS");
        legacy.put("UNBREAKING", "DURABILITY");
        legacy.put("EFFICIENCY", "DIG_SPEED");
    }

    void give(Player player) {
        PlayerInventory inventory = player.getInventory();
        inventory.setHelmet(parse(plugin.getConfig().getString("kit.helmet")));
        inventory.setChestplate(parse(plugin.getConfig().getString("kit.chestplate")));
        inventory.setLeggings(parse(plugin.getConfig().getString("kit.leggings")));
        inventory.setBoots(parse(plugin.getConfig().getString("kit.boots")));
        for (String line : plugin.getConfig().getStringList("kit.items")) {
            ItemStack item = parse(line);
            if (item != null) inventory.addItem(item);
        }
        ItemStack offhand = parse(plugin.getConfig().getString("kit.offhand"));
        if (offhand != null) {
            if (Compat.atLeast(1, 9, 0)) inventory.setItemInOffHand(offhand);
            else inventory.addItem(offhand);
        }
    }

    @SuppressWarnings("deprecation")
    private ItemStack parse(String line) {
        if (line == null) return null;
        String[] parts = line.split(":");
        Material material = Compat.material(parts[0]);
        if (material == null) return null;
        int amount = 1;
        try {
            if (parts.length > 1) amount = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            plugin.getLogger().warning("Bad kit amount: " + line);
        }
        ItemStack item = new ItemStack(material, Math.max(1, amount));
        if (parts.length > 2) {
            for (String entry : parts[2].split(",")) {
                String[] pair = entry.split("=");
                String name = pair[0].trim();
                Enchantment enchantment = Enchantment.getByName(legacy.containsKey(name) ? legacy.get(name) : name);
                if (enchantment == null || pair.length < 2) continue;
                try {
                    item.addUnsafeEnchantment(enchantment, Integer.parseInt(pair[1].trim()));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Bad enchantment in kit: " + line);
                }
            }
        }
        boolean named = parts.length > 3 && customize(item, parts[3], line);
        if (!named) name(item);
        return item;
    }

    /**
     * Optional fourth field: name=...;model=...;lore=line one|line two. The model is CustomModelData, which
     * lets resource packs retexture any item or block (1.14+, ignored on older versions).
     * Returns true when a custom name was set.
     */
    private boolean customize(ItemStack item, String options, String line) {
        String name = null;
        int model = 0;
        List<String> lore = new ArrayList<>();
        for (String option : options.split(";")) {
            int eq = option.indexOf('=');
            if (eq < 0) continue;
            String key = option.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            String value = option.substring(eq + 1).trim();
            if (key.equals("name")) {
                name = Text.color(value);
            } else if (key.equals("model")) {
                try {
                    model = Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Bad model in kit: " + line);
                }
            } else if (key.equals("lore")) {
                for (String part : value.split("\\|")) lore.add(Text.color(part));
            }
        }
        Compat.decorate(item, name, lore, model);
        return name != null;
    }

    /** Custom name on armor, weapons and tools. */
    private void name(ItemStack item) {
        String type = item.getType().name();
        String prefix = plugin.settings().kitName;
        String[] parts = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "SWORD", "PICKAXE"};
        for (String part : parts) {
            if (!prefix.isEmpty() && type.endsWith("_" + part)) {
                org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
                if (meta == null) return;
                meta.setDisplayName(prefix + " \u00a7f" + part.charAt(0) + part.substring(1).toLowerCase(java.util.Locale.ROOT));
                item.setItemMeta(meta);
                return;
            }
        }
    }
}
