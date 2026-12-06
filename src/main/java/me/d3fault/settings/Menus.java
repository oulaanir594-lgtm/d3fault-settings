package me.d3fault.settings;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.ItemFlag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** The main menu and the category pages: a native dialog on 1.21.6+, a chest GUI everywhere else. */
final class Menus implements Listener {
    private static final Pattern UNRESOLVED = Pattern.compile("%[a-z]+_[a-z_]+%");
    private static final Pattern JAVA_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    /** Chest GUI state. category is null for the main menu. */
    private static final class Holder implements InventoryHolder {
        final Category category;
        final Map<Integer, String> actions = new HashMap<>();
        Inventory inventory;

        Holder(Category category) { this.category = category; }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    /** One thing a layout puts on a page. */
    private static final class Entry {
        final Toggle toggle;
        final Category category;
        final ItemDef button;
        final char symbol;

        Entry(Toggle toggle, Category category, ItemDef button, char symbol) {
            this.toggle = toggle;
            this.category = category;
            this.button = button;
            this.symbol = symbol;
        }
    }

    private final SettingsPlugin plugin;
    private final Map<UUID, Holder> opened = new HashMap<>();

    Menus(SettingsPlugin plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------------ opening

    /** Opens the main menu (category null) or a category page. */
    void open(Player player, Category category) {
        Cfg cfg = plugin.cfg();
        if (dialogs(player) && dialog(player, category)) {
            play(player, cfg.soundOpen);
            return;
        }
        gui(player, category);
        play(player, cfg.soundOpen);
    }

    private boolean dialogs(Player player) {
        // The dialog command needs a plain Java name; Bedrock names such as ".Steve" get the chest menu.
        return !plugin.cfg().guiOnly && Version.atLeast(21, 6) && JAVA_NAME.matcher(player.getName()).matches();
    }

    private boolean icons() {
        return !plugin.cfg().iconsOff && Version.atLeast(21, 9);
    }

    void closeAll() {
        for (UUID id : new ArrayList<>(opened.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) player.closeInventory();
        }
        opened.clear();
    }

    // ------------------------------------------------------------------ layout

    private List<Entry> entries(Category category) {
        Cfg cfg = plugin.cfg();
        List<String> layout = category == null ? cfg.mainLayout : category.layout;
        List<Entry> out = new ArrayList<>();
        Set<Character> seen = new LinkedHashSet<>();
        for (String row : layout) {
            for (char c : row.toCharArray()) {
                if (c == '#' || c == '.' || !seen.add(c)) continue;
                if (category == null) {
                    Category target = cfg.categoryBySymbol(c);
                    if (target != null) {
                        out.add(new Entry(null, target, null, c));
                        continue;
                    }
                } else {
                    Toggle toggle = cfg.bySymbol(c);
                    if (toggle != null) {
                        out.add(new Entry(toggle, null, null, c));
                        continue;
                    }
                }
                ItemDef button = cfg.buttons.get(c);
                if (button != null) out.add(new Entry(null, null, button, c));
            }
        }
        if (category == null && countCategories(out) == 0) {
            // No usable main layout: list every category.
            out.clear();
            for (Category c : cfg.categories.values()) out.add(new Entry(null, c, null, c.symbol));
        }
        return out;
    }

    private static int countCategories(List<Entry> list) {
        int n = 0;
        for (Entry e : list) if (e.category != null) n++;
        return n;
    }

    private boolean isBack(Entry e) { return e.button != null && e.button == plugin.cfg().back; }

    private boolean isClose(Entry e) { return e.button != null && e.button == plugin.cfg().close; }

    // ------------------------------------------------------------------ text

    private String status(Toggles.State state) {
        Cfg cfg = plugin.cfg();
        return state == Toggles.State.ON ? cfg.statusOn : state == Toggles.State.OFF ? cfg.statusOff
                : cfg.statusUnknown;
    }

    private String fill(Player player, String text, Toggle toggle) {
        Cfg cfg = plugin.cfg();
        String s = text == null ? "" : text;
        if (toggle != null) {
            Toggles.State state = plugin.toggles().state(player, toggle);
            String action = state == Toggles.State.ON ? cfg.actionOn : state == Toggles.State.OFF
                    ? cfg.actionOff : "Toggle";
            String color = state == Toggles.State.ON ? cfg.colorOn : state == Toggles.State.OFF ? cfg.colorOff : "";
            s = s.replace("%status%", status(state)).replace("%action%", action).replace("%statuscolor%", color);
        }
        s = s.replace("%player%", player.getName());
        if (plugin.papi()) {
            try {
                s = Papi.apply(player, s);
            } catch (Throwable ignored) {
                // PlaceholderAPI could not parse this line; show it as it is.
            }
        }
        s = UNRESOLVED.matcher(s).replaceAll("-");
        return Text.color(s);
    }

    private List<String> lore(Player player, Toggle toggle, ItemDef def) {
        Cfg cfg = plugin.cfg();
        List<String> out = new ArrayList<>();
        boolean showsStatus = false;
        for (String line : def.lore) {
            if (line.contains("%status%")) showsStatus = true;
            out.add(fill(player, line, toggle));
        }
        if (toggle != null && !showsStatus) {
            Toggles.State state = plugin.toggles().state(player, toggle);
            if (state == Toggles.State.ON) out.addAll(cfg.loreOn);
            else if (state == Toggles.State.OFF) out.addAll(cfg.loreOff);
            else out.add(fill(player, "&fStatus: %status%", toggle));
        }
        return out;
    }

    private ItemStack icon(Player player, ItemDef def, Toggle toggle, List<String> lore) {
        ItemStack item = def.stack();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String shown = fill(player, def.name, toggle);
            meta.setDisplayName(shown.isEmpty() ? " " : shown);
            meta.setLore(lore);
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
        }
        return item;
    }

