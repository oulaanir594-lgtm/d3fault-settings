package com.d3fault.rules;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Native 1.21.6+ Dialog view with an optional category menu.
 * This class is only exercised when the Dialog API is available, so it never
 * causes class-loading errors on older servers.
 */
public final class DialogRuleView {

    private static final int TEXT_WIDTH = 300;
    private static final int RULE_TEXT_WIDTH = 280;
    private static final int ICON_SIZE = 16;
    private static final int BUTTON_WIDTH = 140;
    private static final int MENU_BUTTON_WIDTH = 145;

    /** Buttons must stay usable for as long as the dialog is open, so uses are unlimited. */
    private static final ClickCallback.Options CLICK_OPTIONS = ClickCallback.Options.builder()
            .uses(ClickCallback.UNLIMITED_USES)
            .lifetime(ClickCallback.DEFAULT_LIFETIME)
            .build();

    private final D3faultRulesPlugin plugin;

    public DialogRuleView(D3faultRulesPlugin plugin) {
        this.plugin = plugin;
    }

    /** Entry point: category menu when enabled and configured, otherwise a single list of rules. */
    public void open(Player player) {
        boolean useCategories = plugin.getConfig().getBoolean("dialog.categories", true)
                && !visibleCategories().isEmpty();
        if (useCategories) {
            openMenu(player);
        } else {
            showRules(player, title(), intro(), rule -> true, null);
        }
    }

    // ───────────────────────── Category menu ─────────────────────────

