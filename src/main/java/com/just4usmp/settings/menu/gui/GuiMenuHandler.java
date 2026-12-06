package com.just4usmp.settings.menu.gui;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.config.SettingsConfig;
import com.just4usmp.settings.menu.dialog.DialogSupport;
import com.just4usmp.settings.model.CategoryDefinition;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.model.ToggleState;
import com.just4usmp.settings.util.SoundUtil;
import com.just4usmp.settings.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public final class GuiMenuHandler {

    public static final NamespacedKey ACTION_KEY = new NamespacedKey("just4usettings", "gui_action");
    public static final NamespacedKey VALUE_KEY = new NamespacedKey("just4usettings", "gui_value");

    private final Just4USettingsPlugin plugin;

    public GuiMenuHandler(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    public void openMain(Player player) {
        SettingsConfig cfg = plugin.settings();
        int size = cfg.guiMainRows() * 9;
        SettingsMenuHolder holder = new SettingsMenuHolder(SettingsMenuHolder.PageType.MAIN, null);
        Inventory inv = Bukkit.createInventory(holder, size, TextUtil.component(cfg.guiMainTitle()));
        holder.setInventory(inv);

        fillBorder(inv, cfg);

        for (CategoryDefinition cat : cfg.categories().values()) {
            int slot = cat.guiSlot();
            if (slot < 0 || slot >= size) continue;
            int count = cfg.togglesForCategory(cat.id()).size();
            List<String> lore = new ArrayList<>();
            if (cat.lore().isEmpty()) {
                lore.add("&7" + cat.description());
                lore.add("");
                lore.add("&fSettings: &e" + count);
                lore.add("&eClick to open!");
            } else {
                for (String line : cat.lore()) {
                    lore.add(line.replace("%count%", String.valueOf(count)));
                }
            }
            ItemStack item = buildItem(
                    cat.guiMaterial(),
                    cat.customModelData(),
                    cat.itemModel(),
                    "&f&l" + cat.name(),
                    lore,
                    "open_category",
                    cat.id()
            );
            inv.setItem(slot, item);
        }

        int bottomStart = size - 9;
        if (DialogSupport.isAvailable()) {
            inv.setItem(bottomStart + 3, buildItem(
                    cfg.guiModeSwitchMaterial(),
                    0,
                    "",
                    "&b&lSwitch to Dialog Menu",
                    List.of("&7Open the modern 1.21.7+ Dialog", "&7settings menu instead.", "", "&eClick to switch!"),
                    "switch_dialog",
                    ""
            ));
        }

        inv.setItem(bottomStart + 4, buildItem(
                cfg.guiCloseMaterial(),
                0,
                "",
                "&c&lClose",
                List.of("&7Click to close settings."),
                "close",
                ""
        ));

        SoundUtil.play(player, cfg.menuOpenSound());
        player.openInventory(inv);
    }

    public void openCategory(Player player, String categoryId) {
        SettingsConfig cfg = plugin.settings();
        CategoryDefinition cat = cfg.categories().get(categoryId);
        if (cat == null) {
            openMain(player);
            return;
        }

        List<ToggleDefinition> toggles = cfg.togglesForCategory(categoryId);
        int contentRows = Math.max(1, (int) Math.ceil(toggles.size() / 7.0));
        int rows = Math.min(6, contentRows + 2);
        int size = rows * 9;

        SettingsMenuHolder holder = new SettingsMenuHolder(SettingsMenuHolder.PageType.CATEGORY, categoryId);
        String title = cfg.guiCategoryTitle().replace("%category%", cat.name());
        Inventory inv = Bukkit.createInventory(holder, size, TextUtil.component(title));
        holder.setInventory(inv);

        fillBorder(inv, cfg);

        int[] innerSlots = innerSlotsForRows(rows);
        for (int i = 0; i < toggles.size() && i < innerSlots.length; i++) {
            ToggleDefinition toggle = toggles.get(i);
            ToggleState state = plugin.toggleService().getState(player, toggle);
            inv.setItem(innerSlots[i], buildToggleItem(toggle, state, cfg));
        }

        int bottomStart = size - 9;
        inv.setItem(bottomStart, buildItem(
                cfg.guiBackMaterial(),
                0,
                "",
                "&e&l« Back",
                List.of("&7Return to categories."),
                "back",
                ""
        ));
        inv.setItem(bottomStart + 4, buildItem(
                cfg.guiCloseMaterial(),
                0,
                "",
                "&c&lClose",
                List.of("&7Click to close settings."),
                "close",
                ""
        ));

        player.openInventory(inv);
    }

    private ItemStack buildToggleItem(ToggleDefinition toggle, ToggleState state, SettingsConfig cfg) {
        String status = cfg.statusLabel(state);
        String statusColor = cfg.statusColor(state);
        String action = cfg.actionLabel(state);

        List<String> lore = new ArrayList<>();
        boolean hasStatusPlaceholder = false;
        for (String line : toggle.lore()) {
            if (line.contains("%status%")) {
                hasStatusPlaceholder = true;
            }
            lore.add(line
                    .replace("%status%", status)
                    .replace("%status_color%", statusColor)
                    .replace("%action%", action));
        }
        if (!hasStatusPlaceholder) {
            lore.addAll(cfg.stateLore(state));
        }

        String displayName = statusColor + "&l" + toggle.name();
        return buildItem(
                toggle.guiMaterial(),
                toggle.customModelData(),
                toggle.itemModel(),
                displayName,
                lore,
                "toggle",
                toggle.id()
        );
    }

    private void fillBorder(Inventory inv, SettingsConfig cfg) {
        ItemStack filler = new ItemStack(cfg.guiFillerMaterial());
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            filler.setItemMeta(meta);
        }
        int size = inv.getSize();
        int rows = size / 9;
        for (int i = 0; i < size; i++) {
            int row = i / 9;
            int col = i % 9;
            if (row == 0 || row == rows - 1 || col == 0 || col == 8) {
                inv.setItem(i, filler);
            }
        }
    }

    private static int[] innerSlotsForRows(int rows) {
        int innerRows = Math.max(1, rows - 2);
        int[] slots = new int[innerRows * 7];
        int idx = 0;
        for (int r = 1; r <= innerRows; r++) {
            for (int c = 1; c <= 7; c++) {
                slots[idx++] = r * 9 + c;
            }
        }
        return slots;
    }

    private ItemStack buildItem(
            org.bukkit.Material material,
            int customModelData,
            String itemModel,
            String name,
            List<String> lore,
            String action,
            String value
    ) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.component(name));
            if (lore != null && !lore.isEmpty()) {
                meta.lore(TextUtil.components(lore));
            }
            if (customModelData > 0) {
                meta.setCustomModelData(customModelData);
            }
            if (itemModel != null && !itemModel.isBlank()) {
                try {
                    NamespacedKey modelKey = NamespacedKey.fromString(itemModel.trim());
                    if (modelKey != null) {
                        meta.setItemModel(modelKey);
                    }
                } catch (Throwable ignored) {
                }
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            meta.getPersistentDataContainer().set(ACTION_KEY, PersistentDataType.STRING, action);
            meta.getPersistentDataContainer().set(VALUE_KEY, PersistentDataType.STRING, value);
            item.setItemMeta(meta);
        }
        return item;
    }
}
