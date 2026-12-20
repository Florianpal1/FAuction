package fr.florianpal.fauction.managers.commandmanagers;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.enums.SQLType;
import fr.florianpal.fauction.objects.Auction;
import fr.florianpal.fauction.objects.Bid;
import fr.florianpal.fauction.queries.BidQueries;
import fr.florianpal.fauction.utils.CurrencyUtil;
import fr.florianpal.fauction.utils.SerializationUtil;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

public class BidCommandManager {

    private final FAuction plugin;

    private final BidQueries bidQueries;

    @Getter
    private Map<UUID, List<Bid>> cache = new HashMap<>();

    private final List<Bid> sqliteCache;

    private final SQLType sqlType;

    // Only used to give a cache-only row (one the database refused, see restore()) an id that can
    // never collide with a real, database-assigned one, which are always positive.
    private int fallbackId = -1;

    public BidCommandManager(FAuction plugin) {
        this.plugin = plugin;
        this.bidQueries = plugin.getBidQueries();
        this.sqliteCache = new CopyOnWriteArrayList<>(bidQueries.getBids());
        this.sqlType = plugin.getConfigurationManager().getDatabase().getSqlType();
        updateCache();
    }

    public List<Bid> getBids() {
        if (SQLType.SQLite.equals(sqlType)) {
            return sqliteCache;
        }
        return bidQueries.getBids();
    }

    public List<Bid> getBids(UUID sellerUuid) {
        if (SQLType.SQLite.equals(sqlType)) {
            return sqliteCache.stream().filter(b -> b.getSellerUuid().equals(sellerUuid)).collect(Collectors.toList());
        }
        return bidQueries.getBids(sellerUuid);
    }

    /**
     * @return true if the bid has been saved, the item can stay out of the seller's inventory.
     */
    public synchronized boolean addBid(Player seller, ItemStack item, double startPrice, Date endDate) {
        byte[] serializedItem = SerializationUtil.serialize(item);
        Date startDate = Calendar.getInstance().getTime();

        // Same rule as AuctionCommandManager#addAuction : the cache is only advanced once the write
        // is confirmed, using the id the database itself assigned.
        int id = bidQueries.addBid(seller.getUniqueId(), seller.getName(), serializedItem, startPrice, startDate, endDate);
        if (id < 0) {
            return false;
        }

        if (SQLType.SQLite.equals(sqlType)) {
            sqliteCache.add(new Bid(id, seller.getUniqueId(), seller.getName(), serializedItem, startPrice, startPrice, null, null, startDate.getTime(), endDate.getTime()));
        }
        return true;
    }

    /**
     * Raises a bid from previousPrice to newPrice, rejecting the write if the row was already raised
     * by someone else since the caller last read it (see BidQueries#updateBid).
     *
     * @return true if this call is the one that placed the bid.
     */
    public synchronized boolean placeBid(int id, UUID bidderUuid, String bidderName, double previousPrice, double newPrice) {
        long now = System.currentTimeMillis();

        // The end date is what the players were shown : a bid takes no more raise past it, even if
        // BidSchedule has not run yet to close it.
        if (SQLType.SQLite.equals(sqlType)) {
            Bid cached = bidExist(id);
            if (cached == null || cached.getEndDate().getTime() <= now) {
                return false;
            }
        }

        boolean updated;
        try {
            updated = bidQueries.raiseBid(id, previousPrice, newPrice, bidderUuid, bidderName, now);
        } catch (RuntimeException e) {
            // The bidder has already been debited by the caller : any failure has to read as a
            // refusal, which the caller refunds, rather than escape and skip the refund.
            plugin.getLogger().severe("Raise of bid " + id + " by " + bidderName + " failed : " + e);
            return false;
        }
        if (!updated) {
            return false;
        }

        if (SQLType.SQLite.equals(sqlType)) {
            for (Bid bid : sqliteCache) {
                if (bid.getId() == id) {
                    bid.setCurrentPrice(newPrice);
                    bid.setCurrentBidderUuid(bidderUuid);
                    bid.setCurrentBidderName(bidderName);
                    break;
                }
            }
        }
        return true;
    }

