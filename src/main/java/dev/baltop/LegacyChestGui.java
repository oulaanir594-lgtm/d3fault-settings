package dev.baltop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

import static dev.baltop.BaltopPlugin.ph;

/** 54-slot (6x9) chest renderer: 4 rows x 7 columns = 28 entries per page. */
public final class LegacyChestGui implements GuiRouter.LeaderboardGui {

    public static final int SIZE = 54;
    public static final int SLOT_PREVIOUS = 48;
    public static final int SLOT_RANK = 49;
    public static final int SLOT_NEXT = 50;
    public static final int SLOT_CLOSE = 53;

    private static final int[] ENTRY_SLOTS = buildEntrySlots();

    private static int[] buildEntrySlots() {
        int[] slots = new int[EconomyCacheManager.PAGE_SIZE];
        int i = 0;
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) slots[i++] = row * 9 + col;
        }
        return slots;
    }

    /** Marker holder so the listener can recognise (and fully lock) our inventories. */
    public static final class Holder implements InventoryHolder {
        final int page;
        final int rank;
        Inventory inventory;

        Holder(int page, int rank) {
            this.page = page;
            this.rank = rank;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final BaltopPlugin plugin;
    private final EconomyCacheManager cache;
    private final GuiRouter router;

    public LegacyChestGui(BaltopPlugin plugin, EconomyCacheManager cache, GuiRouter router) {
        this.plugin = plugin;
        this.cache = cache;
        this.router = router;
    }

    @Override
    public void open(Player player, int requestedPage) {
        int pages = cache.totalPages();
        int page = Math.max(1, Math.min(requestedPage, pages));
        EconomyCacheManager.Standing st = cache.standing(player);
        TagResolver viewer = GuiRouter.viewerResolver(plugin, cache, st, page, pages);

        Holder holder = new Holder(page, st.rank());
        Inventory inv = Bukkit.createInventory(holder, SIZE, plugin.text("gui.chest.title", viewer));
        holder.inventory = inv;

        // Border
        ItemStack border = borderItem();
        for (int slot = 0; slot < SIZE; slot++) {
            int row = slot / 9;
            int col = slot % 9;
            if (row == 0 || row == 5 || col == 0 || col == 8) inv.setItem(slot, border);
        }

        // Entries
        List<EconomyCacheManager.Entry> entries = cache.page(page);
        for (int i = 0; i < entries.size() && i < ENTRY_SLOTS.length; i++) {
            EconomyCacheManager.Entry e = entries.get(i);
            int rank = (page - 1) * EconomyCacheManager.PAGE_SIZE + i + 1;
            TagResolver r = GuiRouter.entryResolver(cache, rank, e);
            ItemStack head = cache.head(e.uuid(), e.name());
            decorate(head, "gui.chest.entry.name", "gui.chest.entry.lore", r);
            inv.setItem(ENTRY_SLOTS[i], head);
        }

        // Navigation
        if (page > 1) {
            inv.setItem(SLOT_PREVIOUS, button("gui.chest.buttons.previous", null,
                    ph("target_page", String.valueOf(page - 1))));
        }
        if (page < pages) {
            inv.setItem(SLOT_NEXT, button("gui.chest.buttons.next", null,
                    ph("target_page", String.valueOf(page + 1))));
        }
        inv.setItem(SLOT_RANK, button("gui.chest.buttons.rank",
                cache.head(player.getUniqueId(), player.getName()),
                viewer, GuiRouter.actionResolver(plugin, cache, st, page)));
        inv.setItem(SLOT_CLOSE, button("gui.chest.buttons.close", null));

        player.openInventory(inv);
    }

    /** Called by {@link GuiListener}; the event is already cancelled. */
    public void handleClick(Player player, Holder holder, int slot) {
        switch (slot) {
            case SLOT_PREVIOUS -> {
                if (holder.page > 1) {
                    router.click(player);
                    reopen(player, holder.page - 1);
                }
            }
            case SLOT_NEXT -> {
                if (holder.page < cache.totalPages()) {
                    router.click(player);
                    reopen(player, holder.page + 1);
                }
            }
            case SLOT_RANK -> router.handleRankClick(player, holder.rank, holder.page);
            case SLOT_CLOSE -> {
                router.click(player);
                plugin.sync(player::closeInventory);
            }
            default -> { }
        }
    }

    private void reopen(Player player, int page) {
        // Next tick: never swap inventories from inside the click event.
        plugin.sync(() -> {
            if (player.isOnline()) open(player, page);
        });
    }

    // ------------------------------------------------------------ items

    private ItemStack borderItem() {
        Material mat = Material.matchMaterial(
                plugin.getConfig().getString("gui.chest.border-material", "BLACK_STAINED_GLASS_PANE"));
        ItemStack item = new ItemStack(mat == null ? Material.BLACK_STAINED_GLASS_PANE : mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(" "));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack button(String path, ItemStack base, TagResolver... resolvers) {
        ItemStack item = base;
        if (item == null) {
            Material mat = Material.matchMaterial(plugin.getConfig().getString(path + ".material", "STONE"));
            item = new ItemStack(mat == null ? Material.STONE : mat);
        }
        decorate(item, path + ".name", path + ".lore", resolvers);
        return item;
    }

    private void decorate(ItemStack item, String namePath, String lorePath, TagResolver... resolvers) {
        ItemMeta meta = item.getItemMeta();
        meta.displayName(noItalic(plugin.text(namePath, resolvers)));
        meta.lore(plugin.lines(lorePath, resolvers).stream().map(LegacyChestGui::noItalic).toList());
        item.setItemMeta(meta);
    }

    private static Component noItalic(Component c) {
        return c.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