    private void openMenu(Player player) {
        MiniMessage mm = plugin.getMiniMessage();
        List<D3faultRulesPlugin.Category> categories = visibleCategories();

        List<DialogBody> body = new ArrayList<>();
        String menuIntro = plugin.getConfig().getString("dialog.menu-intro", "");
        if (!menuIntro.isBlank()) {
            body.add(DialogBody.plainMessage(mm.deserialize(menuIntro), TEXT_WIDTH));
        }

        String countFormat = plugin.getConfig().getString("dialog.rule-count", "<dark_gray><count> rules");
        List<ActionButton> buttons = new ArrayList<>();

        for (D3faultRulesPlugin.Category category : categories) {
            int count = plugin.rulesIn(category).size();

            Component text = mm.deserialize(categoryHeading(category) + "<newline><gray>" + category.description())
                    .append(Component.newline())
                    .append(mm.deserialize(countFormat, Placeholder.unparsed("count", String.valueOf(count))));

            body.add(DialogBody.item(category.icon().build())
                    .description(DialogBody.plainMessage(text, RULE_TEXT_WIDTH))
                    .showDecorations(false)
                    .showTooltip(false)
                    .width(ICON_SIZE)
                    .height(ICON_SIZE)
                    .build());

            buttons.add(ActionButton.create(
                    mm.deserialize("<" + category.color() + ">" + category.name() + "</" + category.color() + ">"),
                    mm.deserialize("<gray>" + category.description()),
                    MENU_BUTTON_WIDTH,
                    run(() -> showCategory(player, category))));
        }

        if (plugin.getConfig().getBoolean("dialog.show-all-button", true)) {
            buttons.add(ActionButton.create(
                    mm.deserialize(plugin.getConfig().getString("dialog.all-rules-button", "<white>All Rules")),
                    mm.deserialize(plugin.getConfig().getString("dialog.all-rules-tooltip",
                            "<gray>View every rule on one page")),
                    MENU_BUTTON_WIDTH,
                    run(() -> showRules(player, title(), intro(), rule -> true, () -> openMenu(player)))));
        }

        String footer = plugin.getConfig().getString("dialog.footer", "");
        if (!footer.isBlank()) {
            body.add(DialogBody.plainMessage(mm.deserialize(footer), TEXT_WIDTH));
        }

        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(title())
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons)
                        .exitAction(closeButton())
                        .columns(2)
                        .build()));

        player.showDialog(dialog);
    }

    // ───────────────────────── Category page ─────────────────────────

    private void showCategory(Player player, D3faultRulesPlugin.Category category) {
        MiniMessage mm = plugin.getMiniMessage();
        Component title = mm.deserialize(categoryHeading(category));
        Component header = mm.deserialize("<gray>" + category.description());

        showRules(player, title, header,
                rule -> rule.category().equalsIgnoreCase(category.id()),
                () -> openMenu(player));
    }

    // ───────────────────────── Rule list ─────────────────────────

    /**
     * Shows a list of rules. When {@code back} is null the dialog has a single close button,
     * otherwise it offers a Back button (returning to the menu) plus a close button.
     */
    private void showRules(Player player, Component title, Component header,
                           Predicate<D3faultRulesPlugin.Rule> filter, Runnable back) {
        MiniMessage mm = plugin.getMiniMessage();

        List<DialogBody> body = new ArrayList<>();
        if (header != null) {
            body.add(DialogBody.plainMessage(header, TEXT_WIDTH));
        }

        List<D3faultRulesPlugin.Rule> rules = plugin.getRules();
        int added = 0;
        for (int i = 0; i < rules.size(); i++) {
            D3faultRulesPlugin.Rule rule = rules.get(i);
            if (!filter.test(rule)) {
                continue;
            }
            body.add(ruleBody(rule, i + 1));
            added++;
        }

        if (added == 0) {
            body.add(DialogBody.plainMessage(
                    mm.deserialize(plugin.getConfig().getString(
                            "dialog.empty-message", "<gray>No rules have been configured yet.")),
                    TEXT_WIDTH));
        }

        String footer = plugin.getConfig().getString("dialog.footer", "");
        if (!footer.isBlank()) {
            body.add(DialogBody.plainMessage(mm.deserialize(footer), TEXT_WIDTH));
        }

        DialogBase base = DialogBase.builder(title)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        Dialog dialog;
        if (back == null) {
            dialog = Dialog.create(factory -> factory.empty()
                    .base(base)
                    .type(DialogType.notice(closeButton())));
        } else {
            ActionButton backButton = ActionButton.create(
                    mm.deserialize(plugin.getConfig().getString("dialog.back-button", "« Back")),
                    null,
                    BUTTON_WIDTH,
                    run(back));
            dialog = Dialog.create(factory -> factory.empty()
                    .base(base)
                    .type(DialogType.multiAction(List.of(backButton))
                            .exitAction(closeButton())
                            .columns(1)
                            .build()));
        }

        player.showDialog(dialog);
    }

    private DialogBody ruleBody(D3faultRulesPlugin.Rule rule, int number) {
        MiniMessage mm = plugin.getMiniMessage();

        String text = "<" + rule.color() + "><bold>" + number + ". " + rule.title()
                + "</bold></" + rule.color() + ">"
                + "<newline><gray>" + rule.description();

        Component content = mm.deserialize(text);
        Component punishment = plugin.punishmentLine(rule);
        if (punishment != null) {
            content = content.append(Component.newline()).append(punishment);
        }

        return DialogBody.item(rule.dialogItem().build())
                .description(DialogBody.plainMessage(content, RULE_TEXT_WIDTH))
                .showDecorations(false)
                .showTooltip(false)
                .width(ICON_SIZE)
                .height(ICON_SIZE)
                .build();
    }

    // ───────────────────────── Helpers ─────────────────────────

    /** Categories that actually contain at least one rule. */
    private List<D3faultRulesPlugin.Category> visibleCategories() {
        return plugin.getCategories().stream()
                .filter(category -> !plugin.rulesIn(category).isEmpty())
                .toList();
    }

    private String categoryHeading(D3faultRulesPlugin.Category category) {
        return "<" + category.color() + "><bold>" + category.name() + "</bold></" + category.color() + ">";
    }

    private Component title() {
        return plugin.getMiniMessage().deserialize(plugin.getConfig().getString(
                "dialog.title", "<white><bold>SERVER RULES</bold></white>"));
    }

    private Component intro() {
        String intro = plugin.getConfig().getString("dialog.intro", "");
        return intro.isBlank() ? null : plugin.getMiniMessage().deserialize(intro);
    }

    private ActionButton closeButton() {
        return ActionButton.create(
                plugin.getMiniMessage().deserialize(plugin.getConfig().getString(
                        "dialog.close-button", "I Understand")),
                null,
                BUTTON_WIDTH,
                null);
    }

    /** Wraps a task as a dialog click action; it runs on the next tick on the main thread. */
    private DialogAction run(Runnable task) {
        return DialogAction.customClick(
                (response, audience) -> plugin.getServer().getScheduler().runTask(plugin, () -> task.run()),
                CLICK_OPTIONS);
    }
}
