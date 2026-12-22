package fr.florianpal.fauction.managers.commandmanagers;

import fr.florianpal.fauction.FAuctionTestBase;
import fr.florianpal.fauction.enums.CurrencyType;
import fr.florianpal.fauction.enums.SQLType;
import fr.florianpal.fauction.managers.VaultIntegrationManager;
import fr.florianpal.fauction.objects.Auction;
import fr.florianpal.fauction.objects.Bid;
import fr.florianpal.fauction.queries.CurrencyPendingQueries;
import fr.florianpal.fauction.utils.SerializationUtil;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.InOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.longThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The money held in escrow by the bids : a bidder is debited the moment their bid is accepted, so
 * every path that ends or rewinds a bid must either hand that money to the seller or give it back,
 * never both and never neither.
 */
class BidEscrowTest extends FAuctionTestBase {

    private Economy economy;

    private ExpireCommandManager expireCommandManager;

    @BeforeEach
    void setUpEconomy() {
        economy = mock(Economy.class);
        VaultIntegrationManager vault = mock(VaultIntegrationManager.class);
        when(vault.getEconomy()).thenReturn(economy);
        when(plugin.getVaultIntegrationManager()).thenReturn(vault);
        when(globalConfig.getCurrencyType()).thenReturn(CurrencyType.VAULT);
        when(economy.depositPlayer(any(OfflinePlayer.class), anyDouble()))
                .thenAnswer(invocation -> new EconomyResponse(invocation.getArgument(1), 0, EconomyResponse.ResponseType.SUCCESS, null));

        expireCommandManager = mock(ExpireCommandManager.class);
        when(expireCommandManager.addExpire(any())).thenReturn(true);
        when(plugin.getExpireCommandManager()).thenReturn(expireCommandManager);
    }

    private Bid withBidder(int id) {
        return bid(id, SELLER, 100.0, 250.0, BUYER, "Buyer", namedItem(Material.DIAMOND_SWORD, 1, "Excalibur"));
    }

    private Bid ended(int id) {
        long now = System.currentTimeMillis();
        return new Bid(id, SELLER, "Seller", SerializationUtil.serialize(namedItem(Material.DIAMOND, 1, "Gem")), 100.0, 100.0, null, null, now - 120_000L, now - 1_000L);
    }

    private OfflinePlayer is(UUID uuid) {
        return argThat(player -> player != null && uuid.equals(player.getUniqueId()));
    }

    private CurrencyPendingQueries pendingQueries(CurrencyType currencyType) {
        CurrencyPendingQueries pending = mock(CurrencyPendingQueries.class);
        when(pending.addCurrencyPending(any(), any(), anyDouble())).thenReturn(true);
        when(plugin.getCurrencyPendingQueries()).thenReturn(pending);
        when(globalConfig.getCurrencyType()).thenReturn(currencyType);
        return pending;
    }

    @Nested
    @DisplayName("Placing a bid")
    class Placing {

