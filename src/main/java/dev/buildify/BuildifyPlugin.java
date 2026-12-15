package dev.buildify;

import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Locale;

public final class BuildifyPlugin extends JavaPlugin {
    private BuildStorage storage;
    private ShopManager shop;
    private BlueprintManager blueprints;
    private SelectionManager selections;
    private PasteManager pastes;
    private PreviewManager previews;
    private RateManager rates;
    private OutlineManager outlines;
    private EconomyHook economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getDataFolder().mkdirs();

        storage = new BuildStorage(new File(getDataFolder(), "builds"), getLogger());
        shop = new ShopManager(this);
        blueprints = new BlueprintManager(this);
        outlines = new OutlineManager(this);
        selections = new SelectionManager(this);
        pastes = new PasteManager(this);
        previews = new PreviewManager(this);
        rates = new RateManager(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new GuiListener(), this);
        pm.registerEvents(outlines, this);
        pm.registerEvents(new WandListener(this), this);
        pm.registerEvents(new BlueprintListener(this), this);
        pm.registerEvents(new PreviewListener(this), this);
        pm.registerEvents(new RateListener(this), this);

        BuildifyCommand cmd = new BuildifyCommand(this);
        PluginCommand pc = getCommand("buildify");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        selections.startTask();
        pastes.startTask();
        previews.startTasks();
        blueprints.startTask();

        if (pm.getPlugin("Vault") == null) {
            getLogger().warning("Vault not found: buying will not work until Vault and an economy plugin are installed.");
        }
        getLogger().info("Buildify enabled.");
    }

    @Override
    public void onDisable() {
        if (outlines != null) outlines.removeAll();
        if (previews != null) previews.shutdown();
        if (pastes != null) pastes.finishAll();
        if (rates != null) rates.cancelAll();
        if (blueprints != null) blueprints.saveNow();
        if (shop != null) shop.save();
    }

    public NamespacedKey key(String name) {
        return new NamespacedKey(this, name);
    }

    /** Looked up lazily: economy plugins can register after Buildify loads. */
    public EconomyHook economy() {
        if (economy == null && getServer().getPluginManager().getPlugin("Vault") != null) {
            try {
                economy = VaultEconomy.create();
            } catch (Throwable t) {
                return null;
            }
        }
        return economy;
    }

    public String money(double amount) {
        EconomyHook eco = economy();
        return eco != null ? eco.format(amount) : String.format(Locale.US, "%.2f", amount);
    }

    public BuildStorage storage() { return storage; }
    public ShopManager shop() { return shop; }
    public BlueprintManager blueprints() { return blueprints; }
    public SelectionManager selections() { return selections; }
    public PasteManager pastes() { return pastes; }
    public PreviewManager previews() { return previews; }
    public RateManager rates() { return rates; }
    public OutlineManager outlines() { return outlines; }
}