    /**
     * Writes the SQLite cache back to the database, at shutdown, after the table has been emptied.
     */
    public void saveAllBidInBddFromSQLiteCache() {
        for (Bid bid : sqliteCache) {
            byte[] serializedItem = SerializationUtil.serialize(bid.getItemStack());
            int id = bidQueries.addBid(bid.getSellerUuid(), bid.getSellerName(), serializedItem, bid.getStartPrice(), bid.getStartDate(), bid.getEndDate());

            // addBid always starts the row at startPrice with no bidder ; the current highest bid (and
            // the money already escrowed for it) must be re-applied on top, or a shutdown would erase
            // the bidder without ever refunding them.
            if (id >= 0 && bid.hasBidder()) {
                reapplyBidder(id, bid);
            }
        }
    }

    /**
     * Puts the current bidder back on a freshly inserted row. When that fails, the row resumes at its
     * start price with no bidder, so the bidder's escrow is given back to them : the alternative is a
     * bid that ends without them while their money stays taken.
     *
     * @return true if the bidder is back on the row.
     */
    private boolean reapplyBidder(int id, Bid bid) {
        if (bidQueries.updateBid(id, bid.getStartPrice(), bid.getCurrentPrice(), bid.getCurrentBidderUuid(), bid.getCurrentBidderName())) {
            return true;
        }
        plugin.getLogger().severe("The bidder " + bid.getCurrentBidderName() + " of bid " + id + " could not be put back on it ; the bid restarts at its start price and the bidder is refunded.");
        refundBidder(bid);
        return false;
    }

    /**
     * Gives the current bidder of a bid their escrow back.
     */
    void refundBidder(Bid bid) {
        if (!bid.hasBidder()) {
            return;
        }
        OfflinePlayer bidder = Bukkit.getOfflinePlayer(bid.getCurrentBidderUuid());
        if (!CurrencyUtil.giveCurrency(plugin, bidder, plugin.getConfigurationManager().getGlobalConfig().getCurrencyType(), bid.getCurrentPrice())) {
            plugin.getLogger().severe("Refund of " + bid.getCurrentBidderName() + " (" + bid.getCurrentPrice() + ") on bid " + bid.getId() + " failed ; manual correction required.");
        }
    }

    /**
     * Ends a claimed bid by sending its item back to the seller's expired items, then refunding the
     * current bidder, in that order : if the item cannot be moved, the bid is put back exactly as it
     * was, bidder included, and nobody was refunded. Refunding first would leave a bidder both
     * refunded and still winning when the bid is put back.
     *
     * @return true if the item is with the seller and the bidder refunded.
     */
    public boolean returnToSeller(Bid claimed) {
        Auction asExpire = new Auction(0, claimed.getSellerUuid(), claimed.getSellerName(), claimed.getStartPrice(), SerializationUtil.serialize(claimed.getItemStack()), claimed.getStartDate().getTime());
        if (!plugin.getExpireCommandManager().addExpire(asExpire)) {
            plugin.getLogger().severe("Bid " + claimed.getId() + " of " + claimed.getSellerName() + " could not be moved to the expired items ; put back on the market instead of being lost.");
            restore(claimed);
            return false;
        }
        refundBidder(claimed);
        return true;
    }

    /**
     * Reserves a bid and gives it back to the caller. The removal being atomic, exactly one caller
     * gets the bid whatever the number of concurrent attempts, and only that one is allowed to
     * finalize it (deliver the item, pay the seller).
     *
     * @return the reserved bid, null if someone else took it first.
     */
    public synchronized Bid claim(int id) {

        Bid bid = bidExist(id);
        if (bid == null) {
            return null;
        }
        return deleteBid(id) ? bid : null;
    }

