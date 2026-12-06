package com.d3fault.rules;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Classic 27-slot chest GUI with shulker boxes representing each rule. */
public final class LegacyGuiRuleView {

    public static final int SIZE = 27;
    public static final int CLOSE_SLOT = 22;
    private static final int MAX_RULES = 7;

    /** Marker holder so the listener can recognise this GUI reliably. */
    public static final class RulesHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final D3faultRulesPlugin plugin;

    public LegacyGuiRuleView(D3faultRulesPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        MiniMessage mm = plugin.getMiniMessage();

        RulesHolder holder = new RulesHolder();
        Component title = mm.deserialize(
                plugin.getConfig().getString("legacy-gui.title", "<dark_gray>Server Rules"));
        Inventory inventory = Bukkit.createInventory(holder, SIZE, title);
        holder.setInventory(inventory);

        fillBorder(inventory);
        placeRules(inventory, mm);

        inventory.setItem(CLOSE_SLOT, buildCloseButton(mm));

        player.openInventory(inventory);
    }

    private void fillBorder(Inventory inventory) {
        ItemStack gray = buildPane(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack black = buildPane(Material.BLACK_STAINED_GLASS_PANE);

        for (int slot = 0; slot < SIZE; slot++) {
            // Checkerboard of gray and black panes
            inventory.setItem(slot, (slot % 2 == 0) ? gray.clone() : black.clone());
        }
    }

    private ItemStack buildPane(Material material) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC, false));
        meta.setHideTooltip(true);
        item.setItemMeta(meta);
        return item;
    }

    private void placeRules(Inventory inventory, MiniMessage mm) {
        List<D3faultRulesPlugin.Rule> rules = plugin.getRules();
        int count = Math.min(rules.size(), MAX_RULES);
        if (count == 0) {
            return;
        }

        // Centre the rules within the middle row (slots 9-17, centre = 13)
        int start = 13 - (count - 1) / 2;
        int wrapWidth = Math.max(16, plugin.getConfig().getInt("legacy-gui.wrap-width", 36));
        String loreColor = plugin.getConfig().getString("legacy-gui.description-color", "<gray>");

        for (int i = 0; i < count; i++) {
            D3faultRulesPlugin.Rule rule = rules.get(i);

            ItemStack item = new ItemStack(rule.material());
            ItemMeta meta = item.getItemMeta();

            meta.displayName(mm.deserialize(
                            "<" + rule.color() + "><bold>" + rule.title() + "</bold></" + rule.color() + ">")
                    .decoration(TextDecoration.ITALIC, false));

            List<Component> lore = new ArrayList<>();
            for (String line : wrap(rule.description(), wrapWidth)) {
                lore.add(mm.deserialize(loreColor + line).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);

            item.setItemMeta(meta);
            inventory.setItem(start + i, item);
        }
    }

    private ItemStack buildCloseButton(MiniMessage mm) {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(mm.deserialize(plugin.getConfig().getString("legacy-gui.close-name", "<red>Close"))
                .decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    /** Word-wraps plain text to the given width. */
    private List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String word : text.split("\\s+")) {
            if (word.isEmpty()) {
                continue;
            }
            if (current.length() > 0 && current.length() + 1 + word.length() > width) {
                lines.add(current.toString());
                current.setLength(0);
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(word);
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }
}
