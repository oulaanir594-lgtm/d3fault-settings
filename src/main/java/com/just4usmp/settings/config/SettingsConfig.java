package com.just4usmp.settings.config;

import com.just4usmp.settings.model.CategoryDefinition;
import com.just4usmp.settings.model.MenuMode;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.model.ToggleState;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;

public final class SettingsConfig {

    public record SoundSpec(String sound, float volume, float pitch) {
    }

    private final String serverName;
    private final String prefix;
    private final MenuMode defaultMenuMode;

    private final String dialogMainTitle;
    private final String dialogMainSubtitle;
    private final int dialogColumns;
    private final int dialogCategoryButtonWidth;
    private final int dialogToggleButtonWidth;
    private final boolean dialogShowModeSwitch;

    private final String guiMainTitle;
    private final String guiCategoryTitle;
    private final int guiMainRows;
    private final Material guiFillerMaterial;
    private final Material guiBackMaterial;
    private final Material guiCloseMaterial;
    private final Material guiModeSwitchMaterial;

    private final String grantCommand;
    private final String revokeCommand;

    private final Map<ToggleState, String> statusLabels = new EnumMap<>(ToggleState.class);
    private final Map<ToggleState, String> statusColors = new EnumMap<>(ToggleState.class);
    private final Map<ToggleState, String> actionLabels = new EnumMap<>(ToggleState.class);
    private final Map<ToggleState, List<String>> stateLore = new EnumMap<>(ToggleState.class);

    private final boolean cooldownEnabled;
    private final int cooldownSeconds;
    private final int saveIntervalSeconds;

    private final SoundSpec menuOpenSound;
    private final SoundSpec clickSound;
    private final SoundSpec denySound;

    private final Set<String> ownedCommands;
    private final Map<String, String> messages = new HashMap<>();

    private final Map<String, CategoryDefinition> categories = new LinkedHashMap<>();
    private final Map<String, ToggleDefinition> toggles = new LinkedHashMap<>();
    private final Map<String, List<ToggleDefinition>> togglesByCategory = new LinkedHashMap<>();