    // ------------------------------------------------------------------ chest GUI

    private void gui(Player player, Category category) {
        Cfg cfg = plugin.cfg();
        List<String> layout = category == null ? cfg.mainLayout : category.layout;
        int rows = Math.max(1, Math.min(6, layout.size()));
        Holder holder = new Holder(category);
        String title = category == null ? cfg.mainTitle : category.title;
        if (!Version.atLeast(14, 0) && title.length() > 32) {
            title = title.substring(0, 32);
            if (title.endsWith("§")) title = title.substring(0, 31);
        }
        holder.inventory = Bukkit.createInventory(holder, rows * 9, title);
        render(player, holder);
        player.openInventory(holder.inventory);
        opened.put(player.getUniqueId(), holder);
    }

    /** Fills (or refreshes) every slot from the layout. Safe to call while the menu is open. */
    private void render(Player player, Holder holder) {
        Cfg cfg = plugin.cfg();
        List<String> layout = holder.category == null ? cfg.mainLayout : holder.category.layout;
        Inventory inv = holder.inventory;
        holder.actions.clear();
        ItemStack filler = null;
        for (int row = 0; row < inv.getSize() / 9; row++) {
            String line = row < layout.size() ? layout.get(row) : "";
            for (int col = 0; col < 9; col++) {
                char c = col < line.length() ? line.charAt(col) : '#';
                int slot = row * 9 + col;
                ItemStack item = null;
                if (c == '.') {
                    item = null;
                } else if (holder.category == null && cfg.categoryBySymbol(c) != null) {
                    Category target = cfg.categoryBySymbol(c);
                    List<String> lore = new ArrayList<>();
                    for (String d : target.description) lore.add(fill(player, d, null));
                    item = icon(player, target.item, null, lore);
                    holder.actions.put(slot, "c:" + target.key);
                } else if (holder.category != null && cfg.bySymbol(c) != null) {
                    Toggle toggle = cfg.bySymbol(c);
                    ItemDef def = cfg.itemFor(toggle);
                    item = icon(player, def, toggle, lore(player, toggle, def));
                    holder.actions.put(slot, "t:" + toggle.id);
                } else if (c != '#' && cfg.buttons.containsKey(c)) {
                    ItemDef def = cfg.buttons.get(c);
                    item = icon(player, def, null, lore(player, null, def));
                    if (def == cfg.back) holder.actions.put(slot, "back");
                    else if (def == cfg.close) holder.actions.put(slot, "close");
                    else if (!def.command.isEmpty()) holder.actions.put(slot, "cmd:" + def.command);
                } else {
                    if (filler == null) filler = icon(player, cfg.filler, null, Collections.<String>emptyList());
                    item = filler.clone();
                }
                inv.setItem(slot, item);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getInventory();
        if (!(top.getHolder() instanceof Holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= top.getSize()) return;
        Holder holder = (Holder) top.getHolder();
        String action = holder.actions.get(slot);
        if (action == null) return;
        Player player = (Player) e.getWhoClicked();
        if (action.startsWith("t:")) {
            Toggle toggle = plugin.cfg().toggles.get(action.substring(2));
            if (toggle == null || !player.hasPermission("d3faultsettings.use")) return;
            toggle(player, toggle);
            render(player, holder);
            // A permission plugin can take a moment or refuse; show what is really set afterwards.
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (opened.get(player.getUniqueId()) == holder) render(player, holder);
            }, 70L);
        } else if (action.startsWith("c:")) {
            Category target = plugin.cfg().categories.get(action.substring(2));
            if (target != null) plugin.getServer().getScheduler().runTask(plugin, () -> open(player, target));
        } else if (action.equals("back")) {
            plugin.getServer().getScheduler().runTask(plugin, () -> open(player, null));
        } else if (action.equals("close")) {
            plugin.getServer().getScheduler().runTask(plugin, player::closeInventory);
        } else if (action.startsWith("cmd:")) {
            String command = action.substring(4);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                player.closeInventory();
                player.performCommand(command);
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) return;
        UUID id = e.getPlayer().getUniqueId();
        Holder current = opened.get(id);
        if (current != null && current.inventory == e.getInventory()) opened.remove(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        opened.remove(e.getPlayer().getUniqueId());
        plugin.toggles().forget(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ flipping

    /** Flips a switch and tells the player. Used by both the chest GUI and /settings toggle. */
    void toggle(Player player, Toggle toggle) {
        Cfg cfg = plugin.cfg();
        Toggles.Result result = plugin.toggles().flip(player, toggle);
        if (result == Toggles.Result.COOLDOWN) {
            say(player, cfg.message("cooldown").replace("%time%", String.valueOf(plugin.toggles().waitSeconds())),
                    toggle);
            play(player, cfg.soundDeny);
            return;
        }
        if (result == Toggles.Result.FAILED) {
            say(player, cfg.message("toggle-failed"), toggle);
            play(player, cfg.soundDeny);
            return;
        }
        play(player, cfg.soundClick);
        Toggles.State state = plugin.toggles().state(player, toggle);
        boolean permission = toggle.type == Toggle.Type.PERMISSION;
        if (state == Toggles.State.ON) {
            say(player, cfg.message(permission ? "enabled" : "command-enabled"), toggle);
            bar(player, cfg.message("actionbar-enabled"), toggle);
        } else if (state == Toggles.State.OFF) {
            say(player, cfg.message(permission ? "disabled" : "command-disabled"), toggle);
            bar(player, cfg.message("actionbar-disabled"), toggle);
        }
    }

    String names(String text, Player player, Toggle toggle) {
        Cfg cfg = plugin.cfg();
        ItemDef def = cfg.itemFor(toggle);
        Category category = cfg.categoryOf(toggle);
        String label = Text.color(def.name);
        return text.replace("%toggle%", Text.strip(def.name)).replace("%label%", label)
                .replace("%category%", category == null ? "" : Text.strip(category.item.name))
                .replace("%player%", player.getName());
    }

    private void say(Player player, String message, Toggle toggle) {
        if (message == null || message.isEmpty()) return;
        player.sendMessage(plugin.cfg().prefix + Text.color(names(message, player, toggle)));
    }

    private void bar(Player player, String message, Toggle toggle) {
        if (message == null || message.isEmpty()) return;
        ActionBar.send(player, Text.color(names(message, player, toggle)));
    }

    /** Says something without a switch, such as the command-owned line. */
    void say(Player player, String message) {
        if (message != null && !message.isEmpty()) player.sendMessage(plugin.cfg().prefix + Text.color(message));
    }

    void deny(Player player) { play(player, plugin.cfg().soundDeny); }

    // ------------------------------------------------------------------ sounds

    private void play(Player player, Cfg.Sound sound) {
        if (sound.name.isEmpty() || sound.volume <= 0f) return;
        String name = sound.name;
        if (name.contains("goat_horn") && !Version.atLeast(19, 0)) {
            // Goat horns exist from 1.19.
            name = Version.atLeast(9, 0) ? "entity.player.levelup" : "random.levelup";
        } else if (!Version.atLeast(9, 0)) {
            // Old servers use the old sound names.
            if (name.equals("ui.button.click")) name = "random.click";
            else if (name.equals("entity.villager.no")) name = "mob.villager.no";
            else if (name.equals("block.chest.open")) name = "random.chestopen";
            else return;
        }
        try {
            player.playSound(player.getLocation(), name, sound.volume, sound.pitch);
        } catch (Throwable ignored) {
            // A wrong sound name in config.yml must never break a click.
        }
    }

    // ------------------------------------------------------------------ dialog

    private String label(String sprite, String colored) {
        String text = Text.component(colored);
        if (!icons() || sprite == null || sprite.isEmpty()) return text;
        String inner = text.startsWith("[") ? text.substring(1, text.length() - 1) : text;
        return "[" + Text.sprite(sprite) + ",{\"text\":\" \"}," + inner + "]";
    }

    private String button(String label, String command, int width) {
        return "{\"label\":" + label + ",\"width\":" + width + ",\"action\":{\"type\":\"minecraft:run_command\","
                + "\"command\":" + Text.quote(plugin.cfg().commandPrefix + command) + "}}";
    }

    private String message(String colored) {
        return "{\"type\":\"minecraft:plain_message\",\"contents\":" + Text.component(colored) + ",\"width\":300}";
    }

    /** Uses the vanilla dialog command, so no 1.21.6 API is needed. Returns false to fall back to the chest GUI. */
    private boolean dialog(Player player, Category category) {
        Cfg cfg = plugin.cfg();
        List<String> body = new ArrayList<>();
        List<String> actions = new ArrayList<>();
        int columns = 1;
        String title;
        if (category == null) {
            title = cfg.mainTitle;
            if (!cfg.mainHeader.isEmpty()) body.add(message(cfg.mainHeader));
            for (Entry e : entries(null)) {
                if (e.category == null) continue;
                actions.add(button(label(e.category.item.sprite, fill(player, e.category.item.name, null)),
                        "settings " + e.category.key, 200));
            }
            columns = 2;
        } else {
            title = category.title;
            if (!category.description.isEmpty()) {
                List<String> lines = new ArrayList<>();
                for (String d : category.description) lines.add(fill(player, d, null));
                body.add(message(String.join("\n", lines)));
            }
            for (Entry e : entries(category)) {
                if (e.toggle != null) {
                    ItemDef def = cfg.itemFor(e.toggle);
                    Toggles.State state = plugin.toggles().state(player, e.toggle);
                    String text = Text.color(cfg.textToggleLabel.replace("%name%", fill(player, def.name, e.toggle))
                            .replace("%status%", status(state)));
                    actions.add(button(Text.component(text), "settings toggle " + e.toggle.id, 250));
                } else if (e.button != null && isBack(e)) {
                    actions.add(button(Text.component(fill(player, e.button.name, null)), "settings", 250));
                } else if (e.button != null && !isClose(e) && !e.button.command.isEmpty()) {
                    actions.add(button(Text.component(fill(player, e.button.name, null)), e.button.command, 250));
                } else if (e.button != null && !isClose(e)) {
                    // Text-only item, such as the tier info: name and lore become a paragraph.
                    List<String> lines = new ArrayList<>();
                    lines.add(fill(player, e.button.name, null));
                    for (String l : e.button.lore) lines.add(fill(player, l, null));
                    body.add(0, message(String.join("\n", lines)));
                }
            }
        }
        if (actions.isEmpty()) return false;
        String json = "{\"type\":\"minecraft:multi_action\",\"title\":" + Text.component(title)
                + ",\"body\":[" + String.join(",", body) + "],\"actions\":[" + String.join(",", actions) + "],"
                + "\"exit_action\":{\"label\":" + Text.component(cfg.textClose) + ",\"width\":200},"
                + "\"columns\":" + columns + "}";
        try {
            return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:dialog show " + player.getName() + " " + json);
        } catch (Exception e) {
            plugin.getLogger().warning("Dialog failed, using the chest GUI: " + e.getMessage());
            return false;
        }
    }

    /** Lower-case first word of a typed command without a namespace, used by the command guard. */
    static String bare(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        int colon = w.indexOf(':');
        return colon >= 0 ? w.substring(colon + 1) : w;
    }
}