        @Test
        @DisplayName("A bid whose end date has passed takes no more bids, even before the schedule ends it")
        void endedBidTakesNoMoreBids() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(ended(1))));
            BidCommandManager manager = new BidCommandManager(plugin);

            assertFalse(manager.placeBid(1, BUYER, "Buyer", 100.0, 101.0));
            verify(bidQueries, never()).raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong());
            assertNull(manager.bidExist(1).getCurrentBidderUuid());
        }

        @Test
        @DisplayName("The database is asked to refuse a raise on a bid that has ended")
        void theDatabaseGuardsTheEndDate() {

            when(databaseConfig.getSqlType()).thenReturn(SQLType.MySQL);
            when(bidQueries.raiseBid(eq(1), eq(100.0), eq(101.0), eq(BUYER), eq("Buyer"), anyLong())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);

            long before = System.currentTimeMillis();
            assertFalse(manager.placeBid(1, BUYER, "Buyer", 100.0, 101.0));
            verify(bidQueries).raiseBid(eq(1), eq(100.0), eq(101.0), eq(BUYER), eq("Buyer"), longThat(now -> now >= before));
        }

        @Test
        @DisplayName("An unexpected failure of the write is a refused bid, so the caller refunds the debit")
        void anUnexpectedFailureIsARefusal() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0))));
            when(bidQueries.raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong())).thenThrow(new IllegalStateException("pool closed"));
            BidCommandManager manager = new BidCommandManager(plugin);

            assertFalse(manager.placeBid(1, BUYER, "Buyer", 100.0, 101.0));
            assertNull(manager.bidExist(1).getCurrentBidderUuid());
        }
    }

    @Nested
    @DisplayName("Settling a raise")
    class Settling {

        private final UUID previous = UUID.fromString("00000000-0000-0000-0000-00000000000c");

        private BidCommandManager.Raise raise(double from, double to, UUID previousBidder) {
            return new BidCommandManager.Raise(1, BUYER, "Buyer", from, to, previousBidder, previousBidder == null ? null : "Previous");
        }

        @Test
        @DisplayName("A placed raise refunds the previous bidder, and only them")
        void placedRaiseRefundsThePreviousBidder() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0, 120.0, previous, "Previous", namedItem(Material.DIAMOND, 1, "Gem")))));
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(120.0, 121.0, previous);

            assertTrue(manager.registerRaise(raise));
            assertEquals(BidCommandManager.RaiseOutcome.PLACED, manager.completeRaise(raise));

            verify(economy).depositPlayer(is(previous), eq(120.0));
            verify(economy, times(1)).depositPlayer(any(OfflinePlayer.class), anyDouble());
        }

        @Test
        @DisplayName("A refused raise refunds the bidder, whether or not the gui is still there to react")
        void refusedRaiseRefundsTheBidder() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0))));
            when(bidQueries.raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(100.0, 101.0, null);

            manager.registerRaise(raise);
            assertEquals(BidCommandManager.RaiseOutcome.REFUSED, manager.completeRaise(raise));

            verify(economy).depositPlayer(is(BUYER), eq(101.0));
        }

        @Test
        @DisplayName("An experience refund is queued as owed, never written to the player from the database thread")
        void experienceRefundIsQueuedEvenForAnOnlineBidder() {

            // completeRaise runs off the main thread : writing to the Player there races with the
            // server, and is lost if they quit at that moment since Paper already saved them.
            CurrencyPendingQueries pending = pendingQueries(CurrencyType.EXPERIENCE);
            PlayerMock bidder = new PlayerMock(server, "Buyer", BUYER);
            server.addPlayer(bidder);
            int experienceBefore = bidder.getTotalExperience();
            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0))));
            when(bidQueries.raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(100.0, 101.0, null);

            manager.registerRaise(raise);
            assertEquals(BidCommandManager.RaiseOutcome.REFUSED, manager.completeRaise(raise));

            verify(pending).addCurrencyPending(BUYER, CurrencyType.EXPERIENCE, 101.0);
            assertEquals(experienceBefore, bidder.getTotalExperience());
        }

        @Test
        @DisplayName("An outbid bidder paid in levels is queued as owed, even while online")
        void levelRefundOfTheOutbidBidderIsQueued() {

            CurrencyPendingQueries pending = pendingQueries(CurrencyType.LEVEL);
            PlayerMock outbid = new PlayerMock(server, "Previous", previous);
            server.addPlayer(outbid);
            int levelBefore = outbid.getLevel();
            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0, 120.0, previous, "Previous", namedItem(Material.DIAMOND, 1, "Gem")))));
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(120.0, 121.0, previous);

            manager.registerRaise(raise);
            assertEquals(BidCommandManager.RaiseOutcome.PLACED, manager.completeRaise(raise));

            verify(pending).addCurrencyPending(previous, CurrencyType.LEVEL, 120.0);
            assertEquals(levelBefore, outbid.getLevel());
        }

        @Test
        @DisplayName("A Vault refund still goes straight to the economy")
        void vaultRefundIsNotQueued() {

            // Vault deposits work for offline players and from any thread, so there is no reason to
            // delay them until the next payout pass.
            CurrencyPendingQueries pending = pendingQueries(CurrencyType.VAULT);
            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0))));
            when(bidQueries.raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(100.0, 101.0, null);

            manager.registerRaise(raise);
            manager.completeRaise(raise);

            verify(economy).depositPlayer(is(BUYER), eq(101.0));
            verify(pending, never()).addCurrencyPending(any(), any(), anyDouble());
        }

        @Test
        @DisplayName("A refund that cannot be queued is reported for manual correction")
        void unqueuedRefundIsReported() {

            // The money has already left the bidder : if the row is not written, the log is the
            // only trace an admin has to give it back.
            CurrencyPendingQueries pending = pendingQueries(CurrencyType.EXPERIENCE);
            when(pending.addCurrencyPending(any(), any(), anyDouble())).thenReturn(false);
            Logger logger = mock(Logger.class);
            when(plugin.getLogger()).thenReturn(logger);
            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0))));
            when(bidQueries.raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(100.0, 101.0, null);

            manager.registerRaise(raise);
            manager.completeRaise(raise);

            verify(logger).severe(contains("manual correction required"));
        }

        @Test
        @DisplayName("A raise still in flight when the plugin stops is refunded once, and never placed afterwards")
        void raiseInFlightAtShutdownIsRefundedOnce() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(bid(1, SELLER, 100.0))));
            BidCommandManager manager = new BidCommandManager(plugin);
            BidCommandManager.Raise raise = raise(100.0, 101.0, null);
            manager.registerRaise(raise);

            manager.shutdown();
            // The chain carrying the raise runs anyway, after the shutdown.
            assertEquals(BidCommandManager.RaiseOutcome.SETTLED_AT_SHUTDOWN, manager.completeRaise(raise));

            verify(economy, times(1)).depositPlayer(is(BUYER), eq(101.0));
            verify(bidQueries, never()).raiseBid(anyInt(), anyDouble(), anyDouble(), any(), anyString(), anyLong());
        }

        @Test
        @DisplayName("A raise registered after the shutdown is handed back to its caller to refund")
        void raiseAfterShutdownIsRefusedAtOnce() {

            BidCommandManager manager = new BidCommandManager(plugin);
            manager.shutdown();

            assertFalse(manager.registerRaise(raise(100.0, 101.0, null)));
            verify(economy, never()).depositPlayer(any(OfflinePlayer.class), anyDouble());
        }

        @Test
        @DisplayName("A won bid not yet handed over when the plugin stops is put back on the market with its winner")
        void deliveryInFlightAtShutdownIsPutBack() {

            BidCommandManager manager = new BidCommandManager(plugin);
            Bid won = withBidder(1);
            manager.registerDelivery(won);

            manager.shutdown();

            assertFalse(manager.takeDelivery(won), "the hand-over must not run after the bid was put back");
            Bid restored = manager.getBids().get(0);
            assertEquals(BUYER, restored.getCurrentBidderUuid());
            assertEquals(250.0, restored.getCurrentPrice());
        }

        @Test
        @DisplayName("A hand-over that runs first keeps the bid off the market at shutdown")
        void deliveryDoneBeforeShutdownIsNotPutBack() {

            BidCommandManager manager = new BidCommandManager(plugin);
            Bid won = withBidder(1);
            manager.registerDelivery(won);

            assertTrue(manager.takeDelivery(won));
            manager.shutdown();

            assertTrue(manager.getBids().isEmpty());
        }
    }

    @Nested
    @DisplayName("Purging")
    class Purging {

        @Test
        @DisplayName("Purging the bids gives every current bidder their escrow back")
        void purgeRefundsTheBidders() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(withBidder(1), bid(2, SELLER, 50.0))));
            BidCommandManager manager = new BidCommandManager(plugin);

            manager.deleteAll();

            assertTrue(manager.getBids().isEmpty());
            verify(economy).depositPlayer(is(BUYER), eq(250.0));
            verify(economy, times(1)).depositPlayer(any(OfflinePlayer.class), anyDouble());
        }

        @Test
        @DisplayName("Purging in a shared database refunds the bidders read from it")
        void purgeRefundsTheBiddersOfASharedDatabase() {

            when(databaseConfig.getSqlType()).thenReturn(SQLType.MySQL);
            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(withBidder(1))));
            when(bidQueries.getBid(1)).thenReturn(withBidder(1));
            BidCommandManager manager = new BidCommandManager(plugin);

            manager.deleteAll();

            verify(bidQueries).deleteBid(1);
            verify(economy).depositPlayer(is(BUYER), eq(250.0));
        }
    }

    @Nested
    @DisplayName("Moderator cancel")
    class ModeratorCancel {

        @Test
        @DisplayName("The item goes back to the seller first, and only then is the bidder refunded")
        void itemFirstThenRefund() {

            BidCommandManager manager = new BidCommandManager(plugin);

            assertTrue(manager.returnToSeller(withBidder(1)));

            InOrder order = inOrder(expireCommandManager, economy);
            order.verify(expireCommandManager).addExpire(argThat((Auction auction) -> SELLER.equals(auction.getPlayerUUID())));
            order.verify(economy).depositPlayer(is(BUYER), eq(250.0));
        }

        @Test
        @DisplayName("If the item cannot reach the seller, the bidder is not refunded and keeps the lead")
        void failedReturnNeverRefunds() {

            when(expireCommandManager.addExpire(any())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);

            assertFalse(manager.returnToSeller(withBidder(1)));

            verify(economy, never()).depositPlayer(any(OfflinePlayer.class), anyDouble());
            Bid restored = manager.getBids().get(0);
            assertEquals(BUYER, restored.getCurrentBidderUuid());
            assertEquals(250.0, restored.getCurrentPrice());
        }
    }

    @Nested
    @DisplayName("Putting a bid back")
    class Restoring {

        @Test
        @DisplayName("A bidder that cannot be re-applied on the restored row is refunded, never left without money nor bid")
        void failedReapplyRefundsTheBidder() {

            when(bidQueries.updateBid(anyInt(), anyDouble(), anyDouble(), any(), anyString())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);

            manager.restore(withBidder(1));

            verify(economy).depositPlayer(is(BUYER), eq(250.0));
            Bid restored = manager.getBids().get(0);
            assertNull(restored.getCurrentBidderUuid());
            assertEquals(100.0, restored.getCurrentPrice());
        }

        @Test
        @DisplayName("A bidder that cannot be re-applied when saving at shutdown is refunded")
        void failedReapplyOnSaveRefundsTheBidder() {

            when(bidQueries.getBids()).thenReturn(new ArrayList<>(List.of(withBidder(1))));
            when(bidQueries.updateBid(anyInt(), anyDouble(), anyDouble(), any(), anyString())).thenReturn(false);
            BidCommandManager manager = new BidCommandManager(plugin);

            manager.saveAllBidInBddFromSQLiteCache();

            verify(economy).depositPlayer(is(BUYER), eq(250.0));
        }

        @Test
        @DisplayName("A successful re-apply refunds nobody")
        void successfulReapplyRefundsNobody() {

            BidCommandManager manager = new BidCommandManager(plugin);

            manager.restore(withBidder(1));

            verify(economy, never()).depositPlayer(any(OfflinePlayer.class), anyDouble());
            assertEquals(BUYER, manager.getBids().get(0).getCurrentBidderUuid());
        }

        @Test
        @DisplayName("A bid kept in the cache only, the database having refused it, can still be finalized")
        void cacheOnlyBidCanBeClaimed() {

            when(bidQueries.addBid(any(), anyString(), any(), anyDouble(), any(), any())).thenReturn(-1);
            BidCommandManager manager = new BidCommandManager(plugin);

            manager.restore(withBidder(1));
            int cacheId = manager.getBids().get(0).getId();
            assertTrue(cacheId < 0);

            Bid claimed = manager.claim(cacheId);

            assertNotNull(claimed);
            assertTrue(manager.getBids().isEmpty());
            verify(bidQueries, never()).deleteBid(cacheId);
        }
    }
}
