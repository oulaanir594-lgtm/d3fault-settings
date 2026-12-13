package me.d3fault.tierlist.menu;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shows a dialog through Paper's own Dialog API, so it works on Folia and Canvas (no console command).
 * MenuService still describes dialogs as the vanilla dialog JSON; this class turns that JSON into API objects.
 */
final class NativeDialogs {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private NativeDialogs() { }

    /** Must run on the player's thread. Returns false if the dialog could not be built or shown. */
    static boolean show(Player player, String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List<DialogBody> body = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("body")) {
            DialogBody built = body(element.getAsJsonObject());
            if (built != null) body.add(built);
        }

        List<ActionButton> actions = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("actions")) {
            actions.add(button(element.getAsJsonObject()));
        }
        if (actions.isEmpty()) return false;

        ActionButton exit = null;
        if (root.has("exit_action")) exit = button(root.getAsJsonObject("exit_action"));
        int columns = root.has("columns") ? root.get("columns").getAsInt() : 1;

        Component title = component(root.get("title"));
        DialogBase base = DialogBase.builder(title).body(body).canCloseWithEscape(true).build();
        DialogType type = DialogType.multiAction(actions, exit, columns);
        Dialog dialog = Dialog.create(factory -> factory.empty().base(base).type(type));
        player.showDialog(dialog);
        return true;
    }

    private static DialogBody body(JsonObject o) {
        String type = o.get("type").getAsString();
        if (type.endsWith("plain_message")) {
            int width = o.has("width") ? o.get("width").getAsInt() : 200;
            return DialogBody.plainMessage(component(o.get("contents")), width);
        }
        if (type.endsWith("item")) {
            JsonObject item = o.getAsJsonObject("item");
            Material material = Material.matchMaterial(item.get("id").getAsString());
            ItemStack stack = new ItemStack(material == null ? Material.PAPER : material);
            int model = model(item);
            if (model > 0) {
                ItemMeta meta = stack.getItemMeta();
                if (meta != null) {
                    CustomModelDataComponent data = meta.getCustomModelDataComponent();
                    data.setFloats(List.of((float) model));
                    meta.setCustomModelDataComponent(data);
                    stack.setItemMeta(meta);
                }
            }
            var builder = DialogBody.item(stack);
            if (o.has("description")) {
                JsonElement contents = o.getAsJsonObject("description").get("contents");
                builder = builder.description(DialogBody.plainMessage(component(contents)));
            }
            return builder.build();
        }
        return null;
    }

    private static int model(JsonObject item) {
        try {
            JsonArray floats = item.getAsJsonObject("components")
                    .getAsJsonObject("minecraft:custom_model_data").getAsJsonArray("floats");
            return (int) floats.get(0).getAsFloat();
        } catch (Exception e) {
            return 0;
        }
    }

    private static ActionButton button(JsonObject o) {
        int width = o.has("width") ? o.get("width").getAsInt() : 150;
        DialogAction action = null;
        if (o.has("action")) {
            String command = o.getAsJsonObject("action").get("command").getAsString();
            if (command.startsWith("/")) command = command.substring(1);
            action = DialogAction.staticAction(ClickEvent.runCommand(command));
        }
        return ActionButton.create(component(o.get("label")), null, width, action);
    }

    /** Text with section-sign colour codes, or a component object whose extras may include a player head. */
    private static Component component(JsonElement e) {
        if (e == null || e.isJsonNull()) return Component.empty();
        if (e.isJsonPrimitive()) return LEGACY.deserialize(e.getAsString());
        JsonObject o = e.getAsJsonObject();
        if (o.has("object")) {
            try {
                return GsonComponentSerializer.gson().deserialize(o.toString());
            } catch (Exception ex) {
                return Component.empty();
            }
        }
        Component result = o.has("text") ? LEGACY.deserialize(o.get("text").getAsString()) : Component.empty();
        if (o.has("extra")) {
            for (JsonElement extra : o.getAsJsonArray("extra")) result = result.append(component(extra));
        }
        return result;
    }
}
