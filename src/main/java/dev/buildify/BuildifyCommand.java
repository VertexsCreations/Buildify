package dev.buildify;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class BuildifyCommand implements CommandExecutor, TabCompleter {
    private final BuildifyPlugin plugin;
    private final Set<UUID> scanning = new HashSet<>();

    public BuildifyCommand(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);

        if (sub.equals("admin")) {
            admin(sender, args);
            return true;
        }
        if (!(sender instanceof Player p)) {
            Msg.error(sender, "Players only.");
            return true;
        }

        switch (sub) {
            case "tool" -> tool(p);
            case "sell" -> sell(p, args);
            case "shop" -> {
                if (!p.hasPermission("buildify.shop")) {
                    Msg.error(p, "You can't use the shop.");
                } else if (plugin.previews().isPreviewing(p)) {
                    Msg.error(p, "Leave the preview first.");
                } else {
                    new ShopGui(plugin, 0).open(p);
                }
            }
            case "buy" -> {
                Listing l = plugin.previews().listingOf(p);
                if (l == null) {
                    Msg.error(p, "Open a build in /buildify shop and click Buy.");
                } else if (plugin.shop().purchase(p, l)) {
                    plugin.previews().exit(p);
                }
            }
            case "exit" -> {
                if (plugin.previews().isPreviewing(p)) plugin.previews().exit(p);
                else Msg.error(p, "You are not previewing anything.");
            }
            case "cancel" -> {
                plugin.selections().clear(p.getUniqueId());
                Msg.info(p, "Selection cleared.");
            }
            case "measure" -> measure(p, args);
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender s) {
        Msg.info(s, "/buildify tool - get the selection wand");
        Msg.info(s, "/buildify sell <price> [name] - sell your selection");
        Msg.info(s, "/buildify shop - browse builds");
        Msg.info(s, "/buildify exit - leave a preview");
        Msg.info(s, "/buildify cancel - clear your selection");
        Msg.info(s, "/buildify measure start|stop|cancel|clear - measure a farm's items per hour");
    }

    private void tool(Player p) {
        if (!p.hasPermission("buildify.tool")) {
            Msg.error(p, "You can't use the tool.");
            return;
        }
        plugin.selections().clear(p.getUniqueId());
        ItemStack wand = plugin.selections().createWand();
        if (!p.getInventory().addItem(wand).isEmpty()) {
            Msg.error(p, "Your inventory is full.");
            return;
        }
        Msg.info(p, "Left click a block for corner 1, right click another for corner 2.");
    }

    private void sell(Player p, String[] args) {
        if (!p.hasPermission("buildify.sell")) {
            Msg.error(p, "You can't sell builds.");
            return;
        }
        SelectionManager.Selection sel = plugin.selections().get(p.getUniqueId());
        if (sel == null || !sel.complete()) {
            Msg.error(p, "Select an area first with /buildify tool.");
            return;
        }
        if (args.length < 2) {
            Msg.error(p, "Usage: /buildify sell <price> [name]");
            return;
        }
        double price;
        try {
            price = Double.parseDouble(args[1]);
        } catch (NumberFormatException ex) {
            Msg.error(p, "Price must be a number.");
            return;
        }
        double min = plugin.getConfig().getDouble("shop.min-price", 1);
        double max = plugin.getConfig().getDouble("shop.max-price", 100000000);
        if (Double.isNaN(price) || price < min || price > max) {
            Msg.error(p, "Price must be between " + plugin.money(min) + " and " + plugin.money(max) + ".");
            return;
        }
        String name = args.length > 2
                ? String.join(" ", Arrays.copyOfRange(args, 2, args.length))
                : "Build by " + p.getName();
        if (name.length() > 32) name = name.substring(0, 32);
        final String finalName = name;
        final Map<Material, Integer> rates = plugin.rates().take(p.getUniqueId());

        World w = Bukkit.getWorld(sel.worldId);
        if (w == null) {
            Msg.error(p, "That world is not loaded.");
            return;
        }
        int dx = sel.maxX() - sel.minX() + 1;
        int dy = sel.maxY() - sel.minY() + 1;
        int dz = sel.maxZ() - sel.minZ() + 1;
        int maxSize = plugin.getConfig().getInt("max-size", 48);
        if (dx > maxSize || dy > maxSize || dz > maxSize) {
            Msg.error(p, "Too big (max " + maxSize + " per side).");
            return;
        }
        if (!scanning.add(p.getUniqueId())) {
            Msg.error(p, "A scan is already running.");
            return;
        }

        Msg.info(p, "Scanning " + dx + "x" + dy + "x" + dz + "...");
        final double finalPrice = price;
        int perTick = plugin.getConfig().getInt("scan.blocks-per-tick", 20000);
        ScanJob job = new ScanJob(w, sel.minX(), sel.minY(), sel.minZ(), dx, dy, dz, perTick, build -> {
            String id = UUID.randomUUID().toString().substring(0, 8);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    plugin.storage().save(id, build);
                } catch (IOException ex) {
                    plugin.getLogger().warning("Could not save build " + id + ": " + ex.getMessage());
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        scanning.remove(p.getUniqueId());
                        Msg.error(p, "Could not save the build. Check the console.");
                    });
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Listing l = new Listing(id, finalName, p.getUniqueId(), p.getName(), finalPrice,
                            build.sx, build.sy, build.sz, System.currentTimeMillis(), rates);
                    plugin.shop().add(l);
                    plugin.selections().clear(p.getUniqueId());
                    scanning.remove(p.getUniqueId());
                    Msg.ok(p, "\"" + finalName + "\" is now for sale at " + plugin.money(finalPrice)
                            + " (" + build.materials().size() + " material types)"
                            + (rates.isEmpty() ? "" : " with farm rates") + ".");
                });
            });
        });
        job.start(plugin);
    }

    private void measure(Player p, String[] args) {
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (action) {
            case "start" -> plugin.rates().start(p);
            case "stop" -> plugin.rates().stop(p);
            case "cancel" -> plugin.rates().cancel(p);
            case "clear" -> plugin.rates().clear(p);
            default -> Msg.info(p, "/buildify measure start (look at the farm's output container), stop, cancel, clear");
        }
    }

    private void admin(CommandSender s, String[] args) {
        if (!s.hasPermission("buildify.admin")) {
            Msg.error(s, "No permission.");
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            Msg.ok(s, "Config reloaded.");
        } else if (args.length >= 3 && args[1].equalsIgnoreCase("remove")) {
            if (plugin.shop().get(args[2]) == null) {
                Msg.error(s, "No listing with that id.");
            } else {
                plugin.shop().remove(args[2]);
                Msg.ok(s, "Listing removed. Blueprints already sold still work.");
            }
        } else {
            Msg.info(s, "/buildify admin reload | remove <id>");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String o : List.of("tool", "sell", "shop", "buy", "exit", "cancel", "measure", "admin")) {
                if (o.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(o);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("measure")) {
            for (String o : List.of("start", "stop", "cancel", "clear")) {
                if (o.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(o);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("admin") && sender.hasPermission("buildify.admin")) {
            for (String o : List.of("reload", "remove")) {
                if (o.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(o);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("remove")
                && sender.hasPermission("buildify.admin")) {
            for (Listing l : plugin.shop().all()) {
                if (l.id().startsWith(args[2])) out.add(l.id());
            }
        }
        return out;
    }
}
