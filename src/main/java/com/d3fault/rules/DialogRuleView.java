package com.d3fault.rules;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Native 1.21.6+ Dialog view. This class is only exercised when the Dialog API
 * is available, so it never causes class-loading errors on older servers.
 */
public final class DialogRuleView {

    private static final int BODY_WIDTH = 320;
    private static final int BUTTON_WIDTH = 120;

    private final D3faultRulesPlugin plugin;

    public DialogRuleView(D3faultRulesPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        MiniMessage mm = plugin.getMiniMessage();

        Component title = mm.deserialize(
                plugin.getConfig().getString("dialog.title", "<white><bold>Server Rules</bold></white>"));
        Component closeLabel = mm.deserialize(
                plugin.getConfig().getString("dialog.close-button", "Close"));

        List<DialogBody> body = new ArrayList<>();
        List<D3faultRulesPlugin.Rule> rules = plugin.getRules();

        if (rules.isEmpty()) {
            body.add(DialogBody.plainMessage(
                    mm.deserialize(plugin.getConfig().getString(
                            "dialog.empty-message", "<gray>No rules have been configured yet.")),
                    BODY_WIDTH));
        } else {
            int number = 1;
            for (D3faultRulesPlugin.Rule rule : rules) {
                String text = "<" + rule.color() + "><bold>" + number + ". " + rule.title()
                        + "</bold></" + rule.color() + ">"
                        + "<newline><gray>" + rule.description();
                body.add(DialogBody.plainMessage(mm.deserialize(text), BODY_WIDTH));
                number++;
            }
        }

        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.notice(
                        ActionButton.create(closeLabel, null, BUTTON_WIDTH, null))));

        player.showDialog(dialog);
    }
}
