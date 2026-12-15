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
import org.bukkit.inventory.PlayerInventory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class BuildifyCommand implements CommandExecutor, TabCompleter {
    /** Permission needed for each sub-command (admin has its own nodes). */
    private static final Map<String, String> SUB_PERMS = Map.of(
            "tool", "buildify.tool",
            "sell", "buildify.sell",
            "shop", "buildify.shop",
            "buy", "buildify.buy",
            "exit", "buildify.use",
            "cancel", "buildify.use",
            "icon", "buildify.edit.own",
            "category", "buildify.edit.own",
            "measure", "buildify.measure");

    private final BuildifyPlugin plugin;
    private final Set<UUID> scanning = new HashSet<>();

    public BuildifyCommand(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("buildify.use")) {
            Msg.error(sender, "You don't have permission to use Buildify.");
            return true;
        }
        if (args.length == 0) {
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String needed = SUB_PERMS.get(sub);
        if (needed != null && !sender.hasPermission(needed)) {
            Msg.error(sender, "You don't have permission to do that (" + needed + ").");
            return true;
        }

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
            case "icon" -> icon(p, args);
            case "category" -> category(p, args);
            case "shop" -> {
                if (!p.hasPermission("buildify.shop")) {
                    Msg.error(p, "You can't use the shop.");
                } else if (plugin.previews().isPreviewing(p)) {
                    Msg.error(p, "Leave the preview first.");
                } else {
                    new CategoryGui(plugin).open(p);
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
                plugin.selections().removeWands(p);
                Msg.info(p, "Selection cleared and wand removed.");
            }
            case "measure" -> measure(p, args);
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender s) {
        Msg.info(s, "/buildify tool - get the selection wand");
        Msg.info(s, "/buildify sell <price> <category> [name] - sell your selection (the item in your hand becomes the icon)");
        Msg.info(s, "/buildify shop - browse builds by category");
        Msg.info(s, "/buildify icon <id> - use the item in your hand as your build's icon");
        Msg.info(s, "/buildify category <id> <category> - move your build to another category");
        Msg.info(s, "/buildify measure start|stop|cancel|clear - measure a farm's items per hour");
        Msg.info(s, "/buildify exit - leave a preview");
        Msg.info(s, "/buildify cancel - clear your selection and remove the wand");
    }

    private void tool(Player p) {
        if (!p.hasPermission("buildify.tool")) {
            Msg.error(p, "You can't use the tool.");
            return;
        }
        if (plugin.selections().hasWand(p)) {
            Msg.error(p, "You already have the wand. (/buildify cancel removes it.)");
            return;
        }
        // The wand can't be moved afterwards, so it must land in the hotbar.
        PlayerInventory inv = p.getInventory();
        int slot = inv.getHeldItemSlot();
        ItemStack held = inv.getItem(slot);
        if (held != null && !held.getType().isAir()) {
            slot = -1;
            for (int i = 0; i < 9; i++) {
                ItemStack it = inv.getItem(i);
                if (it == null || it.getType().isAir()) {
                    slot = i;
                    break;
                }
            }
        }
        if (slot < 0) {
            Msg.error(p, "Free a hotbar slot first. The wand can't be moved once you have it.");
            return;
        }
        plugin.selections().clear(p.getUniqueId());
        inv.setItem(slot, plugin.selections().createWand());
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
        if (args.length < 3) {
            Msg.error(p, "Usage: /buildify sell <price> <category> [name]");
            Msg.info(p, "Categories: " + String.join(", ", Categories.keys(plugin)));
            Msg.info(p, "Tip: hold an item in your hand to use it as the build's icon.");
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
        String category = Categories.match(plugin, args[2]);
        if (category == null) {
            Msg.error(p, "Unknown category. Choose one of: " + String.join(", ", Categories.keys(plugin)));
            return;
        }
        String name = args.length > 3
                ? String.join(" ", Arrays.copyOfRange(args, 3, args.length))
                : "Build by " + p.getName();
        if (name.length() > 32) name = name.substring(0, 32);
        final String finalName = name;
        final String finalCategory = category;
        final Map<Material, Integer> rates = plugin.rates().take(p.getUniqueId());
        Material held = p.getInventory().getItemInMainHand().getType();
        final Material icon = held.isAir() ? Categories.icon(plugin, category) : held;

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
                            build.sx, build.sy, build.sz, System.currentTimeMillis(), rates, icon, finalCategory);
                    plugin.shop().add(l);
                    plugin.selections().clear(p.getUniqueId());
                    scanning.remove(p.getUniqueId());
                    Msg.ok(p, "\"" + finalName + "\" is now for sale in " + Categories.display(finalCategory)
                            + " at " + plugin.money(finalPrice) + " (" + build.materials().size() + " material types)"
                            + (rates.isEmpty() ? "" : " with farm rates") + ". ID: " + id);
                });
            });
        });
        job.start(plugin);
    }

    private Listing editable(Player p, String id) {
        Listing l = plugin.shop().get(id);
        if (l == null) {
            Msg.error(p, "No listing with that id.");
            return null;
        }
        if (!l.seller().equals(p.getUniqueId()) && !p.hasPermission("buildify.edit.others")) {
            Msg.error(p, "That isn't your listing.");
            return null;
        }
        return l;
    }

    private void icon(Player p, String[] args) {
        if (args.length < 2) {
            Msg.error(p, "Usage: /buildify icon <id>  (hold the item you want as the icon)");
            return;
        }
        Listing l = editable(p, args[1]);
        if (l == null) return;
        Material held = p.getInventory().getItemInMainHand().getType();
        if (held.isAir()) {
            Msg.error(p, "Hold the item you want as the icon.");
            return;
        }
        plugin.shop().update(l.withIcon(held));
        Msg.ok(p, "Icon changed to " + Msg.pretty(held) + ".");
    }

    private void category(Player p, String[] args) {
        if (args.length < 3) {
            Msg.error(p, "Usage: /buildify category <id> <category>");
            Msg.info(p, "Categories: " + String.join(", ", Categories.keys(plugin)));
            return;
        }
        Listing l = editable(p, args[1]);
        if (l == null) return;
        String category = Categories.match(plugin, args[2]);
        if (category == null) {
            Msg.error(p, "Unknown category. Choose one of: " + String.join(", ", Categories.keys(plugin)));
            return;
        }
        plugin.shop().update(l.withCategory(category));
        Msg.ok(p, "Moved to " + Categories.display(category) + ".");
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
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("reload")) {
            if (!s.hasPermission("buildify.admin.reload")) {
                Msg.error(s, "You don't have permission to do that (buildify.admin.reload).");
                return;
            }
            plugin.reloadConfig();
            Msg.ok(s, "Config reloaded.");
        } else if (action.equals("remove") && args.length >= 3) {
            if (!s.hasPermission("buildify.admin.remove")) {
                Msg.error(s, "You don't have permission to do that (buildify.admin.remove).");
                return;
            }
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
        boolean canReload = sender.hasPermission("buildify.admin.reload");
        boolean canRemove = sender.hasPermission("buildify.admin.remove");
        if (args.length == 1) {
            List<String> allowed = new ArrayList<>();
            for (String o : List.of("tool", "sell", "shop", "buy", "exit", "cancel", "icon",
                    "category", "measure", "admin")) {
                String need = SUB_PERMS.get(o);
                boolean ok = o.equals("admin") ? (canReload || canRemove) : sender.hasPermission(need);
                if (ok) allowed.add(o);
            }
            addMatches(out, args[0], allowed);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("measure")) {
            addMatches(out, args[1], List.of("start", "stop", "cancel", "clear"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("admin")) {
            List<String> allowed = new ArrayList<>();
            if (canReload) allowed.add("reload");
            if (canRemove) allowed.add("remove");
            addMatches(out, args[1], allowed);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("remove")
                && canRemove) {
            for (Listing l : plugin.shop().all()) {
                if (l.id().startsWith(args[2])) out.add(l.id());
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("sell")) {
            addMatches(out, args[2], Categories.keys(plugin));
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("icon") || args[0].equalsIgnoreCase("category"))
                && sender instanceof Player p) {
            for (Listing l : plugin.shop().all()) {
                if ((l.seller().equals(p.getUniqueId()) || p.hasPermission("buildify.edit.others"))
                        && l.id().startsWith(args[1])) {
                    out.add(l.id());
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("category")) {
            addMatches(out, args[2], Categories.keys(plugin));
        }
        return out;
    }

    private static void addMatches(List<String> out, String typed, List<String> options) {
        for (String o : options) {
            if (o.startsWith(typed.toLowerCase(Locale.ROOT))) out.add(o);
        }
    }
}
