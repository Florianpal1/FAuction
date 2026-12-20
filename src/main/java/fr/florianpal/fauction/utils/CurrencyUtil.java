package fr.florianpal.fauction.utils;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.enums.CurrencyType;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

public class CurrencyUtil {

    /**
     * The whole number of experience points or levels a price stands for. One rule for the check,
     * the debit and the payment : the debit used to round the remaining balance down (charging the
     * fraction as a whole unit) while the payment rounded the amount down (dropping it), so every
     * debit followed by a refund - the escrow of a bid outbid - destroyed up to one unit.
     */
    static int wholeUnits(double amount) {
        return (int) Math.ceil(amount);
    }

    public static boolean haveCurrency(FAuction plugin, OfflinePlayer offlinePlayer, CurrencyType currencyType, double amount) {

        switch (currencyType) {
            case VAULT -> {
                double balance = plugin.getVaultIntegrationManager().getEconomy().getBalance(offlinePlayer);
                if (balance >= amount) {
                    return true;
                }
            }
            case EXPERIENCE -> {
                if (offlinePlayer.isOnline()) {
                    Player player = offlinePlayer.getPlayer();

                    if (player == null) return false;

                    if (player.getTotalExperience() >= wholeUnits(amount)) {
                        return true;
                    }
                }
            }
            case LEVEL -> {
                if (offlinePlayer.isOnline()) {
                    Player player = offlinePlayer.getPlayer();

                    if (player == null) return false;

                    if (player.getLevel() >= wholeUnits(amount)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }


    public static boolean getCurrency(FAuction plugin, OfflinePlayer offlinePlayer, CurrencyType currencyType, double amount) {

        switch (currencyType) {
            case VAULT -> {
                EconomyResponse economyResponse5 = plugin.getVaultIntegrationManager().getEconomy().withdrawPlayer(offlinePlayer, amount);
                if (economyResponse5.transactionSuccess()) {
                    return true;
                }
            }
            case EXPERIENCE -> {
                if (offlinePlayer.isOnline()) {
                    Player player = offlinePlayer.getPlayer();

                    if (player == null) return false;

                    player.setTotalExperience(player.getTotalExperience() - wholeUnits(amount));
                    return true;
                }
            }
            case LEVEL -> {
                if (offlinePlayer.isOnline()) {
                    Player player = offlinePlayer.getPlayer();

                    if (player == null) return false;

                    player.setLevel(player.getLevel() - wholeUnits(amount));
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean giveCurrency(FAuction plugin, OfflinePlayer offlinePlayer, CurrencyType currencyType, double amount) {

        switch (currencyType) {
            case VAULT -> {
                EconomyResponse economyResponse4 = plugin.getVaultIntegrationManager().getEconomy().depositPlayer(offlinePlayer, amount);
                if (economyResponse4.transactionSuccess()) {
                    return true;
                }
            }
            case EXPERIENCE -> {
                if (offlinePlayer.isOnline()) {
                    Player player = offlinePlayer.getPlayer();

                    if (player == null) return false;

                    player.giveExp(wholeUnits(amount));
                } else {
                    plugin.getCurrencyPendingQueries().addCurrencyPending(offlinePlayer.getUniqueId(), currencyType, amount);
                }
                return true;
            }
            case LEVEL -> {
                if (offlinePlayer.isOnline()) {
                    Player player = offlinePlayer.getPlayer();

                    if (player == null) return false;

                    player.giveExpLevels(wholeUnits(amount));
                } else {
                    plugin.getCurrencyPendingQueries().addCurrencyPending(offlinePlayer.getUniqueId(), currencyType, amount);
                }
                return true;
            }
        }
        return false;
    }
}
