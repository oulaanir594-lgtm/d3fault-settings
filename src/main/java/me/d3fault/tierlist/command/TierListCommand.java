package me.d3fault.tierlist.command;

import me.d3fault.tierlist.TierPlugin;
import me.d3fault.tierlist.config.Settings;
import me.d3fault.tierlist.data.PlayerData;
import me.d3fault.tierlist.rank.SortType;
import me.d3fault.tierlist.tier.Tier;
import me.d3fault.tierlist.util.Compat;
import me.d3fault.tierlist.util.Text;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class TierListCommand implements TabExecutor {
    private static final String ADMIN = "d3faulttierlist.admin";
    private static final List<String> ADMIN_COMMANDS =
            Arrays.asList("set", "give", "setkills", "addkills", "reset", "forceend", "reload", "hologram");
    private final TierPlugin plugin;
    /** When each player last heard the horn. */
    private final java.util.Map<java.util.UUID, Long> lastHorn = new java.util.concurrent.ConcurrentHashMap<>();

    public TierListCommand(TierPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean admin = ADMIN_COMMANDS.contains(sub);
        if (!sender.hasPermission(admin ? ADMIN : "d3faulttierlist.use")) {
            send(sender, "no-permission");
            return true;
        }
        switch (sub) {
            case "":
            case "list":
                hornSound(sender);
                main(sender);
                break;
            case "menu":
                if (args.length > 1) menu(sender, args[1], page(args, 2));
                else main(sender);
                break;
            case "soon":
                line(sender, plugin.settings().name + " &7Coming soon!");
                break;
            case "guide":
                if (sender instanceof Player) {
                    plugin.menus().guide((Player) sender, args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "");
                } else help(sender);
                break;
            case "lb":
            case "leaderboards": menu(sender, args.length > 1 ? args[1] : "tier", page(args, 2)); break;
            case "refresh":
                if (sender instanceof Player) plugin.menus().refresh((Player) sender);
                else {
                    plugin.rankings().rebuildNow();
                    send(sender, "refreshed");
                }
                break;
            case "stats": stats(sender, args); break;
            case "help": help(sender); break;
            case "compare": compare(sender, args); break;
            case "setkills":
            case "addkills": editKills(sender, args, sub.equals("addkills")); break;
            case "reset": reset(sender, args); break;
            case "give": give(sender, args); break;
            case "forceend": forceEnd(sender, args); break;
            case "tiers":
                if (sender instanceof Player) plugin.menus().guide((Player) sender, "basics");
                else send(sender, "players-only");
                break;
            case "check": check(sender, args); break;
            case "top": top(sender, args); break;
            case "set": set(sender, args); break;
            case "reload":
                plugin.sched().global(() -> {
                    plugin.reload();
                    send(sender, "reloaded");
                });
                break;
            case "hologram": hologram(sender, args); break;
            default: help(sender);
        }
        return true;
    }

    private void hornSound(CommandSender sender) {
        if (!(sender instanceof Player)) return;
        long now = System.currentTimeMillis();
        long cooldown = plugin.getConfig().getInt("sounds.horn-cooldown-seconds") * 1000L;
        Long last = lastHorn.get(((Player) sender).getUniqueId());
        if (last != null && now - last < cooldown) return;
        if (lastHorn.size() > 256) lastHorn.values().removeIf(time -> now - time >= cooldown);
        lastHorn.put(((Player) sender).getUniqueId(), now);
        String modern = plugin.getConfig().getString("sounds.horn.modern");
        // Goat horns exist from 1.19.
        if (modern != null && modern.contains("goat_horn") && !Compat.atLeast(1, 19, 0)) {
            modern = "entity.player.levelup";
        }
        Compat.sound((Player) sender, modern, plugin.getConfig().getString("sounds.horn.legacy"));
    }

    private void main(CommandSender sender) {
        if (sender instanceof Player) plugin.menus().main((Player) sender);
        else help(sender);
    }

    private void line(CommandSender sender, String text) {
        sender.sendMessage(Text.color(text));
    }

    private void help(CommandSender sender) {
        line(sender, plugin.settings().name + " &fcommands &7(/tierlist, /tier, /tl)");
        line(sender, "&e/tier list &7- main menu");
        line(sender, "&e/tier leaderboards [sort|tier|all] [page] &7- top 10 list");
        line(sender, "&e/tier refresh &7- rebuild the leaderboards now");
        line(sender, "&e/tier stats [player] &7or &e/stats &7- player stats");
        line(sender, "&e/tier tiers &7- tier requirements");
        line(sender, "&e/tier top [sort|tier] [page] &7- chat leaderboard");
        line(sender, "&e/tier check [player] &7- quick summary");
        line(sender, "&e/tier compare <player> [player] &7- side by side");
        line(sender, "&e/tiertest [join|leave|forfeit|draw|status]");
        if (!sender.hasPermission(ADMIN)) return;
        line(sender, "&c/tier set <player> <tier|none>");
        line(sender, "&c/tier give <player> <tier|kit|badge>");
        line(sender, "&c/tier setkills|addkills <player> <amount>");
        line(sender, "&c/tier reset <player> confirm");
        line(sender, "&c/tier forceend <player>");
        line(sender, "&c/tier hologram create <name> <type> | remove <name> | list");
        line(sender, "&c/tier reload");
    }

    private void stats(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            check(sender, args);
            return;
        }
        PlayerData data = args.length > 1 ? lookup(args[1]) : plugin.data().get((Player) sender);
        if (data == null) send(sender, "unknown-player");
        else plugin.menus().stats((Player) sender, data);
    }

    private void compare(CommandSender sender, String[] args) {
        PlayerData first = null;
        PlayerData second = null;
        if (args.length > 2) {
            first = lookup(args[1]);
            second = lookup(args[2]);
        } else if (args.length == 2 && sender instanceof Player) {
            first = plugin.data().get((Player) sender);
            second = lookup(args[1]);
        }
        if (first == null || second == null) {
            line(sender, "&cUsage: /tier compare <player> [player] (both must be known)");
            return;
        }
        Settings s = plugin.settings();
        line(sender, "&b" + first.name() + " &7vs &b" + second.name());
        line(sender, "&7Tier: " + s.colored(first.tier()) + " &7| " + s.colored(second.tier()));
        line(sender, "&7Kills: &f" + first.kills() + " &7| &f" + second.kills());
        line(sender, "&7Wins: &f" + first.wins() + " &7| &f" + second.wins());
        line(sender, "&7Losses: &f" + first.losses() + " &7| &f" + second.losses());
        line(sender, "&7Ratio: &f" + plugin.rankings().value(first, SortType.RATIO)
                + " &7| &f" + plugin.rankings().value(second, SortType.RATIO));
    }

    /** give <player> <tier>: award a tier. kit: duel kit. badge: named item showing their tier. */
    private void give(CommandSender sender, String[] args) {
        if (args.length != 3) {
            line(sender, "&cUsage: /tier give <player> <tier|kit|badge>");
            return;
        }
        if (Tier.parse(args[2]) != null) {
            set(sender, args);
            return;
        }
        Player target = plugin.getServer().getPlayerExact(args[1]);
        if (target == null) {
            line(sender, "&cThat player must be online.");
        } else if (args[2].equalsIgnoreCase("kit")) {
            plugin.sched().entity(target, () -> {
                boolean given = plugin.duels().giveKit(target);
                line(sender, given ? "&aKit given." : "&cTheir inventory must be empty and they cannot be in a duel.");
            });
        } else if (args[2].equalsIgnoreCase("badge")) {
            plugin.sched().entity(target, () -> {
                Settings s = plugin.settings();
                PlayerData data = plugin.data().get(target);
                boolean fits = target.getInventory().addItem(Compat.item(s.icon(data.tier()), s.model(data.tier()),
                        s.colored(data.tier()) + Text.color(" &7Badge"), Text.color("&7Owner: &f" + target.getName()),
                        Text.color("&7Points: &f" + s.points(data.tier())))).isEmpty();
                line(sender, fits ? "&aBadge given." : "&cTheir inventory is full.");
            });
        } else {
            line(sender, "&cUsage: /tier give <player> <tier|kit|badge>");
        }
    }

    private void editKills(CommandSender sender, String[] args, boolean add) {
        if (args.length != 3 || !args[2].matches("\\d{1,6}")) {
            line(sender, "&cUsage: /tier " + args[0] + " <player> <amount>");
            return;
        }
        PlayerData data = lookup(args[1]);
        if (data == null) {
            send(sender, "unknown-player");
            return;
        }
        int amount = Integer.parseInt(args[2]) + (add ? data.kills() : 0);
        plugin.tiers().setKills(data, plugin.getServer().getPlayer(data.id()), amount);
        line(sender, "&a" + data.name() + " now has " + data.kills() + " kills.");
    }

    private void reset(CommandSender sender, String[] args) {
        if (args.length != 3 || !args[2].equalsIgnoreCase("confirm")) {
            line(sender, "&cThis erases tier and stats. Use: /tier reset <player> confirm");
            return;
        }
        PlayerData data = lookup(args[1]);
        if (data == null) {
            send(sender, "unknown-player");
            return;
        }
        plugin.tiers().reset(data);
        line(sender, "&eReset " + data.name() + ".");
    }

    private void forceEnd(CommandSender sender, String[] args) {
        Player target = args.length == 2 ? plugin.getServer().getPlayerExact(args[1]) : null;
        boolean ended = target != null && plugin.duels().forceEnd(target);
        line(sender, ended ? "&eDuel cancelled." : "&cUsage: /tier forceend <player in a duel>");
    }

    private void send(CommandSender sender, String key, Object... pairs) {
        sender.sendMessage(plugin.settings().prefixed(key, pairs));
    }

    private static int page(String[] args, int index) {
        return args.length > index && args[index].matches("\\d{1,6}") ? Integer.parseInt(args[index]) : 1;
    }

    private void menu(CommandSender sender, String what, int page) {
        if (!(sender instanceof Player)) {
            send(sender, "players-only");
            return;
        }
        Tier tier = Tier.parse(what);
        SortType sort = SortType.parse(what);
        plugin.menus().leaderboard((Player) sender, sort == null ? SortType.TIER : sort, tier, page);
    }

    private PlayerData lookup(String name) {
        Player online = plugin.getServer().getPlayerExact(name);
        return online != null ? plugin.data().get(online) : plugin.data().find(name);
    }

    private void check(CommandSender sender, String[] args) {
        PlayerData data = args.length > 1 ? lookup(args[1])
                : sender instanceof Player ? plugin.data().get((Player) sender) : null;
        if (data == null) {
            send(sender, "unknown-player");
            return;
        }
        Settings s = plugin.settings();
        Tier next = Tier.after(data.tier());
        String nextText = next == null ? "-" : s.colored(next);
        if (next != null && s.killsMode) {
            nextText += " §7(" + Math.max(0, s.kills(next) - data.kills()) + " kills)";
        }
        int rank = plugin.rankings().rank(data.id(), SortType.TIER);
        send(sender, "check", "player", data.name(), "tier", s.colored(data.tier()),
                "rank", rank == 0 ? "-" : rank, "kills", data.kills(), "wins", data.wins(),
                "losses", data.losses(), "next", nextText);
    }

    private void top(CommandSender sender, String[] args) {
        Settings s = plugin.settings();
        String what = args.length > 1 ? args[1] : "tier";
        Tier tier = Tier.parse(what);
        SortType sort = SortType.parse(what);
        int page = 1;
        if (args.length > 1 && what.matches("\\d{1,6}")) page = Integer.parseInt(what);
        if (args.length > 2 && args[2].matches("\\d{1,6}")) page = Integer.parseInt(args[2]);
        if (sort == null) sort = SortType.TIER;
        List<PlayerData> list = tier == null ? plugin.rankings().board(sort) : plugin.rankings().tier(tier);
        if (list.isEmpty()) {
            send(sender, "top-empty");
            return;
        }
        int pages = (list.size() + 9) / 10;
        page = Math.max(1, Math.min(page, pages));
        String key = tier == null ? sort.id() : tier.name();
        sender.sendMessage(s.message("top-header", "sort", key, "page", page, "pages", pages));
        for (int i = (page - 1) * 10; i < Math.min(list.size(), page * 10); i++) {
            PlayerData p = list.get(i);
            sender.sendMessage(s.message("top-line", "position", Text.position(i + 1), "player", p.name(),
                    "tier", s.colored(p.tier()), "value", plugin.rankings().value(p, sort)));
        }
        if (!(sender instanceof Player)) return;
        List<net.md_5.bungee.api.chat.BaseComponent> buttons = new ArrayList<>();
        if (page > 1) addButton(buttons, s.message("previous") + "  ", "/tierlist top " + key + " " + (page - 1));
        if (page < pages) addButton(buttons, s.message("next"), "/tierlist top " + key + " " + (page + 1));
        if (!buttons.isEmpty()) {
            ((Player) sender).spigot().sendMessage(buttons.toArray(new net.md_5.bungee.api.chat.BaseComponent[0]));
        }
    }

    private void addButton(List<net.md_5.bungee.api.chat.BaseComponent> out, String label, String command) {
        for (net.md_5.bungee.api.chat.BaseComponent part : TextComponent.fromLegacyText(label)) {
            part.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
            out.add(part);
        }
    }

    @SuppressWarnings("deprecation")
    private void set(CommandSender sender, String[] args) {
        Tier tier = args.length > 2 ? Tier.parse(args[2]) : null;
        if (args.length < 3 || (tier == null && !args[2].equalsIgnoreCase("none"))) {
            send(sender, "usage");
            return;
        }
        PlayerData data = lookup(args[1]);
        if (data == null) {
            OfflinePlayer offline = plugin.getServer().getOfflinePlayer(args[1]);
            if (offline.hasPlayedBefore()) data = plugin.data().get(offline.getUniqueId(), args[1]);
        }
        if (data == null) {
            send(sender, "unknown-player");
            return;
        }
        plugin.tiers().set(data, plugin.getServer().getPlayer(data.id()), tier);
        send(sender, "set-done", "player", data.name(), "tier", plugin.settings().colored(tier));
    }

    private void hologram(CommandSender sender, String[] args) {
        if (args.length == 4 && args[1].equalsIgnoreCase("create")) {
            if (!(sender instanceof Player)) {
                send(sender, "players-only");
                return;
            }
            boolean ok = plugin.holograms().create(args[2], args[3], ((Player) sender).getLocation());
            send(sender, ok ? "hologram-created" : "hologram-invalid");
        } else if (args.length == 3 && args[1].equalsIgnoreCase("remove")) {
            send(sender, plugin.holograms().remove(args[2]) ? "hologram-removed" : "hologram-missing");
        } else if (args.length == 2 && args[1].equalsIgnoreCase("list")) {
            line(sender, "&7Holograms: &f" + String.join(", ", plugin.holograms().names()));
        } else {
            send(sender, "usage");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options = new ArrayList<>();
        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length == 1) {
            options.addAll(Arrays.asList("list", "guide", "leaderboards", "refresh", "stats", "tiers", "top", "check", "compare", "help"));
            if (admin) options.addAll(ADMIN_COMMANDS);
        } else if ((args.length == 2 && (sub.equals("check") || sub.equals("stats") || sub.equals("compare")
                || (admin && ADMIN_COMMANDS.contains(sub) && !sub.equals("hologram") && !sub.equals("reload"))))
                || (args.length == 3 && sub.equals("compare"))) {
            for (Player player : plugin.getServer().getOnlinePlayers()) options.add(player.getName());
        } else if (args.length == 2 && (sub.equals("top") || sub.equals("leaderboards") || sub.equals("lb"))) {
            for (SortType type : SortType.values()) options.add(type.id());
            for (Tier tier : Tier.values()) options.add(tier.name());
            options.add("all");
        } else if (args.length == 3 && admin && sub.equals("set")) {
            for (Tier tier : Tier.values()) options.add(tier.name());
            options.add("none");
        } else if (args.length == 3 && admin && sub.equals("give")) {
            options.addAll(Arrays.asList("kit", "badge"));
            for (Tier tier : Tier.values()) options.add(tier.name());
        } else if (args.length == 3 && admin && sub.equals("reset")) {
            options.add("confirm");
        } else if (args.length == 2 && admin && sub.equals("hologram")) {
            options.addAll(Arrays.asList("create", "remove", "list"));
        } else if (args.length == 3 && admin && sub.equals("hologram") && args[1].equalsIgnoreCase("remove")) {
            options.addAll(plugin.holograms().names());
        } else if (args.length == 4 && admin && sub.equals("hologram") && args[1].equalsIgnoreCase("create")) {
            for (SortType type : SortType.values()) options.add(type.id());
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(typed));
        return options;
    }
}
