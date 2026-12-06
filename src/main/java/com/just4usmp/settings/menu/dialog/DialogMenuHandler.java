package com.just4usmp.settings.menu.dialog;

import com.just4usmp.settings.Just4USettingsPlugin;
import com.just4usmp.settings.config.SettingsConfig;
import com.just4usmp.settings.model.CategoryDefinition;
import com.just4usmp.settings.model.ToggleDefinition;
import com.just4usmp.settings.model.ToggleState;
import com.just4usmp.settings.util.SoundUtil;
import com.just4usmp.settings.util.TextUtil;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class DialogMenuHandler {

    public static final String NAMESPACE = "just4usettings";

    private final Just4USettingsPlugin plugin;

    public DialogMenuHandler(Just4USettingsPlugin plugin) {
        this.plugin = plugin;
    }

    public void openMain(Player player) {
        SettingsConfig cfg = plugin.settings();
        List<ActionButton> buttons = new ArrayList<>();

        for (CategoryDefinition cat : cfg.categories().values()) {
            int count = cfg.togglesForCategory(cat.id()).size();
            Component label = TextUtil.component(cat.dialogIcon() + "&f" + cat.name());
            Component tooltip = TextUtil.component(
                    "&f" + cat.name() + "\n&7" + cat.description() + "\n\n&e" + count + " settings &8• &aClick to open"
            );
            buttons.add(ActionButton.builder(label)
                    .tooltip(tooltip)
                    .width(cfg.dialogCategoryButtonWidth())
                    .action(DialogAction.customClick(Key.key(NAMESPACE, "cat/" + cat.id()), null))
                    .build());
        }

        if (cfg.dialogShowModeSwitch()) {
            buttons.add(ActionButton.builder(TextUtil.component("&b⇄ &fChest GUI"))
                    .tooltip(TextUtil.component("&7Switch to the Legacy Chest GUI menu."))
                    .width(cfg.dialogCategoryButtonWidth())
                    .action(DialogAction.customClick(Key.key(NAMESPACE, "switch_gui"), null))
                    .build());
        }

        ActionButton exitButton = ActionButton.builder(TextUtil.component("&cClose"))
                .tooltip(TextUtil.component("&7Close settings"))
                .width(120)
                .action(DialogAction.customClick(Key.key(NAMESPACE, "close"), null))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(TextUtil.component(cfg.dialogMainTitle()))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(TextUtil.component(cfg.dialogMainSubtitle()))))
                        .build())
                .type(DialogType.multiAction(buttons)
                        .columns(cfg.dialogColumns())
                        .exitAction(exitButton)
                        .build())
        );

        SoundUtil.play(player, cfg.menuOpenSound());
        player.showDialog(dialog);
    }

    public void openCategory(Player player, String categoryId) {
        SettingsConfig cfg = plugin.settings();
        CategoryDefinition cat = cfg.categories().get(categoryId);
        if (cat == null) {
            openMain(player);
            return;
        }

        List<ToggleDefinition> toggles = cfg.togglesForCategory(categoryId);
        List<ActionButton> buttons = new ArrayList<>();

        for (ToggleDefinition toggle : toggles) {
            ToggleState state = plugin.toggleService().getState(player, toggle);
            String badge = switch (state) {
                case ON -> "&#71F521[ON]";
                case OFF -> "&#FF2121[OFF]";
                case UNKNOWN -> "&7[?]";
            };
            String action = cfg.actionLabel(state);
            String status = cfg.statusLabel(state);

            Component label = TextUtil.component(toggle.dialogIcon() + "&f" + toggle.name() + " " + badge);

            StringBuilder tip = new StringBuilder();
            tip.append("&f").append(toggle.name()).append("\n");
            for (String line : toggle.lore()) {
                if (line.contains("%status%") || line.contains("%action%")) continue;
                if (!line.isBlank()) {
                    tip.append(line).append("\n");
                }
            }
            tip.append("\n&fStatus: ").append(status).append("\n&eClick to ").append(action);

            buttons.add(ActionButton.builder(label)
                    .tooltip(TextUtil.component(tip.toString()))
                    .width(cfg.dialogToggleButtonWidth())
                    .action(DialogAction.customClick(Key.key(NAMESPACE, "toggle/" + toggle.id()), null))
                    .build());
        }

        if (buttons.isEmpty()) {
            buttons.add(ActionButton.builder(TextUtil.component("&7No settings in this category"))
                    .width(cfg.dialogToggleButtonWidth())
                    .build());
        }

        ActionButton backButton = ActionButton.builder(TextUtil.component("&e« Back"))
                .tooltip(TextUtil.component("&7Return to categories"))
                .width(120)
                .action(DialogAction.customClick(Key.key(NAMESPACE, "back"), null))
                .build();

        int columns = toggles.size() > 6 ? 2 : 1;
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(TextUtil.component(cat.dialogIcon() + "&f" + cat.name()))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(TextUtil.component("&7" + cat.description()))))
                        .build())
                .type(DialogType.multiAction(buttons)
                        .columns(columns)
                        .exitAction(backButton)
                        .build())
        );

        player.showDialog(dialog);
    }
}
