package fr.florianpal.fauction.schedules;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.events.BidWonEvent;
import fr.florianpal.fauction.objects.Auction;
import fr.florianpal.fauction.objects.Bid;
import fr.florianpal.fauction.utils.CurrencyUtil;
import fr.florianpal.fauction.utils.FormatUtil;
import fr.florianpal.fauction.utils.MessageUtil;
import fr.florianpal.fauction.utils.SerializationUtil;
import fr.florianpal.fauction.languages.MessageKeys;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Calendar;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BidSchedule implements Runnable {

    private final FAuction plugin;

    private List<Bid> bids = new ArrayList<>();

    /**
     * The decimalFormat of config.yml, so the prices of the messages read like everywhere else.
     */
    private final DecimalFormat df;

    public BidSchedule(FAuction plugin) {
        this.plugin = plugin;
        this.df = new DecimalFormat(plugin.getConfigurationManager().getGlobalConfig().getDecimalFormat());
        this.df.setDecimalFormatSymbols(DecimalFormatSymbols.getInstance(Locale.ENGLISH));
    }

    @Override
    public void run() {
        FAuction.newChain().asyncFirst(() -> plugin.getBidCommandManager().getBids()).syncLast(bidList -> {
            this.bids = bidList;
            Date now = Calendar.getInstance().getTime();

            for (Bid bid : this.bids) {
                if (isExpired(bid.getEndDate(), now)) {
                    // Reserve first : a bid raised in the meantime must not be dropped on the floor,
                    // and the row's last state (bidder or not) is exactly what claim() hands back.
                    Bid ended = plugin.getBidCommandManager().claim(bid.getId());
                    if (ended == null) {
                        continue;
                    }

                    if (ended.hasBidder()) {
                        finalizeWithWinner(ended);
                    } else {
                        finalizeWithoutWinner(ended);
                    }
                }
            }
        }).execute();
    }

    /**
     * The winner already paid at bid time (escrow). The item is handed over (or parked in the
     * expired items if the winner is offline) BEFORE the seller is paid : delivery is the step that
     * can fail (a database write, if the winner is offline), and restore() puts the bid back with its
     * end date unchanged, which makes the very next tick retry the exact same finalization. Paying
     * the seller only once delivery is confirmed means that retry can never pay them twice.
     */
    private void finalizeWithWinner(Bid bid) {

        Player onlineWinner = Bukkit.getPlayer(bid.getCurrentBidderUuid());

        if (onlineWinner == null) {
            if (parkForWinner(bid)) {
                completeSale(bid);
            }
            return;
        }

        // The winner's inventory belongs to the winner's region under Folia, not to the global one
        // this schedule runs on : the hand-over goes through a chain bound to the winner. If they
        // leave before it runs, the item is parked in their expired items instead.
        // Registered until the hand-over runs : a plugin disabled meanwhile puts the bid back on the
        // market (see BidCommandManager#shutdown) instead of losing the item and the escrow.
        plugin.getBidCommandManager().registerDelivery(bid);

        FAuction.newChain(onlineWinner).asyncFirst(() -> bid).syncLast(won -> {
            if (!plugin.getBidCommandManager().takeDelivery(won)) {
                return;
            }
            if (onlineWinner.getInventory().firstEmpty() == -1) {
                onlineWinner.getWorld().dropItem(onlineWinner.getLocation(), won.getItemStack());
            } else {
                onlineWinner.getInventory().addItem(won.getItemStack());
            }
            completeSale(won);
        }, won -> {
            if (!plugin.getBidCommandManager().takeDelivery(won)) {
                return;
            }
            if (parkForWinner(won)) {
                completeSale(won);
            }
        }).execute();
    }

    /**
     * Parks the item of a won bid in the winner's expired items. On failure the bid is put back on
     * the market, its end date unchanged, so the next tick retries the very same finalization.
     */
    private boolean parkForWinner(Bid bid) {
        if (plugin.getExpireCommandManager().addExpire(new Auction(0, bid.getCurrentBidderUuid(), bid.getCurrentBidderName(), bid.getCurrentPrice(), SerializationUtil.serialize(bid.getItemStack()), bid.getEndDate().getTime()))) {
            return true;
        }
        plugin.getLogger().severe("Item of the bid won by " + bid.getCurrentBidderName() + " could not be moved to the expired items ; bid put back on the market instead of being lost, seller not paid yet.");
        plugin.getBidCommandManager().restore(bid);
        return false;
    }

    /**
     * Runs once the item is confirmed delivered (or parked) : pays the seller, records the sale and
     * notifies both sides.
     */
    private void completeSale(Bid bid) {

        OfflinePlayer seller = Bukkit.getOfflinePlayer(bid.getSellerUuid());
        OfflinePlayer winner = Bukkit.getOfflinePlayer(bid.getCurrentBidderUuid());

        if (!CurrencyUtil.giveCurrency(plugin, seller, plugin.getConfigurationManager().getGlobalConfig().getCurrencyType(), bid.getCurrentPrice())) {
            // The item is already gone at this point (delivered or parked for the winner) ; there is
            // no transaction spanning both tables, so this failure is reported for manual correction
            // instead of being retried (retrying would only repeat the same delivery, not the payment).
            plugin.getLogger().severe("Payment of " + bid.getSellerName() + " failed for the bid on item " + FormatUtil.titleItemFormat(bid.getItemStack()) + " (winner " + bid.getCurrentBidderName() + " already received the item) ; manual correction required.");
        }

        plugin.getBidHistoricCommandManager().addBidHistoric(bid, bid.getCurrentBidderUuid(), bid.getCurrentBidderName());

        if (seller.isOnline()) {
            MessageUtil.sendMessage(plugin, seller.getPlayer(), MessageKeys.BID_SOLD, "{item}", FormatUtil.titleItemFormat(bid.getItemStack()), "{price}", df.format(bid.getCurrentPrice()));
        }
        if (winner.isOnline()) {
            MessageUtil.sendMessage(plugin, winner.getPlayer(), MessageKeys.BID_WON, "{item}", FormatUtil.titleItemFormat(bid.getItemStack()), "{price}", df.format(bid.getCurrentPrice()));
        }

        // completeSale() may run asynchronously (winner gone before the hand-over), where a
        // synchronous event cannot be fired.
        BidWonEvent event = new BidWonEvent(winner, bid);
        if (Bukkit.isPrimaryThread()) {
            Bukkit.getPluginManager().callEvent(event);
        } else {
            FAuction.getFoliaLib().getScheduler().runNextTick(task -> Bukkit.getPluginManager().callEvent(event));
        }
    }

    /**
     * No bid was ever placed : the item goes back to the seller through the same expired-items
     * mechanism used for a classic auction that expired unsold.
     */
    private void finalizeWithoutWinner(Bid bid) {

        Auction asExpire = new Auction(0, bid.getSellerUuid(), bid.getSellerName(), bid.getStartPrice(), SerializationUtil.serialize(bid.getItemStack()), bid.getEndDate().getTime());

        if (!plugin.getExpireCommandManager().addExpire(asExpire)) {
            plugin.getLogger().severe("Bid " + bid.getId() + " of " + bid.getSellerName() + " could not be moved to the expired items ; put back on the market instead of being lost.");
            plugin.getBidCommandManager().restore(bid);
            return;
        }

        OfflinePlayer seller = Bukkit.getOfflinePlayer(bid.getSellerUuid());
        if (seller.isOnline()) {
            MessageUtil.sendMessage(plugin, seller.getPlayer(), MessageKeys.BID_ENDED_NO_WINNER, "{item}", FormatUtil.titleItemFormat(bid.getItemStack()));
        }
    }

    /**
     * @param endDate the date the bid was set to end at (fixed at creation time, unlike a classic
     *                auction which recomputes its deadline from the global expiration delay).
     */
    static boolean isExpired(Date endDate, Date now) {
        return endDate.getTime() <= now.getTime();
    }
}
