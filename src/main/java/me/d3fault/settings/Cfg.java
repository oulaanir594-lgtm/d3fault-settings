package me.d3fault.settings;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Immutable snapshot of config.yml and menu-settings.yml (with the language laid over them). */
final class Cfg {
    static final class Sound {
        final String name;
        final float volume, pitch;

        Sound(String name, float volume, float pitch) {
            this.name = name;
            this.volume = volume;
            this.pitch = pitch;
        }
    }

    final String prefix;
    final boolean guiOnly;
    final boolean iconsOff;
    final String commandPrefix;
    final boolean intercept;
    final String grant, revoke;
    final Map<String, String> messages = new HashMap<>();
    final String statusOn, statusOff, statusUnknown;
    final List<String> loreOn, loreOff;
    final String colorOn, colorOff;
    final String actionOn, actionOff;
    final boolean cooldownEnabled;
    final int cooldownSeconds;
    final Sound soundOpen, soundClick, soundDeny;
    final Map<String, Toggle> toggles = new LinkedHashMap<>();

    // menu-settings.yml
    final String mainTitle, mainHeader, textClose, textBack, textToggleLabel;
    final List<String> mainLayout;
    final ItemDef filler;
    final ItemDef back, close;
    /** Extra buttons by symbol (tier info, shortcuts to commands). */
    final Map<Character, ItemDef> buttons = new LinkedHashMap<>();
    final Map<String, Category> categories = new LinkedHashMap<>();
    final Map<String, ItemDef> toggleItems = new HashMap<>();