    /**
     * @return true if this call is the one that removed the bid, from both the cache and the
     * database. The database is checked first and is the one allowed to refuse the removal.
     */
    public synchronized boolean deleteBid(int id) {
        if (SQLType.SQLite.equals(sqlType)) {
            // A cache-only bid (see restore()) has no row : the database would always refuse the
            // removal, and the bid could then never be ended nor cancelled.
            if (id < 0) {
                return removeFromCache(id);
            }
            boolean removedInDb = bidQueries.deleteBid(id);
            if (!removedInDb) {
                plugin.getLogger().severe("Bid " + id + " could not be deleted from the database ; kept on the market instead of being lost from the cache for nothing.");
                return false;
            }
            return removeFromCache(id);
        }
        return bidQueries.deleteBid(id);
    }

    /**
     * Puts back a bid removed by a claim, when the transaction could not be completed. The current
     * bidder/price are preserved so the bid resumes exactly where it left off.
     */
    public synchronized void restore(Bid bid) {
        byte[] serializedItem = SerializationUtil.serialize(bid.getItemStack());
        int id = bidQueries.addBid(bid.getSellerUuid(), bid.getSellerName(), serializedItem, bid.getStartPrice(), bid.getStartDate(), bid.getEndDate());
        boolean savedInDb = id >= 0;

        // addBid always starts the row at startPrice with no bidder ; restore the current highest
        // bid on top of the freshly inserted row so the auction resumes where it left off.
        boolean bidderKept = !bid.hasBidder() || !savedInDb || reapplyBidder(id, bid);

        if (!savedInDb) {
            String outcome = SQLType.SQLite.equals(sqlType)
                    ? "it stays visible from the cache only until the next successful save"
                    : "the item is lost, there is no cache to fall back on outside of SQLite mode";
            plugin.getLogger().severe("Restoring bid of " + bid.getSellerName() + " to the database failed ; " + outcome + ".");
        }

        if (SQLType.SQLite.equals(sqlType)) {
            int cacheId = savedInDb ? id : fallbackId--;
            if (bidderKept) {
                sqliteCache.add(new Bid(cacheId, bid.getSellerUuid(), bid.getSellerName(), serializedItem, bid.getStartPrice(), bid.getCurrentPrice(), bid.getCurrentBidderUuid(), bid.getCurrentBidderName(), bid.getStartDate().getTime(), bid.getEndDate().getTime()));
            } else {
                sqliteCache.add(new Bid(cacheId, bid.getSellerUuid(), bid.getSellerName(), serializedItem, bid.getStartPrice(), bid.getStartPrice(), null, null, bid.getStartDate().getTime(), bid.getEndDate().getTime()));
            }
        }
    }

    /**
     * Removes a single entry, so two entries sharing an id can never be dropped by the same claim.
     */
    private boolean removeFromCache(int id) {
        for (Bid bid : sqliteCache) {
            if (bid.getId() == id) {
                return sqliteCache.remove(bid);
            }
        }
        return false;
    }

    /**
     * Purges every bid. Their items are dropped, like the purge of the classic auctions, but the
     * money of the current bidders is held in escrow and is given back : each bid is claimed first,
     * so a raise landing during the purge is either refunded here or refused.
     */
    public synchronized void deleteAll() {
        for (Bid bid : new ArrayList<>(getBids())) {
            Bid claimed = claim(bid.getId());
            if (claimed != null) {
                refundBidder(claimed);
            }
        }
        if (SQLType.SQLite.equals(sqlType)) {
            sqliteCache.clear();
        }
        bidQueries.deleteAll();
    }

    public void deleteAllOnlyOnDB() {
        bidQueries.deleteAll();
    }

    public Bid bidExist(int id) {
        if (SQLType.SQLite.equals(sqlType)) {
            Optional<Bid> bid = sqliteCache.stream().filter(b -> b.getId() == id).findFirst();
            return bid.isPresent() ? bid.get() : null;
        }
        return bidQueries.getBid(id);
    }

    public void updateCache() {
        List<Bid> bids = bidQueries.getBids();

        Map<UUID, List<Bid>> tempCache = new HashMap<>();
        for (Bid bid : bids) {
            if (!tempCache.containsKey(bid.getSellerUuid())) {
                tempCache.put(bid.getSellerUuid(), new ArrayList<>());
            }
            tempCache.get(bid.getSellerUuid()).add(bid);
        }
        this.cache = tempCache;
    }
}
