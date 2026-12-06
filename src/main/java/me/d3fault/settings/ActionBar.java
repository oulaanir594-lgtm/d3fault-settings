package me.d3fault.settings;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

/** Kept apart so servers without action bar support never load these classes. */
final class ActionBar {
    private ActionBar() { }

    static void send(Player player, String text) {
        try {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
        } catch (Throwable ignored) {
            // Very old servers have no action bar.
        }
    }
}
