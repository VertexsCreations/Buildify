package dev.buildify;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Only loaded when Vault is installed. */
final class VaultEconomy implements EconomyHook {
    private final Economy eco;

    private VaultEconomy(Economy eco) {
        this.eco = eco;
    }

    static VaultEconomy create() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        return rsp == null ? null : new VaultEconomy(rsp.getProvider());
    }

    @Override
    public boolean has(OfflinePlayer player, double amount) {
        return eco.has(player, amount);
    }

    @Override
    public boolean withdraw(OfflinePlayer player, double amount) {
        return eco.withdrawPlayer(player, amount).transactionSuccess();
    }

    @Override
    public void deposit(OfflinePlayer player, double amount) {
        eco.depositPlayer(player, amount);
    }

    @Override
    public String format(double amount) {
        return eco.format(amount);
    }
}
