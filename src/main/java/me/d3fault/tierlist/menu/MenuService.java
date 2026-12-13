package me.d3fault.tierlist.menu;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.rank.SortType;
import me.d3fault.tierlist.tier.Tier;
import me.d3fault.tierlist.util.Compat;
import me.d3fault.tierlist.util.ExtraStats;
import me.d3fault.tierlist.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Guide, leaderboard, stats and test menus: native dialogs on 1.21.6+, chest GUIs on older versions. */
public final class MenuService implements Listener {
    private static final int PAGE_SIZE = 10;
    private static final int[] ROWS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};
    private static final int BUTTON_WIDTH = 260;

    private final TierPlugin plugin;
    private final Map<UUID, Long> refreshCooldown = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> lastSound = new java.util.concurrent.ConcurrentHashMap<>();
    /** The last chest menu each player opened. InventoryView is avoided: it changed type in 1.21. */
    private final Map<UUID, Inventory> opened = new java.util.concurrent.ConcurrentHashMap<>();

    public MenuService(TierPlugin plugin) { this.plugin = plugin; }

    private boolean dialogs(Player player) {
        // Folia and Canvas cannot run the console dialog command for a player, so chest menus are used.
        return false;
    }

    private String title(String page) { return plugin.settings().name + " §8» " + page; }

    // ---------------------------------------------------------------- sounds

    /** One short sound per menu view, never stacked. kind: click or page. */
    private void sound(Player player, String kind) {
        long now = System.currentTimeMillis();
        Long last = lastSound.get(player.getUniqueId());
        if (last != null && now - last < 200L) return;
        lastSound.put(player.getUniqueId(), now);
        String modern = plugin.getConfig().getString("sounds.menu-" + kind + ".modern");
        String legacy = plugin.getConfig().getString("sounds.menu-" + kind + ".legacy");
        Compat.sound(player, modern, legacy, 0.6f);
    }

    // ---------------------------------------------------------------- guide (/tierlist)

    public void main(Player player) {
        PlayerData data = plugin.data().get(player);
        String tier = plugin.settings().colored(data.tier());
        String queue = "§7In queue: " + plugin.duels().queueSize();
        if (dialogs(player)) {
            List<String> body = new ArrayList<>();
            body.add(itemBody("menu-header", "Your tier: " + tier));
            List<String> buttons = new ArrayList<>();
            buttons.add(smallButton("Guide", "tierlist guide"));
            buttons.add(smallButton("My stats", "tierlist stats"));
            buttons.add(smallButton("Queue", "tiertest"));
            buttons.add(smallButton("Leaderboards", "tierlist leaderboards"));
            buttons.add(smallButton("Coming soon", "tierlist soon"));
            if (show(player, "Tier List", body, buttons, 2)) return;
        }
        MenuHolder holder = new MenuHolder();
        Inventory inventory = create(holder, 27, "Tier List");
        put(holder, 11, icon("menu-guide", "§b✦ Guide", "§7How ranked works"), "tierlist guide");
        put(holder, 12, Compat.head(player.getUniqueId(), player.getName(), "§aMy stats",
                "§7Tier: " + tier), "tierlist stats");
        put(holder, 13, icon("menu-queue", "§c⚔ Queue", queue), "tiertest");
        put(holder, 14, icon("menu-leaderboard", "§6★ Leaderboards", "§7Top players"),
                "tierlist leaderboards");
        put(holder, 15, icon("soon", "§8Coming soon"), "tierlist soon");
        fill(inventory);
        open(player, inventory);
    }

    /** Fills every empty slot with a glass pane. */
    private static void fill(Inventory inventory) {
        ItemStack pane = Compat.pane("BLACK_STAINED_GLASS_PANE", 15);
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) inventory.setItem(i, pane);
        }
    }

    /** page: "" (front), new, basics or high. */
    public void guide(Player player, String page) {
        Settings s = plugin.settings();
        boolean front = !page.equals("new") && !page.equals("basics") && !page.equals("high");
        String heading;
        List<String> text = new ArrayList<>();
        List<String[]> buttons = new ArrayList<>();
        if (front) {
            heading = "How ranked works";
            text.add("§6§lHow ranked works");
            text.add("§fThe main ladder runs from " + s.colored(Tier.LT5) + " §fto " + s.colored(Tier.HT3) + "§f.");
            text.add("§fHigh Tiers (" + s.colored(Tier.LT2) + " §fto " + s.colored(Tier.HT1) + "§f) are the top.");
            buttons.add(entry("new", "§6What's New", "tierlist guide new"));
            buttons.add(entry("basics", "§fRanked Basics", "tierlist guide basics"));
            buttons.add(entry("high", "§6High Tiers", "tierlist guide high"));
            buttons.add(entry("leaderboard", "§eLeaderboard", "tierlist leaderboards"));
            buttons.add(entry("stats", "§fRanked Stats", "tierlist stats"));
        } else if (page.equals("new")) {
            heading = "What's New";
            for (String line : plugin.getConfig().getStringList("guide.whats-new")) text.add(Text.color(line));
        } else if (page.equals("basics")) {
            heading = "Ranked Basics";
            text.add(s.killsMode ? "§fWin tier tests to earn kills. Kills unlock tiers."
                    : "§fBeat an equal or higher tier to move up one tier.");
            for (Tier tier : Tier.values()) {
                if (tier.compareTo(Tier.LT2) < 0) text.add(requirement(s, tier));
            }
            buttons.add(entry("test", "§aTier Test", "tiertest"));
        } else {
            heading = "High Tiers";
            text.add("§fThe four highest ranks on the server.");
            for (Tier tier : Tier.values()) {
                if (tier.compareTo(Tier.LT2) >= 0) text.add(requirement(s, tier));
            }
        }
        if (!front) buttons.add(entry("back", "§7← Back", "tierlist guide"));

        if (dialogs(player)) {
            List<String> body = new ArrayList<>();
            if (front) body.add(itemBody("guide", ""));
            body.add(message(String.join("\n", text)));
            List<String> json = new ArrayList<>();
            for (String[] b : buttons) json.add(button(b[1], b[2]));
            if (show(player, title(heading), body, json)) {
                if (front) sound(player, "click");
                return;
            }
        }
        MenuHolder holder = new MenuHolder();
        Inventory inventory = create(holder, 27, title(front ? "Guide" : heading));
        String name = Text.color("&6&l" + heading);
        List<String> lore = new ArrayList<>(text);
        if (front) lore.remove(0);
        inventory.setItem(4, icon("guide", name, lore.toArray(new String[0])));
        int[] slots = front ? new int[]{11, 12, 13, 14, 15} : new int[]{12, 14};
        if (buttons.size() == 1) slots = new int[]{13};
        for (int i = 0; i < buttons.size(); i++) {
            put(holder, slots[i], icon(buttons.get(i)[0], buttons.get(i)[1]), buttons.get(i)[2]);
        }
        put(holder, 22, icon("close", "§cClose"), "@close");
        open(player, inventory);
        sound(player, "click");
    }

    private static String requirement(Settings s, Tier tier) {
        return s.colored(tier) + " §8- §7" + (s.killsMode ? s.kills(tier) + " kills, " : "")
                + s.points(tier) + " points";
    }

    private static String[] entry(String icon, String label, String command) {
        return new String[]{icon, label, command};
    }

    // ---------------------------------------------------------------- leaderboard

    /** Ten players per page, ranked by tier and progress unless another sort or a tier is given. */
    public void leaderboard(Player player, SortType sort, Tier tier, int page) {
        List<PlayerData> all = entries(sort, tier);
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(1, Math.min(page, pages));
        if (dialogs(player) && leaderboardDialog(player, all, sort, tier, page, pages)) {
            sound(player, "page");
            return;
        }
        MenuHolder holder = new MenuHolder();
        holder.sort = sort;
        holder.tier = tier;
        holder.page = page;
        Inventory inventory = create(holder, 36, title("Top"));
        fill(holder, player);
        open(player, inventory);
        sound(player, "page");
    }

    private List<PlayerData> entries(SortType sort, Tier tier) {
        return tier == null ? plugin.rankings().board(sort) : plugin.rankings().tier(tier);
    }

    private static String key(SortType sort, Tier tier) {
        return tier != null ? tier.name() : sort == SortType.TIER ? "all" : sort.id();
    }

    /** "MT1  76%" for the tier board, otherwise the tier followed by the sorted value. */
    private String score(PlayerData p, SortType sort) {
        Settings s = plugin.settings();
        String tier = s.colored(p.tier());
        if (sort != SortType.TIER) return tier + "  §e" + plugin.rankings().value(p, sort);
        if (!s.killsMode) return tier;
        return tier + "  §e" + (int) Math.floor(plugin.progress().fraction(p) * 100) + "%";
    }

    private static String subtitle(SortType sort, Tier tier) {
        if (tier != null) return "Players in " + tier.name() + ".";
        return sort == SortType.TIER ? "Top players, ranked by tier and progress." : "Top players by " + sort.id() + ".";
    }

    private void fill(MenuHolder holder, Player player) {
        Inventory inventory = holder.getInventory();
        holder.actions.clear();
        inventory.clear();
        List<PlayerData> all = entries(holder.sort, holder.tier);
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        holder.page = Math.max(1, Math.min(holder.page, pages));
        int start = (holder.page - 1) * PAGE_SIZE;
        inventory.setItem(4, icon("leaderboard", plugin.settings().name,
                "§7" + subtitle(holder.sort, holder.tier), "§7Page " + holder.page + " / " + pages));
        for (int i = 0; i < PAGE_SIZE && start + i < all.size(); i++) {
            PlayerData p = all.get(start + i);
            put(holder, ROWS[i], Compat.head(p.id(), p.name(),
                    Text.position(start + i + 1) + " §f" + p.name(), score(p, holder.sort)),
                    "tierlist stats " + p.name());
        }
        if (all.isEmpty()) inventory.setItem(13, Compat.item("BARRIER", plugin.settings().message("top-empty")));
        String base = "tierlist leaderboards " + key(holder.sort, holder.tier) + " ";
        if (holder.page > 1) put(holder, 27, icon("previous", "§a← Previous Page"), base + (holder.page - 1));
        if (holder.page < pages) put(holder, 35, icon("next", "§aNext Page →"), base + (holder.page + 1));
        put(holder, 30, icon("back", "§7← Main menu"), "tierlist menu");
        put(holder, 31, icon("close", "§cClose"), "@close");
        put(holder, 32, Compat.head(player.getUniqueId(), player.getName(), "§aYour position",
                position(player, holder.sort)), "tierlist stats");
    }

    private boolean leaderboardDialog(Player player, List<PlayerData> all, SortType sort, Tier tier,
                                      int page, int pages) {
        int start = (page - 1) * PAGE_SIZE;
        List<String> body = new ArrayList<>();
        body.add(message("§7" + subtitle(sort, tier) + "\n§7Page " + page + " / " + pages
                + (all.isEmpty() ? "\n" + plugin.settings().message("top-empty") : "")));
        boolean heads = Compat.atLeast(1, 21, 9) && plugin.getConfig().getBoolean("menu-heads", true);
        List<String> buttons = new ArrayList<>();
        for (int i = start; i < Math.min(all.size(), start + PAGE_SIZE); i++) {
            PlayerData p = all.get(i);
            String left = Text.position(i + 1) + "  ";
            String right = " §f" + p.name() + "   " + score(p, sort);
            String label = !heads ? Text.json(left + right)
                    : "{\"text\":\"\",\"extra\":[{\"text\":" + Text.json(left) + "},"
                    + "{\"object\":\"player\",\"player\":{\"name\":" + Text.json(p.name()) + "}},"
                    + "{\"text\":" + Text.json(right) + "}]}";
            buttons.add(rawButton(label, "tierlist stats " + p.name()));
        }
        String base = "tierlist leaderboards " + key(sort, tier) + " ";
        if (page > 1) buttons.add(button("← Previous Page", base + (page - 1)));
        if (page < pages) buttons.add(button("Next Page →", base + (page + 1)));
        buttons.add(button("§7← Main menu", "tierlist menu"));
        return show(player, title("Top"), body, buttons);
    }

    private String position(Player player, SortType sort) {
        int rank = plugin.rankings().rank(player.getUniqueId(), sort);
        return "§7Rank: §f" + (rank == 0 ? "-" : "#" + rank);
    }

    /** Refills every open chest leaderboard from the cache. Only players with a menu are visited. */
    public void refreshOpen() {
        if (opened.isEmpty()) return;
        for (java.util.Iterator<Map.Entry<UUID, Inventory>> it = opened.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Inventory> entry = it.next();
            Player player = plugin.getServer().getPlayer(entry.getKey());
            Inventory inventory = entry.getValue();
            if (player == null) {
                it.remove();
                continue;
            }
            UUID id = entry.getKey();
            plugin.sched().entity(player, () -> {
                if (!inventory.getViewers().contains(player)) {
                    opened.remove(id, inventory);
                } else if (inventory.getHolder() instanceof MenuHolder
                        && ((MenuHolder) inventory.getHolder()).sort != null) {
                    fill((MenuHolder) inventory.getHolder(), player);
                }
            });
        }
    }

    private boolean refill(Player player) {
        Inventory top = opened.get(player.getUniqueId());
        if (top == null || !top.getViewers().contains(player)) return false;
        MenuHolder holder = (MenuHolder) top.getHolder();
        if (holder.sort == null) return false;
        fill(holder, player);
        return true;
    }

    /** Rebuilds the boards now and shows the fresh result. Limited to once every 3 seconds per player. */
    public void refresh(Player player) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        refreshCooldown.values().removeIf(time -> now - time > 60000L);
        Long last = refreshCooldown.get(id);
        if (last != null && now - last < 3000L) {
            player.sendMessage(plugin.settings().prefixed("refresh-wait"));
            return;
        }
        refreshCooldown.put(id, now);
        plugin.sched().async(() -> {
            plugin.rankings().rebuildNow();
            plugin.sched().entity(player, () -> {
                if (!player.isOnline()) return;
                if (!refill(player)) leaderboard(player, SortType.TIER, null, 1);
                player.sendMessage(plugin.settings().prefixed("refreshed"));
            });
        });
    }

    // ---------------------------------------------------------------- stats and tier test

    public void stats(Player viewer, PlayerData data) {
        Settings s = plugin.settings();
        Tier next = Tier.after(data.tier());
        // One entry per stat. The dialog puts a blank line between entries, the chest item does not.
        List<String> lines = new ArrayList<>();
        lines.add("\u00a77Tier: " + s.colored(data.tier()));
        String group = ExtraStats.group(data.id());
        if (group != null) lines.add("\u00a77Rank: \u00a7f" + group);
        lines.add("\u00a77Top: \u00a7f" + rankText(data, SortType.TIER));
        Double balance = ExtraStats.balance(data.id());
        if (balance != null) lines.add("\u00a77Money: \u00a7a$ \u00a7f" + ExtraStats.shortMoney(balance));
        lines.add("\u00a77Kills: \u00a7f" + data.kills());
        int deaths = ExtraStats.deaths(data.id());
        lines.add("\u00a77Deaths: \u00a7f" + (deaths < 0 ? "-" : String.valueOf(deaths)));
        lines.add("\u00a77Wins / Losses: \u00a7f" + data.wins() + " / " + data.losses()
                + " \u00a78(\u00a77" + plugin.rankings().value(data, SortType.RATIO) + "\u00a78)");
        lines.add("\u00a77Playtime: \u00a7f" + ExtraStats.duration(ExtraStats.playtimeSeconds(data.id())));
        String bar = null;
        if (next == null) {
            lines.add("\u00a76Highest tier reached");
        } else if (s.killsMode) {
            int goal = s.kills(next);
            lines.add("\u00a77Next tier: " + s.colored(next) + " \u00a78(\u00a7f" + data.kills()
                    + "\u00a77/\u00a7f" + goal + "\u00a78)");
            bar = bar(data.kills(), goal);
        } else {
            lines.add("\u00a77Next tier: " + s.colored(next));
        }

        if (dialogs(viewer)) {
            List<String> body = new ArrayList<>();
            body.add(message("\u00a7f\u00a7l" + data.name() + "\n\n" + String.join("\n\n", lines)
                    + (bar == null ? "" : "\n" + bar)));
            List<String> buttons = new ArrayList<>();
            buttons.add(smallButton("Leaderboard", "tierlist leaderboards"));
            buttons.add(smallButton("Main menu", "tierlist menu"));
            if (show(viewer, title("Stats"), body, buttons, 2)) return;
        }
        if (bar != null) lines.add(bar);
        MenuHolder holder = new MenuHolder();
        Inventory inventory = create(holder, 27, title("Stats"));
        inventory.setItem(13, Compat.head(data.id(), data.name(), "\u00a7f\u00a7l" + data.name(),
                lines.toArray(new String[0])));
        put(holder, 18, icon("back", "\u00a77\u2190 Main menu"), "tierlist menu");
        put(holder, 22, icon("close", "\u00a7cClose"), "@close");
        put(holder, 26, icon("leaderboard", "\u00a7eLeaderboard \u2192"), "tierlist leaderboards");
        open(viewer, inventory);
        sound(viewer, "click");
    }

    private static String bar(int value, int goal) {
        int percent = Math.max(0, Math.min(100, value * 100 / Math.max(1, goal)));
        int filled = percent / 5;
        StringBuilder bar = new StringBuilder("\u00a7a");
        for (int i = 0; i < 20; i++) {
            if (i == filled) bar.append("\u00a78");
            bar.append('|');
        }
        return bar.append(" \u00a7f").append(percent).append('%').toString();
    }

    private String rankText(PlayerData data, SortType sort) {
        int rank = plugin.rankings().rank(data.id(), sort);
        return rank == 0 ? "unranked" : "#" + rank;
    }

    public void test(Player player) {
        String status = "§7In queue: §f" + plugin.duels().queueSize();
        if (dialogs(player)) {
            List<String> body = new ArrayList<>();
            body.add(itemBody("test", status));
            List<String> buttons = new ArrayList<>();
            buttons.add(button("§aJoin queue", "tiertest join"));
            buttons.add(button("§cLeave queue", "tiertest leave"));
            if (show(player, title("Tier Test"), body, buttons)) return;
        }
        MenuHolder holder = new MenuHolder();
        Inventory inventory = create(holder, 27, title("Test"));
        put(holder, 11, icon("join", "§aJoin queue", status), "tiertest join");
        put(holder, 15, icon("leave", "§cLeave queue"), "tiertest leave");
        put(holder, 22, icon("close", "§cClose"), "@close");
        open(player, inventory);
        sound(player, "click");
    }

    // ---------------------------------------------------------------- chest helpers

    /** Chest titles are limited to 32 characters on 1.8, colour codes included. */
    private static Inventory create(MenuHolder holder, int size, String title) {
        if (title.length() > 32) {
            title = title.substring(0, 32);
            if (title.endsWith("§")) title = title.substring(0, 31);
        }
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.bind(inventory);
        return inventory;
    }

    /** Custom menu item from config.yml: menu-items.<key>.item and .model. */
    private ItemStack icon(String key, String name, String... lore) {
        String path = "menu-items." + key + ".";
        return Compat.item(material(path),
                plugin.getConfig().getInt(path + "model"), name, lore);
    }

    private String material(String path) {
        String item = plugin.getConfig().getString(path + "item");
        return item == null ? "PAPER" : item;
    }

    private static void put(MenuHolder holder, int slot, ItemStack item, String command) {
        holder.getInventory().setItem(slot, item);
        holder.actions.put(slot, command);
    }

    private void open(Player player, Inventory inventory) {
        player.openInventory(inventory);
        opened.put(player.getUniqueId(), inventory);
    }

    // ---------------------------------------------------------------- dialog helpers

    private static String message(String text) {
        return "{\"type\":\"minecraft:plain_message\",\"contents\":{\"text\":" + Text.json(text) + "},\"width\":300}";
    }

    private String itemBody(String key, String description) {
        Material type = Compat.material(material("menu-items." + key + "."));
        String id = "minecraft:" + (type == null ? "paper" : type.name().toLowerCase(Locale.ROOT));
        int model = plugin.getConfig().getInt("menu-items." + key + ".model");
        String components = model <= 0 ? ""
                : ",\"components\":{\"minecraft:custom_model_data\":{\"floats\":[" + model + "]}}";
        return itemJson(id, components, description);
    }

    private static String itemJson(String id, String components, String description) {
        return "{\"type\":\"minecraft:item\",\"item\":{\"id\":\"" + id + "\",\"count\":1" + components + "}"
                + (description.isEmpty() ? "" : ",\"description\":{\"contents\":{\"text\":" + Text.json(description) + "}}")
                + ",\"show_tooltip\":false}";
    }

    private static String button(String label, String command) {
        return rawButton(Text.json(label), command);
    }

    private static String smallButton(String label, String command) {
        return rawButton(Text.json(label), command, 150);
    }

    private static String rawButton(String label, String command) {
        return rawButton(label, command, BUTTON_WIDTH);
    }

    private static String rawButton(String label, String command, int width) {
        return "{\"label\":" + label + ",\"width\":" + width
                + ",\"action\":{\"type\":\"minecraft:run_command\",\"command\":" + Text.json("/" + command) + "}}";
    }

    /** Uses the vanilla dialog command, so no 1.21.6 API is needed. Returns false to fall back. */
    private boolean show(Player player, String title, List<String> body, List<String> buttons) {
        return show(player, title, body, buttons, 1);
    }

    private boolean show(Player player, String title, List<String> body, List<String> buttons, int columns) {
        String json = "{\"type\":\"minecraft:multi_action\",\"title\":{\"text\":" + Text.json(title) + "},"
                + "\"body\":[" + String.join(",", body) + "],\"actions\":[" + String.join(",", buttons) + "],"
                + "\"exit_action\":{\"label\":{\"text\":\"§cClose\"},\"width\":" + BUTTON_WIDTH + "},"
                + "\"columns\":" + columns + "}";
        try {
            return Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    "minecraft:dialog show " + player.getName() + " " + json);
        } catch (Exception e) {
            plugin.getLogger().warning("Dialog failed, using chest GUI: " + e.getMessage());
            return false;
        }
    }

    // ---------------------------------------------------------------- events

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuHolder)) return;
        e.setCancelled(true);
        String command = ((MenuHolder) e.getInventory().getHolder()).actions.get(e.getRawSlot());
        if (command == null || !(e.getWhoClicked() instanceof Player)) return;
        Player player = (Player) e.getWhoClicked();
        plugin.sched().entityLater(player, () -> {
            // Menu to menu keeps the window open, so the mouse does not jump to the middle.
            if (command.equals("@close") || command.startsWith("tiertest ")) player.closeInventory();
            if (!command.equals("@close")) player.performCommand(command);
        }, 1L);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastSound.remove(e.getPlayer().getUniqueId());
        opened.remove(e.getPlayer().getUniqueId());
    }

    /** Closes our menus, for reload and shutdown, so no item can be taken from a dead menu. */
    public void closeAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            Inventory menu = opened.remove(player.getUniqueId());
            if (menu != null) {
                plugin.sched().entity(player, () -> {
                    if (menu.getViewers().contains(player)) player.closeInventory();
                });
            }
        }
    }
}
