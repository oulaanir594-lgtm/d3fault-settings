package dev.baltop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class BaltopPlugin extends JavaPlugin {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Economy economy;
    private EconomyCacheManager cache;
    private ClientVersionDetector detector;
    private GuiRouter router;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // Economy providers may register right after us, so wait one tick.
        getServer().getScheduler().runTask(this, this::start);
    }

    private void start() {
        RegisteredServiceProvider<Economy> rsp =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().severe("No Vault economy provider found. Install Vault and an economy plugin. Disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        economy = rsp.getProvider();

        cache = new EconomyCacheManager(this, economy);
        detector = new ClientVersionDetector(this);
        router = new GuiRouter(this, cache, detector);

        BaltopCommand baltop = new BaltopCommand(this, cache, router);
        BalCommand bal = new BalCommand(this, cache, economy);

        PluginCommand baltopCmd = getCommand("baltop");
        if (baltopCmd != null) {
            baltopCmd.setExecutor(baltop);
            baltopCmd.setTabCompleter(baltop);
        }
        PluginCommand balCmd = getCommand("bal");
        if (balCmd != null) {
            balCmd.setExecutor(bal);
            balCmd.setTabCompleter(bal);
        }

        getServer().getPluginManager().registerEvents(new GuiListener(router), this);
        cache.start();

        getLogger().info("Economy provider: " + economy.getName()
                + " | Dialog API: " + detector.isDialogApiAvailable()
                + " | ViaVersion: " + detector.hasVia()
                + " | Floodgate: " + detector.hasFloodgate());
    }

    @Override
    public void onDisable() {
        if (cache != null) cache.stop();
    }

    public void reload() {
        reloadConfig();
        if (cache != null) {
            cache.reloadSettings();
            cache.restartTask();
            cache.refreshAsync(null, true);
        }
    }

    public boolean isReady() {
        return cache != null && router != null;
    }

    public Economy economy() {
        return economy;
    }

    // ------------------------------------------------------------ messaging

    public static TagResolver ph(String key, String value) {
        return Placeholder.unparsed(key, value);
    }

    public Component parse(String template, TagResolver... resolvers) {
        return MM.deserialize(template == null ? "" : template, resolvers);
    }

    /** Message from "messages.<key>" with the prefix. */
    public Component msg(String key, TagResolver... resolvers) {
        String prefix = getConfig().getString("messages.prefix", "");
        String body = getConfig().getString("messages." + key, "<red>Missing message: " + key);
        return parse(prefix + body, resolvers);
    }

    /** Raw string from any config path, no prefix. */
    public Component text(String path, TagResolver... resolvers) {
        return parse(getConfig().getString(path, ""), resolvers);
    }

    public List<Component> lines(String path, TagResolver... resolvers) {
        return getConfig().getStringList(path).stream().map(s -> parse(s, resolvers)).toList();
    }

    public void send(CommandSender to, String key, TagResolver... resolvers) {
        to.sendMessage(msg(key, resolvers));
    }

    public void sendLines(CommandSender to, String path, TagResolver... resolvers) {
        for (Component c : lines(path, resolvers)) to.sendMessage(c);
    }

    public void sync(Runnable runnable) {
        if (isEnabled()) getServer().getScheduler().runTask(this, runnable);
    }
}
