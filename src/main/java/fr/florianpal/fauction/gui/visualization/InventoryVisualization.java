package fr.florianpal.fauction.gui.visualization;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.enums.Gui;
import fr.florianpal.fauction.gui.subGui.AuctionConfirmGui;
import fr.florianpal.fauction.gui.subGui.AuctionsGui;
import fr.florianpal.fauction.gui.subGui.BidConfirmGui;
import fr.florianpal.fauction.gui.subGui.BidsGui;
import fr.florianpal.fauction.objects.Auction;
import fr.florianpal.fauction.objects.Bid;
import org.bukkit.Bukkit;
import org.bukkit.block.Barrel;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public class InventoryVisualization implements InventoryHolder {

    private final FAuction plugin;

    private Inventory inventory;

    private final Player player;

    private final Gui gui;

    private final Auction auction;

    private final Bid bid;

    private boolean isClosed = false;

    public InventoryVisualization(FAuction plugin, Player player, ShulkerBox shulkerBox, Gui gui, Auction auction) {
        this.player = player;
        this.plugin = plugin;
        this.gui = gui;
        this.auction = auction;
        this.bid = null;
        createInventory(shulkerBox.getInventory(), InventoryType.SHULKER_BOX);
    }

    public InventoryVisualization(FAuction plugin, Player player, Barrel barrel, Gui gui, Auction auction) {
        this.player = player;
        this.plugin = plugin;
        this.gui = gui;
        this.auction = auction;
        this.bid = null;
        createInventory(barrel.getInventory(), InventoryType.BARREL);
    }

    public InventoryVisualization(FAuction plugin, Player player, ShulkerBox shulkerBox, Gui gui, Bid bid) {
        this.player = player;
        this.plugin = plugin;
        this.gui = gui;
        this.auction = null;
        this.bid = bid;
        createInventory(shulkerBox.getInventory(), InventoryType.SHULKER_BOX);
    }

    public InventoryVisualization(FAuction plugin, Player player, Barrel barrel, Gui gui, Bid bid) {
        this.player = player;
        this.plugin = plugin;
        this.gui = gui;
        this.auction = null;
        this.bid = bid;
        createInventory(barrel.getInventory(), InventoryType.BARREL);
    }

    private void createInventory(Inventory oldInventory, InventoryType inventoryType) {

        inventory = Bukkit.createInventory(this, inventoryType);
        inventory.setContents(oldInventory.getContents());
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void open() {
        player.openInventory(inventory);
    }

    /**
     * Reopens the menu the preview was opened from. Not while the plugin is disabling : the menus
     * are being closed on purpose then, and no task can be scheduled any more.
     */
    public void onInventoryClose() {

        if (isClosed || !plugin.isEnabled()) {
            return;
        }
        isClosed = true;

        if (Gui.AUCTION.equals(gui)) {
            FAuction.newChain(player).asyncFirst(() -> plugin.getAuctionCommandManager().getAuctions()).syncLast(auctions -> {
                AuctionsGui auctionsGui = new AuctionsGui(plugin, player, auctions, 1, null, null);
                auctionsGui.initialize();
            }).execute();
        } else if (Gui.CONFIRM.equals(gui)) {
            FAuction.newChain(player).sync(() -> {
                AuctionConfirmGui auctionConfirmGui = new AuctionConfirmGui(plugin, player, 1, auction);
                auctionConfirmGui.initialize();
            }).execute();
        } else if (Gui.BID.equals(gui)) {
            FAuction.newChain(player).asyncFirst(() -> plugin.getBidCommandManager().getBids()).syncLast(bids -> {
                BidsGui bidsGui = new BidsGui(plugin, player, bids, 1, null, null);
                bidsGui.initialize();
            }).execute();
        } else if (Gui.BID_CONFIRM.equals(gui)) {
            FAuction.newChain(player).sync(() -> {
                BidConfirmGui bidConfirmGui = new BidConfirmGui(plugin, player, 1, bid);
                bidConfirmGui.initialize();
            }).execute();
        }
    }
}
