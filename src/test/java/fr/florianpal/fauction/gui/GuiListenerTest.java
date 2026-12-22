package fr.florianpal.fauction.gui;

import fr.florianpal.fauction.FAuctionTestBase;
import fr.florianpal.fauction.configurations.gui.AbstractGuiConfig;
import fr.florianpal.fauction.enums.Gui;
import fr.florianpal.fauction.gui.visualization.InventoryVisualization;
import fr.florianpal.fauction.objects.Auction;
import org.bukkit.Bukkit;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Menus are short-lived : one is built for every open, page, category or sort change. They used to
 * register themselves as listeners and were never unregistered, so every menu ever opened stayed
 * reachable and received every inventory event of the server until it restarted.
 *
 * <p>Inventories and events are Mockito mocks : MockBukkit does not implement
 * {@code Inventory#getHolder(boolean)}, which the listener relies on.
 */
class GuiListenerTest extends FAuctionTestBase {

    private PlayerMock player;

    private GuiListener listener;

    @BeforeEach
    void setUpMenus() {
        // The old code registered menus under whatever plugin came first : give it one, so the test
        // fails on the leak itself rather than on an empty plugin list.
        MockBukkit.createMockPlugin();
        when(globalConfig.getDecimalFormat()).thenReturn("0.00");
        when(globalConfig.getDateFormat()).thenReturn("dd/MM/yyyy");
        player = server.addPlayer();
        listener = new GuiListener();
    }

    @Test
    @DisplayName("Building menus registers no listener, however many are opened")
    void buildingMenusRegistersNoListener() {

        int clickListeners = InventoryClickEvent.getHandlerList().getRegisteredListeners().length;
        int dragListeners = InventoryDragEvent.getHandlerList().getRegisteredListeners().length;

        for (int i = 0; i < 10; i++) {
            new RecordingGui();
        }

        assertEquals(clickListeners, InventoryClickEvent.getHandlerList().getRegisteredListeners().length);
        assertEquals(dragListeners, InventoryDragEvent.getHandlerList().getRegisteredListeners().length);
    }

    @Test
    @DisplayName("Registered once, the listener hooks menus at NORMAL and previews at LOWEST")
    void registersEachHandlerOnceAtItsPriority() {

        // The tests below call the handlers directly : this one catches a lost @EventHandler, or a
        // preview no longer cancelled before the other plugins see the click.
        Plugin owner = MockBukkit.createMockPlugin("FAuctionOwner");
        server.getPluginManager().registerEvents(listener, owner);

        assertEquals(List.of(EventPriority.LOWEST, EventPriority.NORMAL), priorities(InventoryClickEvent.getHandlerList(), owner));
        assertEquals(List.of(EventPriority.LOWEST, EventPriority.NORMAL), priorities(InventoryDragEvent.getHandlerList(), owner));
        assertEquals(List.of(EventPriority.LOWEST), priorities(InventoryCloseEvent.getHandlerList(), owner));
    }

    @Test
    @DisplayName("A click reaches the menu holding the inventory, and only that one")
    void clickReachesTheMenuHoldingTheInventory() {

        RecordingGui shown = new RecordingGui();
        RecordingGui other = new RecordingGui();
        InventoryClickEvent click = clickIn(shown.getInventory(), player);

        listener.onInventoryClick(click);

        assertEquals(List.of(click), shown.clicks);
        assertTrue(other.clicks.isEmpty());
        verify(click).setCancelled(true);
    }

    @Test
    @DisplayName("A click from someone else looking at a menu is cancelled too")
    void clickOfAnotherViewerIsCancelled() {

        // The menus ignore clicks that are not their player's : without this, an admin viewing a
        // player's open menu could take the displayed items out of it.
        RecordingGui shown = new RecordingGui();
        InventoryClickEvent click = clickIn(shown.getInventory(), server.addPlayer());

        listener.onInventoryClick(click);

        verify(click).setCancelled(true);
    }

    @Test
    @DisplayName("A click in an inventory FAuction does not own is left alone")
    void clickInAForeignInventoryIsIgnored() {

        InventoryClickEvent click = clickIn(heldBy(mock(InventoryHolder.class)), player);

        listener.onInventoryClick(click);
        listener.onVisualizationClick(click);

        verify(click, never()).setCancelled(anyBoolean());
    }

    @Test
    @DisplayName("The holder is looked up without a snapshot, as a chest opened by a player would be copied otherwise")
    void holderIsReadWithoutSnapshot() {

        Inventory chest = heldBy(mock(InventoryHolder.class));

        listener.onInventoryClick(clickIn(chest, player));

        verify(chest, never()).getHolder();
        verify(chest, never()).getHolder(true);
    }

    @Test
    @DisplayName("A drag in a menu is cancelled, so no item can be dropped into it and lost")
    void dragInAMenuIsCancelled() {

        InventoryDragEvent drag = dragIn(new RecordingGui().getInventory());

        listener.onInventoryDrag(drag);

        verify(drag).setCancelled(true);
    }

    @Test
    @DisplayName("The content of a previewed shulker box can be neither taken nor filled")
    void visualizationIsReadOnly() {

        Inventory shown = heldBy(visualization());

        InventoryClickEvent click = clickIn(shown, player);
        listener.onVisualizationClick(click);
        InventoryDragEvent drag = dragIn(shown);
        listener.onVisualizationDrag(drag);

        verify(click).setCancelled(true);
        verify(drag).setCancelled(true);
    }

    @Test
    @DisplayName("Closing a preview hands it back to the preview, which reopens the menu it came from")
    void closingAPreviewReachesIt() {

        InventoryVisualization visualization = spy(visualization());
        Inventory shown = heldBy(visualization);
        InventoryCloseEvent close = mock(InventoryCloseEvent.class);
        when(close.getInventory()).thenReturn(shown);

        listener.onVisualizationClose(close);

        verify(visualization).onInventoryClose();
    }

    @Test
    @DisplayName("A preview closed while the plugin is disabling reopens no menu")
    void previewClosedWhileDisablingReopensNothing() {

        // The menus are closed on purpose at disable, and no task can be scheduled any more : the
        // reopen would start a chain, which fails here since no plugin instance runs in the tests.
        when(plugin.isEnabled()).thenReturn(false);
        InventoryVisualization visualization = new InventoryVisualization(plugin, player, shulkerBox(), Gui.AUCTION, (Auction) null);

        assertDoesNotThrow(visualization::onInventoryClose);
    }

    @Test
    @DisplayName("Disabling closes the menus and previews still open, and nothing else")
    void openMenusAreClosedOnDisable() {

        // Once the listener is gone with the plugin, nothing cancels the clicks of a menu left open.
        Player inMenu = viewing(heldBy(new RecordingGui()));
        Player inPreview = viewing(heldBy(visualization()));
        Player inChest = viewing(heldBy(mock(InventoryHolder.class)));

        GuiListener.closeOpenMenus(List.of(inMenu, inPreview, inChest));

        verify(inMenu).closeInventory();
        verify(inPreview).closeInventory();
        verify(inChest, never()).closeInventory();
    }

    private InventoryVisualization visualization() {
        return new InventoryVisualization(plugin, player, shulkerBox(), null, (Auction) null);
    }

    private static ShulkerBox shulkerBox() {
        ShulkerBox shulkerBox = mock(ShulkerBox.class);
        when(shulkerBox.getInventory()).thenReturn(Bukkit.createInventory(null, InventoryType.SHULKER_BOX));
        return shulkerBox;
    }

    private static List<EventPriority> priorities(HandlerList handlers, Plugin owner) {
        return Arrays.stream(handlers.getRegisteredListeners())
                .filter(registered -> registered.getPlugin() == owner)
                .map(RegisteredListener::getPriority)
                .sorted()
                .toList();
    }

    private static Inventory heldBy(InventoryHolder holder) {
        Inventory inventory = mock(Inventory.class);
        when(inventory.getHolder(false)).thenReturn(holder);
        return inventory;
    }

    private static Player viewing(Inventory top) {
        Player viewer = mock(Player.class);
        InventoryView view = mock(InventoryView.class);
        when(view.getTopInventory()).thenReturn(top);
        when(viewer.getOpenInventory()).thenReturn(view);
        return viewer;
    }

    private static InventoryClickEvent clickIn(Inventory inventory, Player clicker) {
        InventoryClickEvent click = mock(InventoryClickEvent.class);
        when(click.getInventory()).thenReturn(inventory);
        when(click.getWhoClicked()).thenReturn(clicker);
        return click;
    }

    private InventoryDragEvent dragIn(Inventory inventory) {
        InventoryDragEvent drag = mock(InventoryDragEvent.class);
        when(drag.getInventory()).thenReturn(inventory);
        when(drag.getWhoClicked()).thenReturn(player);
        return drag;
    }

    /**
     * The smallest menu there is : it only records the clicks it is handed.
     */
    private class RecordingGui extends AbstractGui {

        private final List<InventoryClickEvent> clicks = new ArrayList<>();

        RecordingGui() {
            super(GuiListenerTest.this.plugin, GuiListenerTest.this.player, 1, mock(AbstractGuiConfig.class));
            inv = heldBy(this);
        }

        @Override
        public void onInventoryClick(InventoryClickEvent e) {
            clicks.add(e);
        }
    }
}