    public SettingsConfig(FileConfiguration cfg) {
        this.serverName = cfg.getString("server-name", "Just4U SMP");
        this.prefix = cfg.getString("prefix", "&#AEADAD&lSETTINGS &#9B9B9B» ");
        this.defaultMenuMode = MenuMode.parse(cfg.getString("menu-mode", "AUTO"), MenuMode.AUTO);

        this.dialogMainTitle = cfg.getString("dialog.main-title", "&f" + serverName + " Settings");
        this.dialogMainSubtitle = cfg.getString("dialog.main-subtitle", "&7Choose a category to change your " + serverName + " settings");
        this.dialogColumns = Math.max(1, cfg.getInt("dialog.columns", 2));
        this.dialogCategoryButtonWidth = Math.max(80, Math.min(1024, cfg.getInt("dialog.category-button-width", 160)));
        this.dialogToggleButtonWidth = Math.max(80, Math.min(1024, cfg.getInt("dialog.toggle-button-width", 220)));
        this.dialogShowModeSwitch = cfg.getBoolean("dialog.show-mode-switch-button", true);

        this.guiMainTitle = cfg.getString("gui.main-title", "&#AEADAD&l" + serverName + " &8| &7Settings");
        this.guiCategoryTitle = cfg.getString("gui.category-title", "&#AEADAD&lSettings &8» &f%category%");
        this.guiMainRows = Math.max(3, Math.min(6, cfg.getInt("gui.main-rows", 4)));
        this.guiFillerMaterial = parseMaterial(cfg.getString("gui.filler-material"), Material.GRAY_STAINED_GLASS_PANE);
        this.guiBackMaterial = parseMaterial(cfg.getString("gui.back-material"), Material.ARROW);
        this.guiCloseMaterial = parseMaterial(cfg.getString("gui.close-material"), Material.BARRIER);
        this.guiModeSwitchMaterial = parseMaterial(cfg.getString("gui.mode-switch-material"), Material.COMPARATOR);

        this.grantCommand = cfg.getString("permission-commands.grant", "lp user %player% permission set %permission% true");
        this.revokeCommand = cfg.getString("permission-commands.revoke", "lp user %player% permission set %permission% false");

        statusLabels.put(ToggleState.ON, getBoolKeyString(cfg, "status", "on", "true", "&#71F521&lENABLED"));
        statusLabels.put(ToggleState.OFF, getBoolKeyString(cfg, "status", "off", "false", "&#FF2121&lDISABLED"));
        statusLabels.put(ToggleState.UNKNOWN, cfg.getString("status.unknown", "&7&lUNKNOWN"));

        statusColors.put(ToggleState.ON, getBoolKeyString(cfg, "status-color", "on", "true", "&#71F521"));
        statusColors.put(ToggleState.OFF, getBoolKeyString(cfg, "status-color", "off", "false", "&#FF2121"));
        statusColors.put(ToggleState.UNKNOWN, cfg.getString("status-color.unknown", "&7"));

        actionLabels.put(ToggleState.ON, getBoolKeyString(cfg, "action", "on", "true", "Disable"));
        actionLabels.put(ToggleState.OFF, getBoolKeyString(cfg, "action", "off", "false", "Enable"));
        actionLabels.put(ToggleState.UNKNOWN, cfg.getString("action.unknown", "Toggle"));

        stateLore.put(ToggleState.ON, getBoolKeyList(cfg, "state-lore", "on", "true", List.of("&f", "&fStatus: &#71F521ENABLED")));
        stateLore.put(ToggleState.OFF, getBoolKeyList(cfg, "state-lore", "off", "false", List.of("&f", "&fStatus: &#FF2121DISABLED")));
        stateLore.put(ToggleState.UNKNOWN, cfg.getStringList("state-lore.unknown"));

        this.cooldownEnabled = cfg.getBoolean("cooldown.enabled", false);
        this.cooldownSeconds = Math.max(0, cfg.getInt("cooldown.seconds", 0));
        this.saveIntervalSeconds = Math.max(0, cfg.getInt("data.save-interval-seconds", 300));

        this.menuOpenSound = readSound(cfg, "sounds.menu-open", "item.goat_horn.sound.0", 0.35f, 1.2f);
        this.clickSound = readSound(cfg, "sounds.click", "block.note_block.pling", 0.6f, 1.5f);
        this.denySound = readSound(cfg, "sounds.deny", "block.note_block.bass", 0.7f, 0.8f);

        Set<String> owned = new HashSet<>();
        for (String cmd : cfg.getStringList("owned-commands")) {
            if (cmd != null && !cmd.isBlank()) {
                owned.add(cmd.trim().toLowerCase().replaceFirst("^/", ""));
            }
        }
        this.ownedCommands = Collections.unmodifiableSet(owned);

        ConfigurationSection msgSec = cfg.getConfigurationSection("messages");
        if (msgSec != null) {
            for (String key : msgSec.getKeys(false)) {
                messages.put(key, msgSec.getString(key, ""));
            }
        }

        ConfigurationSection catSec = cfg.getConfigurationSection("categories");
        if (catSec != null) {
            for (String id : catSec.getKeys(false)) {
                ConfigurationSection s = catSec.getConfigurationSection(id);
                if (s == null) continue;
                CategoryDefinition def = new CategoryDefinition(
                        id,
                        s.getString("name", id),
                        s.getString("dialog-icon", ""),
                        s.getInt("gui-slot", 10),
                        parseMaterial(s.getString("gui-material"), Material.PAPER),
                        s.getInt("custom-model-data", 0),
                        s.getString("item-model", ""),
                        s.getString("description", ""),
                        s.getStringList("lore")
                );
                categories.put(id, def);
                togglesByCategory.put(id, new ArrayList<>());
            }
        }

        ConfigurationSection togSec = cfg.getConfigurationSection("toggles");
        if (togSec != null) {
            for (String id : togSec.getKeys(false)) {
                ConfigurationSection s = togSec.getConfigurationSection(id);
                if (s == null) continue;
                String catId = s.getString("category", "gameplay");
                ToggleDefinition def = new ToggleDefinition(
                        id,
                        catId,
                        s.getString("name", id),
                        s.getString("dialog-icon", ""),
                        parseMaterial(s.getString("gui-material"), Material.LEVER),
                        s.getInt("custom-model-data", 0),
                        s.getString("item-model", ""),
                        ToggleDefinition.ToggleType.parse(s.getString("type", "internal")),
                        s.getString("permission", ""),
                        s.getBoolean("inverted", false),
                        s.getString("command", ""),
                        s.getBoolean("console", false),
                        s.getString("state-placeholder", ""),
                        s.getStringList("lore")
                );
                toggles.put(id, def);
                togglesByCategory.computeIfAbsent(catId, ignored -> new ArrayList<>()).add(def);
            }
        }
    }

