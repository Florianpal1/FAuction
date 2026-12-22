package fr.florianpal.fauction.gui.subGui;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.configurations.gui.AuctionConfig;
import fr.florianpal.fauction.enums.CancelReason;
import fr.florianpal.fauction.enums.ClaimType;
import fr.florianpal.fauction.enums.Gui;
import fr.florianpal.fauction.enums.SpamAction;
import fr.florianpal.fauction.events.AuctionCancelEvent;
import fr.florianpal.fauction.gui.AbstractGuiWithAuctions;
import fr.florianpal.fauction.languages.MessageKeys;
import fr.florianpal.fauction.managers.ClaimManager;
import fr.florianpal.fauction.objects.Auction;
import fr.florianpal.fauction.objects.Category;
import fr.florianpal.fauction.objects.Sort;
import fr.florianpal.fauction.utils.CurrencyUtil;
import fr.florianpal.fauction.utils.FormatUtil;
import fr.florianpal.fauction.utils.MessageUtil;
import fr.florianpal.fauction.utils.VisualizationUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class AuctionsGui extends AbstractGuiWithAuctions {

    private final AuctionConfig auctionConfig;

    public AuctionsGui(FAuction plugin, Player player, List<Auction> auctions, int page, Category category, Sort sort) {
        super(plugin, player, page, auctions, category, sort, plugin.getConfigurationManager().getAuctionConfig());
        this.auctionConfig = plugin.getConfigurationManager().getAuctionConfig();
    }

    @Override
    protected void previousAction() {
        FAuction.newChain(player).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctions -> {
            AuctionsGui gui = new AuctionsGui(plugin, player, auctions, this.page - 1, category, sort);
            gui.initialize();
        }).execute();
    }

    @Override
    protected void nextAction() {
        FAuction.newChain(player).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctions -> {
            AuctionsGui gui = new AuctionsGui(plugin, player, auctions, this.page + 1, category, sort);
            gui.initialize();
        }).execute();
    }

    @Override
    protected void categoryAction(Category nextCategory) {
        FAuction.newChain(player).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctions -> {
            AuctionsGui gui = new AuctionsGui(plugin, player, auctions, 1, nextCategory, sort);
            gui.initialize();
        }).execute();
    }

    @Override
    protected void sortingAction(Sort nextSort) {
        FAuction.newChain(player).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctions -> {
            AuctionsGui gui = new AuctionsGui(plugin, player, auctions, 1, category, nextSort);
            gui.initialize();
        }).execute();
    }

    @Override
    public void onInventoryClick(InventoryClickEvent e) {
        if (e.getInventory() != inv || inv.getHolder() != this || player != e.getWhoClicked()) {
            return;
        }
        e.setCancelled(true);

        ItemStack clickedItem = e.getCurrentItem();
        if (clickedItem == null || clickedItem.getType() == Material.AIR) return;

        // Before guiClick : every page, category or sort change reloads the auctions from the
        // database, which must not be free to repeat.
        if (spamManager.spamTest(player, SpamAction.INTERACT)) {
            return;
        }

        if (guiClick(e)) {
            return;
        }

        for (var index : auctionConfig.getBaseBlocks().entrySet()) {
            if (index.getValue() == e.getRawSlot()) {
                int itemIndex = ((index.getKey() + 1) + (this.auctionConfig.getBaseBlocks().size() * (this.page - 1))) - 1;
                Auction auction = auctions.get(itemIndex);

                if (e.isRightClick()) {

                    int auctionId = auction.getId();
                    boolean isModCanCancel = (e.isShiftClick() && player.hasPermission("fauction.mod.cancel"));

                    // A right click on someone else auction only opens a preview, no need to reserve.
                    if (!auction.getPlayerUUID().equals(player.getUniqueId()) && !isModCanCancel) {
                        VisualizationUtils.createVizualisation(plugin, auction, player, Gui.AUCTION);
                        return;
                    }

                    // Reserved on the main thread : every other click of the same tick stops here,
                    // before being able to schedule a second chain on the same auction.
                    long auctionClaim = plugin.getClaimManager().tryClaim(ClaimType.AUCTION, auctionId);
                    if (auctionClaim == ClaimManager.NOT_CLAIMED) {
                        return;
                    }

                    FAuction.newChain(player).asyncFirst(() -> auctionCommandManager.claim(auctionId)).syncLast(a -> {

                        // The row is already gone : nothing can be handed over twice from here.
                        if (a == null) {
                            return;
                        }

                        try {

                            if (!isModCanCancel) {
                                if (player.getInventory().firstEmpty() == -1) {
                                    player.getWorld().dropItem(player.getLocation(), a.getItemStack());
                                } else {
                                    player.getInventory().addItem(a.getItemStack());
                                }
                            }

                            if (isModCanCancel) {
                                if (!plugin.getExpireCommandManager().addExpire(a)) {
                                    // The move failed halfway : put the auction back rather than
                                    // losing the item, there being no single transaction covering
                                    // both tables.
                                    plugin.getLogger().severe("Auction " + a.getId() + " of " + a.getPlayerName() + " could not be moved to the expired items by moderator " + player.getName() + " ; put back on the market instead of being lost.");
                                    auctionCommandManager.restore(a);
                                    return;
                                }
                                plugin.getLogger().info("Modo delete from ah auction : " + a.getId() + ", Item : " + a.getItemStack().getItemMeta().getDisplayName() + " of " + a.getPlayerName() + ", by" + player.getName());
                                Bukkit.getPluginManager().callEvent(new AuctionCancelEvent(player, a, CancelReason.MODERATOR));
                            } else {
                                plugin.getLogger().info("Player delete from ah auction : " + a.getId() + ", Item : " + a.getItemStack().getItemMeta().getDisplayName() + " of " + a.getPlayerName() + ", by" + player.getName());
                                Bukkit.getPluginManager().callEvent(new AuctionCancelEvent(player, a, CancelReason.PLAYER));
                            }
                            auctions.remove(auction);

                            MessageUtil.sendMessage(plugin, player, MessageKeys.REMOVE_AUCTION_SUCCESS, "{item}", FormatUtil.titleItemFormat(a.getItemStack()));
                        } catch (Exception exception) {
                            plugin.getLogger().severe(exception.toString());
                        }

                        player.closeInventory();

                        FAuction.newChain(player).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctionsNew -> {
                            AuctionsGui gui = new AuctionsGui(plugin, player, auctionsNew, 1, category, sort);
                            gui.initialize();
                        }).execute();
                    }, a -> {
                        // The player left before the item could be handed over : the row is already
                        // gone, so put it back rather than destroying the item.
                        if (a == null) {
                            return;
                        }
                        plugin.getLogger().severe("Auction " + a.getId() + " of " + a.getPlayerName() + " was claimed by " + player.getName() + ", who left before the item could be handed over ; put back on the market instead of being lost.");
                        auctionCommandManager.restore(a);
                    }).execute(() -> plugin.getClaimManager().release(ClaimType.AUCTION, auctionId, auctionClaim));
                } else if (e.isLeftClick()) {
                    if (auction.getPlayerUUID().equals(player.getUniqueId())) {
                        MessageUtil.sendMessage(plugin, player, MessageKeys.BUY_YOUR_ITEM);
                        return;
                    }

                    if (!CurrencyUtil.haveCurrency(plugin, player, globalConfig.getCurrencyType(), auction.getPrice())) {
                        MessageUtil.sendMessage(plugin, player, MessageKeys.NO_HAVE_MONEY);
                        return;
                    }

                    AuctionConfirmGui auctionConfirmGui = new AuctionConfirmGui(plugin, player, page, auction);
                    auctionConfirmGui.initialize();
                }
                break;
            }
        }
    }
}