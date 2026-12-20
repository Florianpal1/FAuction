package fr.florianpal.fauction.utils;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.enums.CurrencyType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Levels and experience points are whole numbers while the prices are not : the debit and the
 * payment must round the same way, or a debit followed by its refund (a bid outbid) loses a unit.
 */
class CurrencyUtilTest {

    private ServerMock server;

    private FAuction plugin;

    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = mock(FAuction.class);
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    @DisplayName("A level debit refunded gives the very same level back")
    void levelEscrowRoundTrips() {
        player.setLevel(10);

        assertTrue(CurrencyUtil.getCurrency(plugin, player, CurrencyType.LEVEL, 2.5));
        assertTrue(CurrencyUtil.giveCurrency(plugin, player, CurrencyType.LEVEL, 2.5));

        assertEquals(10, player.getLevel());
    }

    @Test
    @DisplayName("An experience debit refunded gives the very same experience back")
    void experienceEscrowRoundTrips() {
        player.setTotalExperience(100);

        assertTrue(CurrencyUtil.getCurrency(plugin, player, CurrencyType.EXPERIENCE, 10.5));
        assertTrue(CurrencyUtil.giveCurrency(plugin, player, CurrencyType.EXPERIENCE, 10.5));

        assertEquals(100, player.getTotalExperience());
    }

    @Test
    @DisplayName("A fractional price is charged as the next whole level, and checked as such")
    void fractionalPriceIsAWholeLevel() {
        player.setLevel(2);

        assertFalse(CurrencyUtil.haveCurrency(plugin, player, CurrencyType.LEVEL, 2.5), "2 levels do not pay 2.5");

        player.setLevel(3);
        assertTrue(CurrencyUtil.haveCurrency(plugin, player, CurrencyType.LEVEL, 2.5));
        assertTrue(CurrencyUtil.getCurrency(plugin, player, CurrencyType.LEVEL, 2.5));
        assertEquals(0, player.getLevel());
    }
}
