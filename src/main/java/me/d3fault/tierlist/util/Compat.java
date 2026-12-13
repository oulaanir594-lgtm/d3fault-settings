package me.d3fault.tierlist.util;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everything that differs between server versions. */
public final class Compat {
    private static final int[] VERSION = parse();

    private Compat() { }

    private static int[] parse() {
        Matcher m = Pattern.compile("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matcher(Bukkit.getBukkitVersion());
        if (!m.find()) return new int[]{1, 8, 0};
        return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                m.group(3) == null ? 0 : Integer.parseInt(m.group(3))};
    }

    public static boolean atLeast(int major, int minor, int patch) {
        if (VERSION[0] != major) return VERSION[0] > major;
        if (VERSION[1] != minor) return VERSION[1] > minor;
        return VERSION[2] >= patch;
    }

    /** First material that exists, or null. Accepts "NEW|OLD". */
    public static Material material(String names) {
        for (String name : names.split("\\|")) {
            Material material = Material.getMaterial(name.trim());
            if (material != null) return material;
        }
        return null;
    }

    public static ItemStack item(String material, String name, String... lore) {
        Material type = material(material);
        ItemStack item = new ItemStack(type == null ? Material.STONE : type);
        return describe(item, name, lore);
    }

    /** Item with optional CustomModelData (1.14+; ignored on older versions) for resource pack items and blocks. */
    public static ItemStack item(String material, int model, String name, String... lore) {
        ItemStack item = item(material, name, lore);
        if (model > 0 && atLeast(1, 14, 0)) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setCustomModelData(model);
                item.setItemMeta(meta);
            }
        }
        return item;
    }

    /** Glass pane used as menu background. legacyData is the old color id (15 black, 7 gray, 9 cyan). */
    @SuppressWarnings("deprecation")
    public static ItemStack pane(String modern, int legacyData) {
        Material type = Material.getMaterial(modern);
        ItemStack item = type != null ? new ItemStack(type)
                : new ItemStack(Material.getMaterial("STAINED_GLASS_PANE"), 1, (short) legacyData);
        return describe(item, " ");
    }

    /** Applies name, lore and CustomModelData to an existing stack. Null values are skipped. */
    public static void decorate(ItemStack item, String name, java.util.List<String> lore, int model) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        if (name != null) meta.setDisplayName(name);
        if (lore != null && !lore.isEmpty()) meta.setLore(lore);
        if (model > 0 && atLeast(1, 14, 0)) meta.setCustomModelData(model);
        item.setItemMeta(meta);
    }

    /** Action bar on 1.9+; returns false on older versions so the caller can use another channel. */
    public static boolean actionBar(Player player, String text) {
        if (!atLeast(1, 9, 0)) return false;
        try {
            player.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
                    net.md_5.bungee.api.chat.TextComponent.fromLegacyText(text));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static ItemStack describe(ItemStack item, String name, String... lore) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(Arrays.asList(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    @SuppressWarnings("deprecation")
    public static ItemStack head(UUID id, String owner, String name, String... lore) {
        Material modern = Material.getMaterial("PLAYER_HEAD");
        ItemStack item = modern != null ? new ItemStack(modern)
                : new ItemStack(Material.getMaterial("SKULL_ITEM"), 1, (short) 3);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof SkullMeta) {
            SkullMeta skull = (SkullMeta) meta;
            if (atLeast(1, 12, 0)) {
                OfflinePlayer player = Bukkit.getOfflinePlayer(id);
                skull.setOwningPlayer(player);
            } else {
                skull.setOwner(owner);
            }
            item.setItemMeta(skull);
        }
        return describe(item, name, lore);
    }

    @SuppressWarnings("deprecation")
    public static void title(Player player, String title, String subtitle) {
        try {
            player.sendTitle(title, subtitle, 5, 30, 10);
        } catch (NoSuchMethodError legacy) {
            player.sendTitle(title, subtitle);
        }
    }

    public static void sound(Player player, String modern, String legacy) {
        sound(player, modern, legacy, 1f);
    }

    public static void sound(Player player, String modern, String legacy, float volume) {
        sound(player, modern, legacy, volume, 1f);
    }

    public static void sound(Player player, String modern, String legacy, float volume, float pitch) {
        String name = atLeast(1, 9, 0) ? modern : legacy;
        if (name != null && atLeast(1, 9, 0) && !atLeast(1, 13, 0)) {
            name = name.replace("note_block", "note").replace("item.book.page_turn", "ui.button.click");
        }
        if (name != null && !atLeast(1, 12, 0) && name.startsWith("ui.toast")) name = "entity.player.levelup";
        if (name != null && !name.isEmpty()) player.playSound(player.getLocation(), name, volume, pitch);
    }
}
