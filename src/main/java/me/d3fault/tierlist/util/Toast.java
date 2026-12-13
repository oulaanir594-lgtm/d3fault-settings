package me.d3fault.tierlist.util;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.tier.Tier;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;

import java.util.Locale;

/** Shows a toast through a temporary hidden advancement. Only loaded on 1.12+. */
final class Toast {
    private final TierPlugin plugin;

    Toast(TierPlugin plugin) { this.plugin = plugin; }

    @SuppressWarnings("deprecation")
    void show(Player player, Tier tier) {
        NamespacedKey key = new NamespacedKey(plugin, "tier_" + tier.name().toLowerCase(Locale.ROOT));
        Advancement advancement = Bukkit.getAdvancement(key);
        if (advancement == null) {
            String iconKey = Compat.atLeast(1, 20, 5) ? "id" : "item";
            String json = "{\"criteria\":{\"c\":{\"trigger\":\"minecraft:impossible\"}},\"display\":{"
                    + "\"icon\":{\"" + iconKey + "\":\"minecraft:diamond_sword\"},"
                    + "\"title\":{\"text\":" + Text.json("Tier " + tier.name() + " reached") + "},"
                    + "\"description\":{\"text\":\"\"},\"frame\":\"challenge\","
                    + "\"show_toast\":true,\"announce_to_chat\":false,\"hidden\":true}}";
            advancement = Bukkit.getUnsafe().loadAdvancement(key, json);
        }
        if (advancement == null) return;
        Advancement shown = advancement;
        AdvancementProgress progress = player.getAdvancementProgress(shown);
        progress.awardCriteria("c");
        Bukkit.getScheduler().runTaskLater(plugin,
                () -> player.getAdvancementProgress(shown).revokeCriteria("c"), 40L);
    }
}
