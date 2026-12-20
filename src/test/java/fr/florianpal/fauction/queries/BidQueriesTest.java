package fr.florianpal.fauction.queries;

import fr.florianpal.fauction.objects.Bid;
import fr.florianpal.fauction.utils.SerializationUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.sql.SQLException;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The SQL of the bids, on a real database (H2) in the compatibility modes of MySQL and PostgreSQL :
 * the guards that keep the escrow consistent are written in the statements themselves, so they are
 * only proven by running them.
 */
class BidQueriesTest {

    private static final UUID SELLER = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    private static final UUID BUYER = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    private static final long NOW = 1_700_000_000_000L;

    private TestDatabase database;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (database != null) {
            database.close();
        }
        MockBukkit.unmock();
    }

    private int insert(BidQueries queries, long endDate) {
        byte[] item = SerializationUtil.serialize(new ItemStack(Material.DIAMOND, 3));
        return queries.addBid(SELLER, "Seller", item, 100.0, new Date(NOW - 60_000L), new Date(endDate));
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("A new bid starts at its start price, with no bidder, under the id the database gave it")
    void newBidRoundTrips(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;

        int first = insert(queries, NOW + 60_000L);
        int second = insert(queries, NOW + 60_000L);

        assertTrue(first > 0);
        assertNotEquals(first, second);

        Bid bid = queries.getBid(first);
        assertEquals(100.0, bid.getStartPrice());
        assertEquals(100.0, bid.getCurrentPrice());
        assertNull(bid.getCurrentBidderUuid());
        assertNull(bid.getCurrentBidderName());
        assertEquals(NOW + 60_000L, bid.getEndDate().getTime());
        assertEquals(new ItemStack(Material.DIAMOND, 3), bid.getItemStack());
        assertEquals(2, queries.getBids().size());
        assertEquals(2, queries.getBids(SELLER).size());
        assertTrue(queries.getBids(BUYER).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("A raise based on the current price goes through, a raise based on an outdated one is refused")
    void theRaiseIsGuardedByThePrice(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;
        int id = insert(queries, NOW + 60_000L);

        assertTrue(queries.raiseBid(id, 100.0, 110.0, BUYER, "Buyer", NOW));
        // OTHER read the bid at 100, before BUYER's raise.
        assertFalse(queries.raiseBid(id, 100.0, 150.0, OTHER, "Other", NOW));

        Bid bid = queries.getBid(id);
        assertEquals(110.0, bid.getCurrentPrice());
        assertEquals(BUYER, bid.getCurrentBidderUuid());
        assertEquals("Buyer", bid.getCurrentBidderName());
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("A raise is refused from the end date on, even before the schedule closes the bid")
    void theRaiseIsGuardedByTheEndDate(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;
        int id = insert(queries, NOW);

        assertFalse(queries.raiseBid(id, 100.0, 110.0, BUYER, "Buyer", NOW), "the end date itself is already too late");
        assertFalse(queries.raiseBid(id, 100.0, 110.0, BUYER, "Buyer", NOW + 1));
        assertTrue(queries.raiseBid(id, 100.0, 110.0, BUYER, "Buyer", NOW - 1));
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("Putting back the bidder of an ended bid is not refused : it is a repair, not a raise")
    void theRepairIgnoresTheEndDate(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;
        int id = insert(queries, NOW - 60_000L);

        assertTrue(queries.updateBid(id, 100.0, 250.0, BUYER, "Buyer"));
        assertEquals(BUYER, queries.getBid(id).getCurrentBidderUuid());
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("Only the first removal of a bid succeeds, which is what lets a single finalizer win")
    void onlyTheFirstRemovalSucceeds(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;
        int id = insert(queries, NOW + 60_000L);

        assertTrue(queries.deleteBid(id));
        assertFalse(queries.deleteBid(id));
        assertNull(queries.getBid(id));
        assertFalse(queries.raiseBid(id, 100.0, 110.0, BUYER, "Buyer", NOW), "a removed bid takes no raise");
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("The transfer between Spigot and Paper reads the raw items of the bids and writes them back")
    void rawItemsRoundTripForTheTransfer(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;
        int id = insert(queries, NOW + 60_000L);

        byte[] other = SerializationUtil.serialize(new ItemStack(Material.EMERALD, 7));
        queries.updateItem(id, other);

        assertEquals(1, queries.getBidsBrut().size());
        org.junit.jupiter.api.Assertions.assertArrayEquals(other, queries.getBidsBrut().get(id));
        assertEquals(new ItemStack(Material.EMERALD, 7), queries.getBid(id).getItemStack());
    }

    @ParameterizedTest
    @EnumSource(TestDatabase.Mode.class)
    @DisplayName("Purging empties the table")
    void purgeEmptiesTheTable(TestDatabase.Mode mode) throws SQLException {
        database = TestDatabase.create(mode);
        BidQueries queries = database.bidQueries;
        insert(queries, NOW + 60_000L);
        insert(queries, NOW + 60_000L);

        queries.deleteAll();

        assertEquals(0, database.count("bids"));
    }
}
