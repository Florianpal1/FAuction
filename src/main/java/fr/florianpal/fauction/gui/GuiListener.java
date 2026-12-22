package fr.florianpal.fauction.gui;

import fr.florianpal.fauction.gui.visualization.InventoryVisualization;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * The only listener of the menus, registered once for the lifetime of the plugin : each event is
 * handed to the menu that holds the inventory. Menus are built on every open, page, category or
 * sort change ; registering each of them would keep every menu ever opened reachable, and called on
 * every inventory event of the server, since nothing could tell when one is no longer needed.
 *
 * <p>Holders are read with {@code getHolder(false)} : a block inventory (a chest a player opens)
 * would otherwise be snapshotted on every click of the server, only to find out it is not a menu.
 */
public final class GuiListener implements Listener {

    /**
     * Cancelled before the menu even looks at it : a menu only displays items, so no click may move
     * one, including a click from someone the menu was not opened for (an admin viewing another
     * player's open inventory), which the menu itself ignores.
     */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder(false) instanceof AbstractGui gui) {
            event.setCancelled(true);
            gui.onInventoryClick(event);
        }
    }

    /**
     * Drag-and-drop would otherwise place an item from the player's own inventory into an empty or
     * decorative slot of the menu, where it is silently lost when the menu closes.
     */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof AbstractGui) {
            event.setCancelled(true);
        }
    }

    /**
     * LOWEST : a preview is read-only, so it is cancelled before any other plugin gets to act on it.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onVisualizationClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder(false) instanceof InventoryVisualization) {
            event.setCancelled(true);
        }
    }

    /**
     * LOWEST : a preview is read-only, so it is cancelled before any other plugin gets to act on it.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onVisualizationDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof InventoryVisualization) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onVisualizationClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof InventoryVisualization visualization) {
            visualization.onInventoryClose();
        }
    }

    /**
     * Closes the menus and previews still open : once this listener is unregistered, nothing
     * cancels their clicks any more, and the items they display could be taken out.
     */
    public static void closeOpenMenus(Iterable<? extends Player> players) {
        for (Player player : players) {
            Inventory top = player.getOpenInventory().getTopInventory();
            InventoryHolder holder = top.getHolder(false);
            if (holder instanceof AbstractGui || holder instanceof InventoryVisualization) {
                player.closeInventory();
            }
        }
    }
}
