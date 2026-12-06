package com.d3fault.rules;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class D3faultRulesPlugin extends JavaPlugin {

    /** Available display modes. */
    public enum DisplayMode {
        AUTO, DIALOG, LEGACY;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static DisplayMode parse(String input) {
            if (input == null) {
                return null;
            }
            try {
                return valueOf(input.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
    }

    /** A single rule loaded from config.yml. */
    public record Rule(String title, String description, Material material, String color) {
    }

    private static final Material[] DEFAULT_SHULKERS = {
            Material.RED_SHULKER_BOX,
            Material.ORANGE_SHULKER_BOX,
            Material.YELLOW_SHULKER_BOX,
            Material.LIME_SHULKER_BOX,
            Material.LIGHT_BLUE_SHULKER_BOX,
            Material.PURPLE_SHULKER_BOX,
            Material.PINK_SHULKER_BOX
    };

    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final List<Rule> rules = new ArrayList<>();
    private DisplayMode displayMode = DisplayMode.AUTO;

    private DialogRuleView dialogView;
    private LegacyGuiRuleView legacyView;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        this.legacyView = new LegacyGuiRuleView(this);
        this.dialogView = new DialogRuleView(this);

        PluginCommand command = getCommand("rules");
        if (command != null) {
            RulesCommand executor = new RulesCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        getLogger().info("Display mode: " + displayMode.id()
                + " | Dialog API: " + ClientSupportUtil.isDialogApiAvailable()
                + " | Floodgate: " + ClientSupportUtil.isFloodgateAvailable()
                + " | ViaVersion: " + ClientSupportUtil.isViaVersionAvailable());
    }

    /** Re-reads config.yml from disk and refreshes all cached settings. */
    public void reloadSettings() {
        reloadConfig();
        loadSettings();
    }

    private void loadSettings() {
        FileConfiguration config = getConfig();

        String rawMode = config.getString("display-mode", "auto");
        DisplayMode parsed = DisplayMode.parse(rawMode);
        if (parsed == null) {
            getLogger().warning("Unknown display-mode '" + rawMode + "', using 'auto'.");
            parsed = DisplayMode.AUTO;
        }
        this.displayMode = parsed;

        rules.clear();
        List<Map<?, ?>> rawRules = config.getMapList("rules");
        int index = 0;
        for (Map<?, ?> map : rawRules) {
            Object titleObj = map.get("title");
            Object descObj = map.get("description");
            Object matObj = map.get("material");
            Object colorObj = map.get("color");

            String title = titleObj != null ? String.valueOf(titleObj) : "Rule " + (index + 1);
            String description = descObj != null ? String.valueOf(descObj) : "";
            String color = colorObj != null ? String.valueOf(colorObj) : "white";

            Material material = null;
            if (matObj != null) {
                material = Material.matchMaterial(String.valueOf(matObj));
            }
            if (material == null) {
                material = DEFAULT_SHULKERS[index % DEFAULT_SHULKERS.length];
            }

            rules.add(new Rule(title, description, material, color));
            index++;
        }
    }

    /** Persists a new display mode to config.yml and applies it. */
    public void setDisplayMode(DisplayMode mode) {
        getConfig().set("display-mode", mode.id());
        saveConfig();
        this.displayMode = mode;
    }

    public DisplayMode getDisplayMode() {
        return displayMode;
    }

    public List<Rule> getRules() {
        return List.copyOf(rules);
    }

    public MiniMessage getMiniMessage() {
        return miniMessage;
    }

    public DialogRuleView getDialogView() {
        return dialogView;
    }

    public LegacyGuiRuleView getLegacyView() {
        return legacyView;
    }

    /** Builds a prefixed message from config.yml, with optional {@code <mode>} placeholder. */
    public Component message(String key, String mode) {
        String prefix = getConfig().getString("messages.prefix", "");
        String body = getConfig().getString("messages." + key, "");
        return miniMessage.deserialize(prefix + body, Placeholder.unparsed("mode", mode == null ? "" : mode));
    }

    public Component message(String key) {
        return message(key, null);
    }
}
