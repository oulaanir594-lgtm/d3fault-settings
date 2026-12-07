package dev.baltop;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Native Minecraft Dialog renderer (Paper 1.21.6+).
 * This class is only instantiated when the Dialog API exists, so older servers never load it.
 */
public final class ModernDialogGui implements GuiRouter.LeaderboardGui {

    private final BaltopPlugin plugin;
    private final EconomyCacheManager cache;
    private final GuiRouter router;

    public ModernDialogGui(BaltopPlugin plugin, EconomyCacheManager cache, GuiRouter router) {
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

        // ---- body
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(plugin.text("gui.dialog.subtitle", viewer), 300));

        List<EconomyCacheManager.Entry> entries = cache.page(page);
        if (entries.isEmpty()) {
            body.add(DialogBody.plainMessage(plugin.text("gui.dialog.empty", viewer), 300));
        }
        for (int i = 0; i < entries.size(); i++) {
            EconomyCacheManager.Entry e = entries.get(i);
            int rank = (page - 1) * EconomyCacheManager.PAGE_SIZE + i + 1;
            Component line = plugin.text("gui.dialog.entry-line", GuiRouter.entryResolver(cache, rank, e));
            body.add(DialogBody.item(cache.head(e.uuid(), e.name()))
                    .description(DialogBody.plainMessage(line, 240))
                    .showDecorations(false)
                    .showTooltip(false)
                    .width(16)
                    .height(16)
                    .build());
        }

        // ---- footer buttons
        int width = Math.max(40, plugin.getConfig().getInt("gui.dialog.button-width", 120));
        List<ActionButton> buttons = new ArrayList<>();

        if (page > 1) {
            int target = page - 1;
            buttons.add(ActionButton.create(
                    plugin.text("gui.dialog.buttons.previous", viewer), null, width,
                    action(player, () -> {
                        router.click(player);
                        open(player, target);
                    })));
        }

        buttons.add(ActionButton.create(
                plugin.text("gui.dialog.buttons.rank", viewer),
                plugin.text("gui.dialog.buttons.rank-tooltip", viewer),
                width,
                action(player, () -> router.handleRankClick(player, st.rank(), page))));

        if (page < pages) {
            int target = page + 1;
            buttons.add(ActionButton.create(
                    plugin.text("gui.dialog.buttons.next", viewer), null, width,
                    action(player, () -> {
                        router.click(player);
                        open(player, target);
                    })));
        }

        ActionButton exit = ActionButton.create(
                plugin.text("gui.dialog.buttons.close", viewer), null, 150, null);

        Component title = plugin.text("gui.dialog.title", viewer);
        int columns = buttons.size();

        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(title)
                        .body(body)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(buttons, exit, columns)));

        player.showDialog(dialog);
    }

    /** Custom click that always runs our code on the main thread, and only for online players. */
    private DialogAction action(Player player, Runnable task) {
        return DialogAction.customClick(
                (response, audience) -> plugin.sync(() -> {
                    if (player.isOnline()) task.run();
                }),
                ClickCallback.Options.builder().build());
    }
}