    Cfg(FileConfiguration config, FileConfiguration menu) {
        prefix = Text.color(config.getString("prefix", ""));
        guiOnly = "GUI".equalsIgnoreCase(config.getString("menu-mode", "AUTO"));
        iconsOff = "OFF".equalsIgnoreCase(config.getString("icons", "AUTO"))
                || "false".equalsIgnoreCase(config.getString("icons", "AUTO"));
        commandPrefix = config.getString("dialog.command-prefix", "");
        intercept = config.getBoolean("intercept-commands", true);
        grant = config.getString("permission-commands.grant", "lp user %player% permission set %permission% true");
        revoke = config.getString("permission-commands.revoke", "lp user %player% permission set %permission% false");

        ConfigurationSection msg = config.getConfigurationSection("messages");
        if (msg != null) {
            for (String key : msg.getKeys(false)) messages.put(key, msg.getString(key, ""));
        }

        statusOn = Text.color(pick(config, "status", "on", "true", "&aENABLED"));
        statusOff = Text.color(pick(config, "status", "off", "false", "&cDISABLED"));
        statusUnknown = Text.color(config.getString("status.unknown", "&7&lUNKNOWN"));
        loreOn = colored(listOf(config, "state-lore", "on", "true"));
        loreOff = colored(listOf(config, "state-lore", "off", "false"));
        colorOn = Text.color(pick(config, "status-color", "on", "true", "&a"));
        colorOff = Text.color(pick(config, "status-color", "off", "false", "&c"));
        actionOn = pick(config, "action", "on", "true", "Disable");
        actionOff = pick(config, "action", "off", "false", "Enable");
        cooldownEnabled = config.getBoolean("cooldown.enabled", false);
        cooldownSeconds = Math.max(0, config.getInt("cooldown.seconds", 0));
        soundOpen = sound(config, "menu-open");
        soundClick = sound(config, "click");
        soundDeny = sound(config, "deny");

        ConfigurationSection section = config.getConfigurationSection("toggles");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection t = section.getConfigurationSection(id);
                if (t == null) continue;
                String symbol = t.getString("symbol", "");
                String type = t.getString("type", "").toLowerCase(Locale.ROOT);
                if (symbol.length() != 1) continue;
                if (type.equals("permission") && !t.getString("permission", "").isEmpty()) {
                    toggles.put(id, new Toggle(id, symbol.charAt(0), Toggle.Type.PERMISSION,
                            t.getString("permission"), t.getBoolean("inverted", false), "", false, ""));
                } else if (type.equals("command") && !t.getString("command", "").isEmpty()) {
                    toggles.put(id, new Toggle(id, symbol.charAt(0), Toggle.Type.COMMAND, "", false,
                            t.getString("command").trim(), t.getBoolean("console", false),
                            t.getString("state-placeholder", "")));
                }
            }
        }

        mainTitle = Text.color(menu.getString("main.title", "Settings"));
        mainHeader = Text.color(menu.getString("main.header", ""));
        mainLayout = menu.getStringList("main.layout");
        filler = item(menu.getConfigurationSection("filler"));
        textClose = Text.color(menu.getString("text.close", "&cClose"));
        textBack = Text.color(menu.getString("text.back", "&7« Back"));
        textToggleLabel = menu.getString("text.toggle-label", "%name%&8: %status%");
        ItemDef backDef = null, closeDef = null;
        ConfigurationSection b = menu.getConfigurationSection("buttons");
        if (b != null) {
            for (String id : b.getKeys(false)) {
                ConfigurationSection s = b.getConfigurationSection(id);
                if (s == null || s.getString("symbol", "").length() != 1) continue;
                char symbol = s.getString("symbol").charAt(0);
                ItemDef def = item(s);
                if (id.equals("back")) backDef = def;
                else if (id.equals("close")) closeDef = def;
                buttons.put(symbol, def);
            }
        }
        back = backDef;
        close = closeDef;
        ConfigurationSection cats = menu.getConfigurationSection("categories");
        if (cats != null) {
            for (String key : cats.getKeys(false)) {
                ConfigurationSection s = cats.getConfigurationSection(key);
                if (s == null || s.getString("symbol", "").length() != 1) continue;
                categories.put(key, new Category(key, s.getString("symbol").charAt(0), item(s),
                        colored(s.getStringList("description")), Text.color(s.getString("title", "")),
                        s.getStringList("layout")));
            }
        }
        ConfigurationSection items = menu.getConfigurationSection("toggles");
        if (items != null) {
            for (String id : items.getKeys(false)) {
                ConfigurationSection s = items.getConfigurationSection(id);
                if (s != null) toggleItems.put(id, item(s));
            }
        }
    }

    /** Back and close are always defined, even if the buttons: section is missing. */
    ItemDef backButton() {
        return back != null ? back : new ItemDef("ARROW", textBack, null, "", "");
    }

    ItemDef closeButton() {
        return close != null ? close : new ItemDef("BARRIER", textClose, null, "", "");
    }

    ItemDef itemFor(Toggle toggle) {
        ItemDef def = toggleItems.get(toggle.id);
        return def != null ? def : new ItemDef("PAPER", "&f" + toggle.id, null, "", "");
    }

    String message(String key) {
        return messages.getOrDefault(key, "");
    }

    /** Category whose layout holds the toggle, or null. */
    Category categoryOf(Toggle toggle) {
        for (Category c : categories.values()) {
            for (String row : c.layout) {
                if (row.indexOf(toggle.symbol) >= 0) return c;
            }
        }
        return null;
    }

    Toggle bySymbol(char symbol) {
        for (Toggle t : toggles.values()) {
            if (t.symbol == symbol) return t;
        }
        return null;
    }

    Category categoryBySymbol(char symbol) {
        for (Category c : categories.values()) {
            if (c.symbol == symbol) return c;
        }
        return null;
    }

    // ------------------------------------------------------------ reading helpers

    private static ItemDef item(ConfigurationSection s) {
        if (s == null) return new ItemDef("BLACK_STAINED_GLASS_PANE|STAINED_GLASS_PANE:15", " ", null, "", "");
        return new ItemDef(s.getString("material"), s.getString("name"), s.getStringList("lore"),
                s.getString("sprite"), s.getString("command"));
    }

    /** status: on / off. YAML 1.1 reads an unquoted on: as true, so that form is accepted too. */
    private static String pick(FileConfiguration c, String section, String word, String boolWord, String fallback) {
        String value = c.getString(section + "." + word);
        if (value == null) value = c.getString(section + "." + boolWord);
        return value == null ? fallback : value;
    }

    private static List<String> listOf(FileConfiguration c, String section, String word, String boolWord) {
        List<String> list = c.getStringList(section + "." + word);
        return list.isEmpty() ? c.getStringList(section + "." + boolWord) : list;
    }

    private static List<String> colored(List<String> lines) {
        List<String> out = new ArrayList<>();
        for (String line : lines) out.add(Text.color(line));
        return Collections.unmodifiableList(out);
    }

    private static Sound sound(FileConfiguration c, String key) {
        return new Sound(c.getString("sounds." + key + ".sound", ""),
                (float) c.getDouble("sounds." + key + ".volume", 1.0),
                (float) c.getDouble("sounds." + key + ".pitch", 1.0));
    }

    // ------------------------------------------------------------ loading

    /** Reads a yaml file and lays lang/<code>/<name> over it when a language other than EN is set. */
    static FileConfiguration view(FileConfiguration disk, File langFile) {
        YamlConfiguration view = new YamlConfiguration();
        for (String key : disk.getKeys(true)) {
            if (!disk.isConfigurationSection(key)) view.set(key, disk.get(key));
        }
        if (langFile != null && langFile.isFile()) {
            YamlConfiguration over = YamlConfiguration.loadConfiguration(langFile);
            for (String key : over.getKeys(true)) {
                if (!over.isConfigurationSection(key)) view.set(key, over.get(key));
            }
        }
        return view;
    }
}
