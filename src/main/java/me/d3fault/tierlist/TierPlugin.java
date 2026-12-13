package me.d3fault.tierlist;

import me.d3fault.tierlist.command.TierListCommand;
import me.d3fault.tierlist.command.TierTestCommand;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.DataManager;
import me.d3fault.tierlist.data.YamlStorage;
import me.d3fault.tierlist.duel.DuelListener;
import me.d3fault.tierlist.duel.DuelManager;
import me.d3fault.tierlist.hologram.HologramManager;
import me.d3fault.tierlist.hook.PapiExpansion;
import me.d3fault.tierlist.menu.MenuService;
import me.d3fault.tierlist.rank.RankingService;
import me.d3fault.tierlist.tier.TierService;
import me.d3fault.tierlist.util.Notifier;
import me.d3fault.tierlist.util.ProgressDisplay;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class TierPlugin extends JavaPlugin {
    private volatile Settings settings;
    private DataManager data;
    private RankingService rankings;
    private TierService tiers;
    private DuelManager duels;
    private MenuService menus;
    private HologramManager holograms;
    private ProgressDisplay progress;
    private me.d3fault.tierlist.util.NameTags nameTags;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = new Settings(getConfig());
        data = new DataManager(this, new YamlStorage(new File(getDataFolder(), "players.yml"), getLogger()));
        data.load();
        rankings = new RankingService(this);
        rankings.rebuildNow();
        progress = new ProgressDisplay(this);
        getServer().getPluginManager().registerEvents(progress, this);
        tiers = new TierService(this, new Notifier(this));
        duels = new DuelManager(this);
        menus = new MenuService(this);
        holograms = new HologramManager(this);

        nameTags = new me.d3fault.tierlist.util.NameTags(this);
        getServer().getPluginManager().registerEvents(nameTags, this);
        register("tierlist", new TierListCommand(this));
        register("stats", new me.d3fault.tierlist.command.StatsCommand(this));
        register("tiertest", new TierTestCommand(this));
        register("draw", new me.d3fault.tierlist.command.DrawCommand(this));
        getServer().getPluginManager().registerEvents(new DuelListener(this), this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(holograms, this);
        startTasks();
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new PapiExpansion(this).register();
        }
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void startTasks() {
        long refresh = settings.refreshSeconds * 20L;
        long save = settings.saveSeconds * 20L;
        getServer().getScheduler().runTaskTimerAsynchronously(this, rankings::rebuildNow, refresh, refresh);
        getServer().getScheduler().runTaskTimerAsynchronously(this, data::save, save, save);
        getServer().getScheduler().runTaskTimer(this, duels::tick, 20L, 20L);
        long note = Math.max(2, getConfig().getInt("queue-song.ticks-per-note"));
        getServer().getScheduler().runTaskTimer(this, new me.d3fault.tierlist.duel.QueueSong(this), note, note);
        getServer().getScheduler().runTaskTimer(this, nameTags::update, 20L, 60L);
        getServer().getScheduler().runTaskTimer(this, holograms::update, 40L, 100L);
        long gui = settings.guiRefreshSeconds * 20L;
        getServer().getScheduler().runTaskTimer(this, menus::refreshOpen, gui, gui);
    }

    public void reload() {
        reloadConfig();
        settings = new Settings(getConfig());
        menus.closeAll();
        progress.shutdown();
        getServer().getScheduler().cancelTasks(this);
        rankings.resetQueue();
        duels.cancelAll();
        startTasks();
        holograms.removeEntities();
        rankings.rebuildAsync();
    }

    @Override
    public void onDisable() {
        if (menus != null) menus.closeAll();
        if (progress != null) progress.shutdown();
        if (duels != null) duels.cancelAll();
        if (holograms != null) holograms.removeEntities();
        if (data != null) data.save();
    }

    public Settings settings() { return settings; }
    public DataManager data() { return data; }
    public RankingService rankings() { return rankings; }
    public TierService tiers() { return tiers; }
    public DuelManager duels() { return duels; }
    public MenuService menus() { return menus; }
    public HologramManager holograms() { return holograms; }
    public ProgressDisplay progress() { return progress; }
}