    private static SoundSpec readSound(FileConfiguration cfg, String path, String defSound, float defVol, float defPitch) {
        return new SoundSpec(
                cfg.getString(path + ".sound", defSound),
                (float) cfg.getDouble(path + ".volume", defVol),
                (float) cfg.getDouble(path + ".pitch", defPitch)
        );
    }

    private static String getBoolKeyString(FileConfiguration cfg, String section, String key, String altKey, String def) {
        if (cfg.contains(section + "." + key)) return cfg.getString(section + "." + key, def);
        if (cfg.contains(section + "." + altKey)) return cfg.getString(section + "." + altKey, def);
        return def;
    }

    private static List<String> getBoolKeyList(FileConfiguration cfg, String section, String key, String altKey, List<String> def) {
        if (cfg.contains(section + "." + key)) return cfg.getStringList(section + "." + key);
        if (cfg.contains(section + "." + altKey)) return cfg.getStringList(section + "." + altKey);
        return def;
    }

    private static Material parseMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) return fallback;
        Material mat = Material.matchMaterial(name.trim().toUpperCase());
        return mat != null ? mat : fallback;
    }

    public String serverName() { return serverName; }
    public String prefix() { return prefix; }
    public MenuMode defaultMenuMode() { return defaultMenuMode; }
    public String dialogMainTitle() { return dialogMainTitle; }
    public String dialogMainSubtitle() { return dialogMainSubtitle; }
    public int dialogColumns() { return dialogColumns; }
    public int dialogCategoryButtonWidth() { return dialogCategoryButtonWidth; }
    public int dialogToggleButtonWidth() { return dialogToggleButtonWidth; }
    public boolean dialogShowModeSwitch() { return dialogShowModeSwitch; }

    public String guiMainTitle() { return guiMainTitle; }
    public String guiCategoryTitle() { return guiCategoryTitle; }
    public int guiMainRows() { return guiMainRows; }
    public Material guiFillerMaterial() { return guiFillerMaterial; }
    public Material guiBackMaterial() { return guiBackMaterial; }
    public Material guiCloseMaterial() { return guiCloseMaterial; }
    public Material guiModeSwitchMaterial() { return guiModeSwitchMaterial; }

    public String grantCommand() { return grantCommand; }
    public String revokeCommand() { return revokeCommand; }

    public String statusLabel(ToggleState state) { return statusLabels.getOrDefault(state, "&7UNKNOWN"); }
    public String statusColor(ToggleState state) { return statusColors.getOrDefault(state, "&7"); }
    public String actionLabel(ToggleState state) { return actionLabels.getOrDefault(state, "Toggle"); }
    public List<String> stateLore(ToggleState state) { return stateLore.getOrDefault(state, List.of()); }

    public boolean cooldownEnabled() { return cooldownEnabled; }
    public int cooldownSeconds() { return cooldownSeconds; }
    public int saveIntervalSeconds() { return saveIntervalSeconds; }

    public SoundSpec menuOpenSound() { return menuOpenSound; }
    public SoundSpec clickSound() { return clickSound; }
    public SoundSpec denySound() { return denySound; }

    public Set<String> ownedCommands() { return ownedCommands; }
    public String message(String key, String fallback) { return messages.getOrDefault(key, fallback); }

    public Map<String, CategoryDefinition> categories() { return Collections.unmodifiableMap(categories); }
    public Map<String, ToggleDefinition> toggles() { return Collections.unmodifiableMap(toggles); }
    public List<ToggleDefinition> togglesForCategory(String categoryId) {
        return Collections.unmodifiableList(togglesByCategory.getOrDefault(categoryId, List.of()));
    }
}
