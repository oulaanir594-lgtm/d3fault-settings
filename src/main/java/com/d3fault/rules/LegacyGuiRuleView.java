package com.d3fault.rules;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Classic 27-slot chest GUI with a configurable block/item per rule, paginated. */
public final class LegacyGuiRuleView {

    public static final int SIZE = 27;
    public static final int CLOSE_SLOT = 22;
    public static final int PREVIOUS_SLOT = 18;
    public static final int NEXT_SLOT = 26;
    private static final int RULES_PER_PAGE = 7;

    /** Marker holder so the listener can recognise this GUI reliably. */
    public static final class RulesHolder implements InventoryHolder {
        private Inventory inventory;
        private int page;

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
        holder.inventory = Bukkit.createInventory(holder, SIZE, title);

        render(holder);
        player.openInventory(holder.inventory);
    }

    /** Moves the open GUI by the given number of pages (negative = back). */
    public void changePage(RulesHolder holder, int delta) {
        int target = Math.max(0, Math.min(pageCount() - 1, holder.page + delta));
        if (target == holder.page) {
            return;
        }
        holder.page = target;
        render(holder);
    }

    private int pageCount() {
        return Math.max(1, (int) Math.ceil(plugin.getRules().size() / (double) RULES_PER_PAGE));
    }

    private void render(RulesHolder holder) {
        MiniMessage mm = plugin.getMiniMessage();
        Inventory inventory = holder.inventory;
        int pages = pageCount();
        if (holder.page >= pages) {
            holder.page = pages - 1;
        }

        fillBorder(inventory);
        placeRules(inventory, mm, holder.page);

        if (pages > 1) {
            if (holder.page > 0) {
                inventory.setItem(PREVIOUS_SLOT, buildArrow(mm, "legacy-gui.previous-item",
                        "legacy-gui.previous-name", "<white>« Previous page", holder.page + 1, pages));
            }
            if (holder.page < pages - 1) {
                inventory.setItem(NEXT_SLOT, buildArrow(mm, "legacy-gui.next-item",
                        "legacy-gui.next-name", "<white>Next page »", holder.page + 1, pages));
            }
        }

        inventory.setItem(CLOSE_SLOT, buildCloseButton(mm, holder.page + 1, pages));
    }

    private void fillBorder(Inventory inventory) {
        ItemStack primary = buildPane(plugin.itemSpec("legacy-gui.border.primary",
                Material.GRAY_STAINED_GLASS_PANE));
        ItemStack secondary = buildPane(plugin.itemSpec("legacy-gui.border.secondary",
                Material.BLACK_STAINED_GLASS_PANE));

        for (int slot = 0; slot < SIZE; slot++) {
            // Checkerboard of the two border items
            inventory.setItem(slot, (slot % 2 == 0) ? primary.clone() : secondary.clone());
        }
    }

    private ItemStack buildPane(ItemSpec spec) {
        ItemStack item = spec.build();
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC, false));
        meta.setHideTooltip(true);
        item.setItemMeta(meta);
        return item;
    }

    private void placeRules(Inventory inventory, MiniMessage mm, int page) {
        List<D3faultRulesPlugin.Rule> rules = plugin.getRules();
        int from = page * RULES_PER_PAGE;
        int to = Math.min(from + RULES_PER_PAGE, rules.size());
        int count = to - from;
        if (count <= 0) {
            return;
        }

        // Centre the rules within the middle row (slots 9-17, centre = 13)
        int start = 13 - (count - 1) / 2;
        int wrapWidth = Math.max(16, plugin.getConfig().getInt("legacy-gui.wrap-width", 36));
        String loreColor = plugin.getConfig().getString("legacy-gui.description-color", "<gray>");

        for (int i = 0; i < count; i++) {
            D3faultRulesPlugin.Rule rule = rules.get(from + i);

            ItemStack item = rule.guiItem().build();
            ItemMeta meta = item.getItemMeta();

            meta.displayName(mm.deserialize("<" + rule.color() + "><bold>" + (from + i + 1) + ". "
                            + rule.title() + "</bold></" + rule.color() + ">")
                    .decoration(TextDecoration.ITALIC, false));

            List<Component> lore = new ArrayList<>();
            for (String line : wrap(rule.description(), wrapWidth)) {
                lore.add(mm.deserialize(loreColor + line).decoration(TextDecoration.ITALIC, false));
            }
            Component punishment = plugin.punishmentLine(rule);
            if (punishment != null) {
                lore.add(Component.empty());
                lore.add(punishment.decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);

            item.setItemMeta(meta);
            inventory.setItem(start + i, item);
        }
    }

    private ItemStack buildArrow(MiniMessage mm, String itemPath, String namePath, String nameFallback,
                                 int current, int total) {
        ItemStack item = plugin.itemSpec(itemPath, Material.ARROW).build();
        ItemMeta meta = item.getItemMeta();
        meta.displayName(mm.deserialize(plugin.getConfig().getString(namePath, nameFallback))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(pageLore(mm, current, total)));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack buildCloseButton(MiniMessage mm, int current, int total) {
        ItemStack item = plugin.itemSpec("legacy-gui.close-item", Material.BARRIER).build();
        ItemMeta meta = item.getItemMeta();
        meta.displayName(mm.deserialize(plugin.getConfig().getString("legacy-gui.close-name", "<red>Close"))
                .decoration(TextDecoration.ITALIC, false));
        if (total > 1) {
            meta.lore(List.of(pageLore(mm, current, total)));
        }
        item.setItemMeta(meta);
        return item;
    }

    private Component pageLore(MiniMessage mm, int current, int total) {
        return mm.deserialize(
                        plugin.getConfig().getString("legacy-gui.page-lore",
                                "<gray>Page <white><current></white> of <white><total></white>"),
                        Placeholder.unparsed("current", String.valueOf(current)),
                        Placeholder.unparsed("total", String.valueOf(total)))
                .decoration(TextDecoration.ITALIC, false);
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
