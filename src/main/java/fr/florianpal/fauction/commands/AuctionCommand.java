package fr.florianpal.fauction.commands;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.configurations.GlobalConfig;
import fr.florianpal.fauction.enums.ClaimType;
import fr.florianpal.fauction.enums.MigrateVersion;
import fr.florianpal.fauction.enums.SpamAction;
import fr.florianpal.fauction.events.AuctionAddEvent;
import fr.florianpal.fauction.events.BidAddEvent;
import fr.florianpal.fauction.gui.subGui.*;
import fr.florianpal.fauction.languages.MessageKeys;
import fr.florianpal.fauction.managers.ClaimManager;
import fr.florianpal.fauction.managers.SpamManager;
import fr.florianpal.fauction.managers.commandmanagers.AuctionCommandManager;
import fr.florianpal.fauction.managers.commandmanagers.BidCommandManager;
import fr.florianpal.fauction.managers.commandmanagers.ExpireCommandManager;
import fr.florianpal.fauction.managers.commandmanagers.HistoricCommandManager;
import fr.florianpal.fauction.objects.Auction;
import fr.florianpal.fauction.objects.Category;
import fr.florianpal.fauction.utils.FormatUtil;
import fr.florianpal.fauction.utils.ListUtil;
import fr.florianpal.fauction.utils.MessageUtil;
import fr.florianpal.fauction.utils.SerializationUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.CommandDescription;
import org.incendo.cloud.annotations.Permission;
import org.incendo.cloud.annotations.parser.Parser;
import org.incendo.cloud.annotations.suggestion.Suggestions;
import org.incendo.cloud.context.CommandInput;

import fr.florianpal.fauction.api.importer.DataImporter;
import fr.florianpal.fauction.api.importer.ImportAvailability;
import fr.florianpal.fauction.api.importer.ImportDataType;
import fr.florianpal.fauction.api.importer.ImportReport;
import fr.florianpal.fauction.managers.importer.ImportConfirmations;
import fr.florianpal.fauction.managers.importer.ImportManager;
import fr.florianpal.fauction.managers.importer.ImportOptions;
import fr.florianpal.fauction.managers.importer.ImportRun;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static java.lang.Math.ceil;

public class AuctionCommand {

    /**
     * The words of the command paths, root first.
     * <p>
     * The {@code ${...}} are not read by Cloud : {@link fr.florianpal.fauction.commands.CommandPlaceholders}
     * replaces each of them with the names of the {@code commands:} section of config.yml —
     * {@code ah|hdv} by default — while the annotations are parsed. Every placeholder used here must
     * be a {@link fr.florianpal.fauction.enums.CommandKey}, which {@code AuctionCommandAnnotationsTest}
     * checks at build time.
     * <p>
     * The permissions below are deliberately left out of that mechanism : renaming a command must
     * not move its permission node.
     */
    private static final String ROOT = "${root}";

    private static final String LIST = "${list}";

    private static final String SEARCH = "${search}";

    private static final String SELL = "${sell}";

    private static final String EXPIRE = "${expire}";

    private static final String BID = "${bid}";

    private static final String HELP = "${help}";

    private static final String ADMIN = "${admin}";

    private static final String SPACE = " ";

    static final String PRICE_PARSER = "fauction:price";

    static final String MIGRATE_VERSION_PARSER = "fauction:migrate_version";

    static final String MIGRATE_VERSION_SUGGESTIONS = "fauction:migrate_versions";

    static final String IMPORTER_PARSER = "fauction:importer";

    static final String IMPORTER_SUGGESTIONS = "fauction:importers";

    private final ImportConfirmations importConfirmations = new ImportConfirmations(Clock.systemUTC());

    private final FAuction plugin;

    private final AuctionCommandManager auctionCommandManager;

    private final ExpireCommandManager expireCommandManager;

    private final HistoricCommandManager historicCommandManager;

    private final BidCommandManager bidCommandManager;

    private final SpamManager spamManager;

    private final GlobalConfig globalConfig;

    private List<Integer> itemHash = new ArrayList<>();

    protected DecimalFormat df;

    public AuctionCommand(FAuction plugin) {
        this.plugin = plugin;
        this.auctionCommandManager = plugin.getAuctionCommandManager();
        this.expireCommandManager = plugin.getExpireCommandManager();
        this.spamManager = plugin.getSpamManager();
        this.globalConfig = plugin.getConfigurationManager().getGlobalConfig();
        this.historicCommandManager = plugin.getHistoricCommandManager();
        this.bidCommandManager = plugin.getBidCommandManager();

        df = new DecimalFormat(plugin.getConfigurationManager().getGlobalConfig().getDecimalFormat());
        df.setDecimalFormatSymbols(DecimalFormatSymbols.getInstance(Locale.ENGLISH));
    }

    // Two paths, one handler, as under ACF (@Default + @Subcommand("list")) : a bare /ah is the
    // main entry point of the plugin and must not be lost.
    @Command(ROOT)
    @Command(ROOT + SPACE + LIST)
    @Permission("fauction.list")
    @CommandDescription("{@@fauction.auction_list_help_description}")
    public void onList(Player playerSender) {

        if (spamManager.spamTest(playerSender, SpamAction.COMMAND)) {
            return;
        }

        switch (globalConfig.getDefaultGui()) {
            case "AUCTION":
                FAuction.newChain(playerSender).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctions -> {
                    AuctionsGui auctionsGui = new AuctionsGui(plugin, playerSender, auctions, 1, null, null);
                    auctionsGui.initialize();
                    MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
                }).execute();
                break;
            case "EXPIRE":
                FAuction.newChain(playerSender).asyncFirst(() -> expireCommandManager.getExpires(playerSender.getUniqueId())).syncLast(expires -> {
                    ExpireGui expireGui = new ExpireGui(plugin, playerSender, expires, 1, null, null);
                    expireGui.initialize();
                    MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
                }).execute();
                break;
            case "HISTORIC":
                FAuction.newChain(playerSender).asyncFirst(() -> historicCommandManager.getHistorics(playerSender.getUniqueId())).syncLast(historics -> {
                    HistoricGui historicGui = new HistoricGui(plugin, playerSender, ListUtil.historicToAuction(historics), 1, null, null);
                    historicGui.initialize();
                    MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
                }).execute();
                break;
            case "PLAYER":
                FAuction.newChain(playerSender).asyncFirst(() -> auctionCommandManager.getAuctions(playerSender.getUniqueId())).syncLast(auctions -> {
                    PlayerViewGui playerViewGui = new PlayerViewGui(plugin, playerSender, auctions, 1, null, null);
                    playerViewGui.initialize();
                    MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
                }).execute();
                break;
            default:
                String[] id = globalConfig.getDefaultGui().split(":");

                if (!"MENU".equals(id[0])) {
                    return;
                }

                MainGui gui = new MainGui(plugin, id[1], playerSender, 1);
                gui.initialize();
                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
                break;

        }

    }

    @Command(ROOT + SPACE + SEARCH + SPACE + "<material>")
    @Permission("fauction.search")
    @CommandDescription("{@@fauction.auction_search_help_description}")
    public void onSearch(Player playerSender, Material material) {

        if (spamManager.spamTest(playerSender, SpamAction.COMMAND)) {
            return;
        }

        if (material.isAir()) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.SEARCH_AIR);
            return;
        }

        FAuction.newChain(playerSender).asyncFirst(auctionCommandManager::getAuctions).syncLast(auctions -> {
            AuctionsGui auctionsGui = new AuctionsGui(plugin, playerSender, auctions, 1, new Category("-1", material.name(), List.of(material.toString())), null);
            auctionsGui.initialize();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
        }).execute();
    }

    @Command(ROOT + SPACE + SELL + SPACE + "<priceEntry>")
    @Permission("fauction.sell")
    @CommandDescription("{@@fauction.auction_add_help_description}")
    public void onAdd(Player playerSender, @Argument(value = "priceEntry", parserName = PRICE_PARSER) double priceEntry) {

        if (spamManager.spamTest(playerSender, SpamAction.TRANSACTION)) {
            return;
        }

        // Reserved on the main thread : only one sale in flight per player, so the other packets of
        // the same tick cannot start a second sale of the very same item.
        long saleClaim = plugin.getClaimManager().tryClaim(playerSender.getUniqueId());
        if (saleClaim == ClaimManager.NOT_CLAIMED) {
            return;
        }

        ItemStack itemToSell = playerSender.getInventory().getItemInMainHand().clone();

        double price = FormatUtil.applyMoneyFormat(priceEntry, df, globalConfig.isFeatureFlippingMoneyFormat());

        // Everything is checked while the item is still in the inventory, so a refused sale has
        // nothing to give back.
        if (!isSellable(playerSender, itemToSell, price)) {
            plugin.getClaimManager().release(playerSender.getUniqueId(), saleClaim);
            return;
        }

        AtomicBoolean itemTaken = new AtomicBoolean(false);

        FAuction.newChain(playerSender).asyncFirst(() -> plugin.getAuctionCommandManager().getAuctions(playerSender.getUniqueId())).syncLast(auctions -> {

            int limitations;
            if (plugin.getConfigurationManager().getGlobalConfig().isLimitationsUseMetaLuckperms()) {
                limitations = plugin.getLimitationManager().getAuctionLimitationByMeta(playerSender);
            } else {
                limitations = plugin.getLimitationManager().getAuctionLimitationByConfig(playerSender);
            }


            if (limitations != -1 && limitations <= auctions.size()) {
                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.MAX_AUCTION);
                return;
            }

            // The hand may have changed during the round trip, only the checked item can be sold.
            ItemStack inHand = playerSender.getInventory().getItemInMainHand();
            if (!inHand.isSimilar(itemToSell) || inHand.getAmount() != itemToSell.getAmount()) {
                return;
            }

            if (globalConfig.isFeatureDuplicationHashCodeControl()) {
                if (itemHash.contains((Integer) itemToSell.hashCode())) {
                    return;
                }
                itemHash.add((Integer) itemToSell.hashCode());
            }

            // Taken and resynchronised right away, so the client cannot keep a ghost item and send
            // it back to the server.
            playerSender.getInventory().setItemInMainHand(null);
            playerSender.updateInventory();
            itemTaken.set(true);

            FAuction.newChain(playerSender).asyncFirst(() -> auctionCommandManager.addAuction(playerSender, itemToSell, price)).syncLast(added -> {

                // The hash only guards this sale while it is in flight ; it must not survive the
                // round trip, or every future sale of a visually identical item would be blocked
                // forever and the list would grow without bound.
                if (globalConfig.isFeatureDuplicationHashCodeControl()) {
                    itemHash.remove((Integer) itemToSell.hashCode());
                }

                if (!Boolean.TRUE.equals(added)) {
                    plugin.getLogger().severe("Auction of " + playerSender.getName() + " could not be saved, item given back");
                    resetItem(playerSender, itemToSell);
                    return;
                }

                String itemName = itemToSell.getItemMeta().getDisplayName() == null || itemToSell.getItemMeta().getDisplayName().isEmpty() ? itemToSell.getType().toString() : itemToSell.getItemMeta().getDisplayName();
                plugin.getLogger().info("Player " + playerSender.getName() + " add item to ah Item : " + itemName + ", At Price : " + price);

                Bukkit.getPluginManager().callEvent(new AuctionAddEvent(playerSender, itemToSell, price));

                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_ADD_SUCCESS, "{item}", FormatUtil.titleItemFormat(itemToSell), "{price}", df.format(price));
            }, added -> {

                // Same reason as above : the hash must not survive the round trip, and it is no
                // longer removed by the sync step that has just been skipped.
                if (globalConfig.isFeatureDuplicationHashCodeControl()) {
                    itemHash.remove((Integer) itemToSell.hashCode());
                }

                if (!Boolean.TRUE.equals(added)) {
                    // The item left the inventory, was never saved, and the seller is gone : park it
                    // in their expired items rather than losing it. The id is the database's to
                    // assign, addExpire() ignores the one carried here.
                    Auction lost = new Auction(-1, playerSender.getUniqueId(), playerSender.getName(), price, SerializationUtil.serialize(itemToSell), System.currentTimeMillis());
                    if (!plugin.getExpireCommandManager().addExpire(lost)) {
                        plugin.getLogger().severe("Auction of " + playerSender.getName() + " could not be saved, and the seller left before the item could be given back ; the item is lost.");
                        return;
                    }
                    plugin.getLogger().severe("Auction of " + playerSender.getName() + " could not be saved, and the seller left before the item could be given back ; moved to their expired items.");
                }
            }).execute(() -> plugin.getClaimManager().release(playerSender.getUniqueId(), saleClaim));

        }).execute(() -> {
            // The sale is released by the chain that really took the item, if any.
            if (!itemTaken.get()) {
                plugin.getClaimManager().release(playerSender.getUniqueId(), saleClaim);
            }
        });
    }

    /**
     * Every check done before the item leaves the inventory.
     */
    private boolean isSellable(Player playerSender, ItemStack itemToSell, double price) {

        if (itemToSell.getType().equals(Material.AIR)) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.ITEM_AIR);
            return false;
        }

        if (price < 0) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.NEGATIVE_PRICE);
            return false;
        }

        if (globalConfig.getBlacklistItem().contains(itemToSell.getType())) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.ITEM_BLACKLIST);
            return false;
        }

        if (!haveCorrectMinPrice(itemToSell, playerSender, price)) {
            return false;
        }

        if (!haveCorrectMaxPrice(itemToSell, playerSender, price)) {
            return false;
        }

        return haveCorrectShulkerPrice(playerSender, itemToSell, price);
    }

    public boolean haveCorrectShulkerPrice(Player playerSender, ItemStack itemToSell, double price) {

        if (!Tag.SHULKER_BOXES.getValues().contains(itemToSell.getType())) {
            return true;
        }

        if (!(itemToSell.getItemMeta() instanceof BlockStateMeta im) || !(im.getBlockState() instanceof ShulkerBox shulker)) {
            return true;
        }

        double minPrice = 0;
        double maxPrice = 0;
        boolean minPriceSet = false;
        boolean maxPriceSet = false;

        for (ItemStack itemIn : shulker.getInventory().getContents()) {
            if (itemIn != null && (itemIn.getType() != Material.AIR)) {
                if (globalConfig.getMinPrice().containsKey(itemIn.getType())) {
                    minPrice += itemIn.getAmount() * globalConfig.getMinPrice().get(itemIn.getType());
                    minPriceSet = true;
                } else if (globalConfig.isDefaultMinValueEnable()) {
                    minPrice += itemIn.getAmount() * globalConfig.getDefaultMinValue();
                    minPriceSet = true;
                }

                if (globalConfig.getMaxPrice().containsKey(itemIn.getType())) {
                    maxPrice += itemIn.getAmount() * globalConfig.getMaxPrice().get(itemIn.getType());
                    maxPriceSet = true;
                } else if (globalConfig.isDefaultMaxValueEnable()) {
                    maxPrice += itemIn.getAmount() * globalConfig.getDefaultMaxValue();
                    maxPriceSet = true;
                }
            }
        }

        if (minPriceSet && minPrice > price) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.MIN_PRICE, "{minPrice}", df.format(ceil(minPrice)));
            return false;
        }

        if (maxPriceSet && maxPrice < price) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.MAX_PRICE, "{maxPrice}", df.format(ceil(maxPrice)));
            return false;
        }

        return true;
    }

    public boolean haveCorrectMinPrice(ItemStack itemToSell, Player player, double price) {

        if (globalConfig.getMinPrice().containsKey(itemToSell.getType())) {
            double minPrice = itemToSell.getAmount() * globalConfig.getMinPrice().get(itemToSell.getType());
            if (minPrice > price) {
                MessageUtil.sendMessage(plugin, player, MessageKeys.MIN_PRICE, "{minPrice}", df.format(ceil(minPrice)));
                return false;
            }
        } else if (globalConfig.isDefaultMinValueEnable()) {
            double minPrice = itemToSell.getAmount() * globalConfig.getDefaultMinValue();
            if (minPrice > price) {
                MessageUtil.sendMessage(plugin, player, MessageKeys.MIN_PRICE, "{minPrice}", df.format(ceil(minPrice)));
                return false;
            }
        }

        return true;
    }

    /**
     * Gives an item back to a player. Never writes in the main hand, which would destroy whatever
     * the player put there meanwhile.
     */
    public void resetItem(Player playerSender, ItemStack item) {
        if (playerSender.getInventory().firstEmpty() == -1) {
            playerSender.getWorld().dropItem(playerSender.getLocation(), item);
        } else {
            playerSender.getInventory().addItem(item);
        }
    }

    public boolean haveCorrectMaxPrice(ItemStack itemToSell, Player player, double price) {

        if (globalConfig.getMaxPrice().containsKey(itemToSell.getType())) {
            double maxPrice = itemToSell.getAmount() * globalConfig.getMaxPrice().get(itemToSell.getType());
            if (maxPrice < price) {
                MessageUtil.sendMessage(plugin, player, MessageKeys.MAX_PRICE, "{maxPrice}", df.format(ceil(maxPrice)));
                return false;
            }
        } else if (globalConfig.isDefaultMaxValueEnable()) {
            double maxPrice = itemToSell.getAmount() * globalConfig.getDefaultMaxValue();
            if (maxPrice < price) {
                MessageUtil.sendMessage(plugin, player, MessageKeys.MAX_PRICE, "{maxPrice}", df.format(ceil(maxPrice)));
                return false;
            }
        }
        return true;
    }

    @Command(ROOT + SPACE + BID + SPACE + "<priceEntry>")
    @Permission("fauction.bid")
    @CommandDescription("{@@fauction.bid_help_description}")
    public void onBid(Player playerSender, @Argument(value = "priceEntry", parserName = PRICE_PARSER) double priceEntry) {

        if (spamManager.spamTest(playerSender, SpamAction.TRANSACTION)) {
            return;
        }

        // Reserved on the main thread, and kept separate from the classic sale claim : a player can
        // sell and start a bid in the very same tick without either blocking the other.
        long bidClaim = plugin.getClaimManager().tryClaimBid(playerSender.getUniqueId());
        if (bidClaim == ClaimManager.NOT_CLAIMED) {
            return;
        }

        ItemStack itemToSell = playerSender.getInventory().getItemInMainHand().clone();

        double startPrice = FormatUtil.applyMoneyFormat(priceEntry, df, globalConfig.isFeatureFlippingMoneyFormat());

        // Everything is checked while the item is still in the inventory, so a refused bid has
        // nothing to give back.
        if (!isBidStartable(playerSender, itemToSell, startPrice)) {
            plugin.getClaimManager().releaseBid(playerSender.getUniqueId(), bidClaim);
            return;
        }

        AtomicBoolean itemTaken = new AtomicBoolean(false);

        FAuction.newChain(playerSender).asyncFirst(() -> bidCommandManager.getBids(playerSender.getUniqueId())).syncLast(bids -> {

            int limitations;
            if (plugin.getConfigurationManager().getGlobalConfig().isLimitationsUseMetaLuckperms()) {
                limitations = plugin.getLimitationManager().getBidLimitationByMeta(playerSender);
            } else {
                limitations = plugin.getLimitationManager().getBidLimitationByConfig(playerSender);
            }

            if (limitations != -1 && limitations <= bids.size()) {
                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.MAX_BID);
                return;
            }

            // The hand may have changed during the round trip, only the checked item can be bid on.
            ItemStack inHand = playerSender.getInventory().getItemInMainHand();
            if (!inHand.isSimilar(itemToSell) || inHand.getAmount() != itemToSell.getAmount()) {
                return;
            }

            if (globalConfig.isFeatureDuplicationHashCodeControl()) {
                if (itemHash.contains((Integer) itemToSell.hashCode())) {
                    return;
                }
                itemHash.add((Integer) itemToSell.hashCode());
            }

            // Taken and resynchronised right away, so the client cannot keep a ghost item and send
            // it back to the server.
            playerSender.getInventory().setItemInMainHand(null);
            playerSender.updateInventory();
            itemTaken.set(true);

            Date endDate = new Date(System.currentTimeMillis() + globalConfig.getBidTime() * 1000L);

            FAuction.newChain(playerSender).asyncFirst(() -> bidCommandManager.addBid(playerSender, itemToSell, startPrice, endDate)).syncLast(added -> {

                if (globalConfig.isFeatureDuplicationHashCodeControl()) {
                    itemHash.remove((Integer) itemToSell.hashCode());
                }

                if (!Boolean.TRUE.equals(added)) {
                    plugin.getLogger().severe("Bid of " + playerSender.getName() + " could not be saved, item given back");
                    resetItem(playerSender, itemToSell);
                    return;
                }

                String itemName = itemToSell.getItemMeta().getDisplayName() == null || itemToSell.getItemMeta().getDisplayName().isEmpty() ? itemToSell.getType().toString() : itemToSell.getItemMeta().getDisplayName();
                plugin.getLogger().info("Player " + playerSender.getName() + " started a bid on ah Item : " + itemName + ", At start price : " + startPrice);

                Bukkit.getPluginManager().callEvent(new BidAddEvent(playerSender, itemToSell, startPrice));

                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.BID_ADD_SUCCESS, "{item}", FormatUtil.titleItemFormat(itemToSell), "{price}", df.format(startPrice));
            }, added -> {

                // Same reason as above : the hash must not survive the round trip, and it is no
                // longer removed by the sync step that has just been skipped.
                if (globalConfig.isFeatureDuplicationHashCodeControl()) {
                    itemHash.remove((Integer) itemToSell.hashCode());
                }

                if (!Boolean.TRUE.equals(added)) {
                    // The item left the inventory, was never saved, and the seller is gone : park it
                    // in their expired items rather than losing it, exactly like a classic sale.
                    Auction lost = new Auction(-1, playerSender.getUniqueId(), playerSender.getName(), startPrice, SerializationUtil.serialize(itemToSell), System.currentTimeMillis());
                    if (!plugin.getExpireCommandManager().addExpire(lost)) {
                        plugin.getLogger().severe("Bid of " + playerSender.getName() + " could not be saved, and the seller left before the item could be given back ; the item is lost.");
                        return;
                    }
                    plugin.getLogger().severe("Bid of " + playerSender.getName() + " could not be saved, and the seller left before the item could be given back ; moved to their expired items.");
                }
            }).execute(() -> plugin.getClaimManager().releaseBid(playerSender.getUniqueId(), bidClaim));

        }).execute(() -> {
            // The bid is released by the chain that really took the item, if any.
            if (!itemTaken.get()) {
                plugin.getClaimManager().releaseBid(playerSender.getUniqueId(), bidClaim);
            }
        });
    }

    /**
     * Every check done before the item leaves the inventory to start a bid. The default min/max price
     * bounds only apply when bid.applyDefaultPriceLimits is enabled, a start price not needing to make
     * sense against the same bounds as an immediate sale.
     */
    boolean isBidStartable(Player playerSender, ItemStack itemToSell, double startPrice) {

        if (itemToSell.getType().equals(Material.AIR)) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.ITEM_AIR);
            return false;
        }

        if (startPrice < 0) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.NEGATIVE_PRICE);
            return false;
        }

        if (globalConfig.getBlacklistItem().contains(itemToSell.getType())) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.ITEM_BLACKLIST);
            return false;
        }

        if (!globalConfig.isBidApplyDefaultPriceLimits()) {
            return true;
        }

        if (!haveCorrectMinPrice(itemToSell, playerSender, startPrice)) {
            return false;
        }

        if (!haveCorrectMaxPrice(itemToSell, playerSender, startPrice)) {
            return false;
        }

        return haveCorrectShulkerPrice(playerSender, itemToSell, startPrice);
    }

    @Command(ROOT + SPACE + BID + SPACE + "list")
    @Permission("fauction.bid")
    @CommandDescription("{@@fauction.bid_list_help_description}")
    public void onBidList(Player playerSender) {

        if (spamManager.spamTest(playerSender, SpamAction.COMMAND)) {
            return;
        }

        FAuction.newChain(playerSender).asyncFirst(bidCommandManager::getBids).syncLast(bids -> {
            BidsGui bidsGui = new BidsGui(plugin, playerSender, bids, 1, null, null);
            bidsGui.initialize();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
        }).execute();
    }

    @Command(ROOT + SPACE + BID + SPACE + "cancel <bidId>")
    @Permission("fauction.bid")
    @CommandDescription("{@@fauction.bid_cancel_help_description}")
    public void onBidCancel(Player playerSender, @Argument("bidId") int bidId) {

        if (spamManager.spamTest(playerSender, SpamAction.TRANSACTION)) {
            return;
        }

        // Ownership checked before reserving anything, exactly like AuctionsGui's right-click handling
        // ("a right click on someone else auction only opens a preview, no need to reserve") : a
        // player spamming /ah bid cancel on a bid he doesn't own never holds the claim, so he cannot
        // suppress another player's confirm click on it.
        FAuction.newChain(playerSender).asyncFirst(() -> bidCommandManager.bidExist(bidId)).syncLast(existing -> {

            if (existing == null || !existing.getSellerUuid().equals(playerSender.getUniqueId())) {
                return;
            }

            // Refused before the bid is ever claimed : claiming it only to put it back would give it a
            // new id, and break every confirm gui opened on it by the bidders.
            if (existing.hasBidder()) {
                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.BID_CANCEL_HAS_BIDDER);
                return;
            }

            long bidClaim = plugin.getClaimManager().tryClaim(ClaimType.BID, bidId);
            if (bidClaim == ClaimManager.NOT_CLAIMED) {
                return;
            }

            FAuction.newChain(playerSender).asyncFirst(() -> bidCommandManager.claim(bidId)).syncLast(claimed -> {

                if (claimed == null) {
                    return;
                }

                // Checked again on the freshly claimed row, not the read above : a bid placed in the
                // window between the two (e.g. from another server sharing the same database) must
                // still block the cancellation instead of silently dropping the bidder's money and
                // item. Put back on the market rather than refunding-and-cancelling anyway, consistent
                // with a bid already engaged never being cancellable by its own seller.
                if (claimed.hasBidder()) {
                    MessageUtil.sendMessage(plugin, playerSender, MessageKeys.BID_CANCEL_HAS_BIDDER);
                    bidCommandManager.restore(claimed);
                    return;
                }

                resetItem(playerSender, claimed.getItemStack());
                MessageUtil.sendMessage(plugin, playerSender, MessageKeys.BID_CANCEL_SUCCESS, "{item}", FormatUtil.titleItemFormat(claimed.getItemStack()));
            }, claimed -> {
                // The seller left before the item could be handed back : the row is already gone,
                // so put the bid back on the market rather than destroying the item.
                if (claimed == null) {
                    return;
                }
                plugin.getLogger().severe("Bid " + claimed.getId() + " of " + claimed.getSellerName() + " was claimed for cancellation, but the seller left before the item could be given back ; put back on the market instead of being lost.");
                bidCommandManager.restore(claimed);
            }).execute(() -> plugin.getClaimManager().release(ClaimType.BID, bidId, bidClaim));
        }).execute();
    }

    @Command(ROOT + SPACE + EXPIRE)
    @Permission("fauction.expire")
    @CommandDescription("{@@fauction.expire_add_help_description}")
    public void onExpire(Player playerSender) {

        FAuction.newChain(playerSender).asyncFirst(() -> expireCommandManager.getExpires(playerSender.getUniqueId())).syncLast(auctions -> {
            ExpireGui gui = new ExpireGui(plugin, playerSender, auctions, 1, null, null);
            gui.initialize();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_OPEN);
        }).execute();
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "reload")
    @Permission("fauction.admin.reload")
    @CommandDescription("{@@fauction.reload_help_description}")
    public void onReload(Player playerSender) {

        boolean commandNamesChanged = plugin.reloadConfiguration();
        MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_RELOAD);

        // The commands answer under the names Bukkit was given when the plugin enabled ; the ones
        // just read from config.yml only take effect on the next start.
        if (commandNamesChanged) {
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.COMMANDS_RESTART_REQUIRED);
        }
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "purge all")
    @Permission("fauction.admin.purge.all")
    @CommandDescription("{@@fauction.reload_help_description}")
    public void onPurgeAll(Player playerSender) {

        FAuction.newChain().async(() -> {
            plugin.purgeAllData();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_PURGE);
        }).execute();
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "purge historic")
    @Permission("fauction.admin.purge.hictoric")
    @CommandDescription("{@@fauction.reload_help_description}")
    public void onPurgeAllHistoric(Player playerSender) {

        FAuction.newChain().async(() -> {
            plugin.purgeAllHistoric();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_PURGE);
        }).execute();
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "purge expire")
    @Permission("fauction.admin.purge.expire")
    @CommandDescription("{@@fauction.reload_help_description}")
    public void onPurgeAllExpire(Player playerSender) {

        FAuction.newChain().async(() -> {
            plugin.purgeAllExpire();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_PURGE);
        }).execute();
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "purge auction")
    @Permission("fauction.admin.purge.auction")
    @CommandDescription("{@@fauction.reload_help_description}")
    public void onPurgeAllAucton(Player playerSender) {

        FAuction.newChain().async(() -> {
            plugin.purgeAllAuction();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_PURGE);
        }).execute();
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "purge bid")
    @Permission("fauction.admin.purge.bid")
    @CommandDescription("{@@fauction.reload_help_description}")
    public void onPurgeAllBid(Player playerSender) {

        FAuction.newChain().async(() -> {
            plugin.purgeAllBid();
            MessageUtil.sendMessage(plugin, playerSender, MessageKeys.AUCTION_PURGE);
        }).execute();
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "transfertToPaper")
    @Permission("fauction.admin.transfertBddToPaper")
    @CommandDescription("{@@fauction.transfert_bdd_help_description}")
    public void onTransferBddPaper(Player playerSender) {

        plugin.getTransfertManager().transfertBDD(true);
        MessageUtil.sendMessage(plugin, playerSender, MessageKeys.TRANSFERT_BDD);
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "transfertToBukkit")
    @Permission("fauction.admin.transfertBddToPaper")
    @CommandDescription("{@@fauction.transfert_bdd_help_description}")
    public void onTransferBddSpigot(Player playerSender) {

        plugin.getTransfertManager().transfertBDD(false);
        MessageUtil.sendMessage(plugin, playerSender, MessageKeys.TRANSFERT_BDD);
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "migrate <migrateVersion>")
    @Permission("fauction.admin.migrate")
    @CommandDescription("{@@fauction.migrate_help_description}")
    public void onMigrate(Player playerSender,
                          @Argument(value = "migrateVersion", parserName = MIGRATE_VERSION_PARSER) MigrateVersion migrateVersion) {

        plugin.migrate(migrateVersion);
        MessageUtil.sendMessage(plugin, playerSender, MessageKeys.MIGRATE, "{version}", migrateVersion.getId());
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "import list")
    @Permission("fauction.admin.import")
    @CommandDescription("{@@fauction.import_list_help_description}")
    public void onImportList(CommandSender sender) {

        ImportManager importManager = plugin.getImportManager();
        if (importManager.isSqliteRefused()) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_SQLITE_REFUSED);
        }

        // The availability checks read the files or the database of the sources.
        importManager.runAsync(() -> {
            List<DataImporter> importers = importManager.registry().list();
            if (importers.isEmpty()) {
                MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_LIST_EMPTY);
                return;
            }
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_LIST_HEADER);
            for (DataImporter importer : importers) {
                ImportAvailability availability = importManager.checkAvailability(importer);
                MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_LIST_ENTRY,
                        "{id}", importer.id(),
                        "{name}", importer.displayName(),
                        "{types}", typesOf(ImportManager.supportedTypes(importer)),
                        "{availability}", (availability.available() ? "&a" : "&c") + availability.message());
            }
        });
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "import run <importer> [options]")
    @Permission("fauction.admin.import")
    @CommandDescription("{@@fauction.import_run_help_description}")
    public void onImportRun(CommandSender sender,
                            @Argument(value = "importer", parserName = IMPORTER_PARSER) DataImporter importer,
                            @Argument("options") @Greedy String rawOptions) {

        ImportManager importManager = plugin.getImportManager();
        if (importManager.isSqliteRefused()) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_SQLITE_REFUSED);
            return;
        }

        ImportOptions options;
        try {
            options = ImportOptions.parse(rawOptions);
        } catch (IllegalArgumentException e) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_INVALID_OPTIONS, "{error}", e.getMessage());
            return;
        }

        String senderKey = senderKey(sender);
        if (options.confirm()) {
            Optional<ImportOptions> confirmed = importConfirmations.confirm(senderKey, importer.id());
            if (confirmed.isEmpty()) {
                MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_NO_CONFIRMATION, "{id}", importer.id(),
                        "{seconds}", String.valueOf(ImportConfirmations.DELAY.toSeconds()));
                return;
            }
            options = confirmed.get();
        } else if (!options.dryRun()) {
            // A real import writes thousands of rows that cannot be told apart from the others
            // afterwards : it is typed twice. The availability is checked first, so the second typing
            // is not asked for an import that cannot run anyway.
            ImportOptions requested = options;
            importManager.runAsync(() -> {
                ImportAvailability availability = importManager.checkAvailability(importer, requested);
                if (!availability.available()) {
                    MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_UNAVAILABLE, "{id}", importer.id(), "{reason}", availability.message());
                    return;
                }
                importConfirmations.request(senderKey, importer.id(), requested);
                if (requested.forceReimport()) {
                    MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_FORCE_WARNING, "{id}", importer.id());
                }
                MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_CONFIRM, "{id}", importer.id(),
                        "{seconds}", String.valueOf(ImportConfirmations.DELAY.toSeconds()));
            });
            return;
        }

        ImportManager.StartResult result = importManager.start(importer.id(), options, report -> sendReport(sender, report));
        switch (result) {
            case STARTED -> MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_STARTED, "{id}", importer.id(),
                    "{mode}", mode(options.dryRun()));
            case REFUSED_SQLITE -> MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_SQLITE_REFUSED);
            case ALREADY_RUNNING -> MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_ALREADY_RUNNING);
            case NO_TYPE -> MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_NO_TYPE, "{types}", typesOf(ImportManager.supportedTypes(importer)));
            case CANCELLED_BY_EVENT -> MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_CANCELLED_BY_EVENT);
            case UNKNOWN_IMPORTER -> sender.sendMessage(plugin.getLang().messageOr("fauction.error.unknown_importer", "Unknown import module",
                    "{id}", importer.id(), "{ids}", String.join(", ", importerSuggestions())));
        }
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "import status")
    @Permission("fauction.admin.import")
    @CommandDescription("{@@fauction.import_status_help_description}")
    public void onImportStatus(CommandSender sender) {

        Optional<ImportRun> run = plugin.getImportManager().current();
        if (run.isEmpty()) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_STATUS_NONE);
            plugin.getImportManager().lastReport().ifPresent(report -> sendReport(sender, report));
            return;
        }
        MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_STATUS, "{id}", run.get().importerId(), "{progress}", run.get().progressLine());
    }

    @Command(ROOT + SPACE + ADMIN + SPACE + "import cancel")
    @Permission("fauction.admin.import")
    @CommandDescription("{@@fauction.import_cancel_help_description}")
    public void onImportCancel(CommandSender sender) {

        if (plugin.getImportManager().cancel()) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_CANCEL);
        } else {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_CANCEL_NONE);
        }
    }

    private void sendReport(CommandSender sender, ImportReport report) {
        MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_FINISHED, "{id}", report.importerId(),
                "{status}", status(report.status()), "{mode}", mode(report.dryRun()));
        if (report.failure() != null) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_REPORT_FAILURE, "{reason}", report.failure());
        }
        report.counts().forEach((type, counts) -> MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_REPORT_LINE,
                "{type}", type.id(),
                "{read}", String.valueOf(counts.read()),
                "{imported}", String.valueOf(counts.imported()),
                "{moved}", String.valueOf(counts.movedToExpires()),
                "{already}", String.valueOf(counts.alreadyImported()),
                "{rejected}", String.valueOf(counts.rejected()),
                "{failed}", String.valueOf(counts.failed())));
        if (report.skipped() > 0) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_REPORT_SKIPPED, "{skipped}", String.valueOf(report.skipped()));
        }
        if (report.logFile() != null) {
            MessageUtil.sendMessage(plugin, sender, MessageKeys.IMPORT_REPORT_FILE, "{file}", report.logFile().getPath());
        }
    }

    /**
     * The words the import messages are completed with, in the language of the server.
     */
    private String mode(boolean dryRun) {
        return plugin.getLang().messageOr(dryRun ? "fauction.import_mode_dry_run" : "fauction.import_mode_import", dryRun ? "dry run" : "import");
    }

    private String status(ImportReport.Status status) {
        String name = status.name().toLowerCase(Locale.ROOT);
        return plugin.getLang().messageOr("fauction.import_status_" + name, name);
    }

    private static String typesOf(Set<ImportDataType> types) {
        return types.stream().map(ImportDataType::id).sorted().collect(Collectors.joining(", "));
    }

    /**
     * The same player whatever their name, the console by its name.
     */
    private static String senderKey(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId().toString() : "console:" + sender.getName();
    }

    /**
     * A module registered right now. Resolved at each typing : modules come and go with the plugins
     * providing them.
     */
    @Parser(name = IMPORTER_PARSER, suggestions = IMPORTER_SUGGESTIONS)
    public DataImporter parseImporter(CommandInput input) {
        String token = input.readString();
        return plugin.getImportManager().registry().find(token).orElseThrow(() -> new UnknownImporterException(token));
    }

    @Suggestions(IMPORTER_SUGGESTIONS)
    public List<String> importerSuggestions() {
        ImportManager importManager = plugin.getImportManager();
        if (importManager == null) {
            return List.of();
        }
        return importManager.registry().list().stream().map(DataImporter::id).collect(Collectors.toList());
    }

    @Command(ROOT + SPACE + HELP + SPACE + "[query]")
    @CommandDescription("{@@fauction.help_description}")
    public void doHelp(CommandSender sender, @Argument("query") @Greedy String query) {
        plugin.getCommandManager().help(sender, query == null ? "" : query);
    }

    /**
     * The price of a sale, checked before the handler runs — so before the ClaimManager reservation
     * and before the item leaves the inventory.
     * <p>
     * Every comparison involving {@code NaN} is false, so {@code price < 0}, {@code minPrice > price}
     * and {@code maxPrice < price} all let it through, and {@code applyMoneyFormat} hands the input
     * back unchanged when it cannot parse it. {@code Infinity} only ever hit a maximum price when one
     * happened to be configured. Neither can reach the business code any more.
     */
    @Parser(name = PRICE_PARSER)
    public double parsePrice(CommandInput input) {
        String token = input.readString();

        double price;
        try {
            price = Double.parseDouble(token);
        } catch (NumberFormatException e) {
            throw new NotANumberException(token);
        }

        if (!Double.isFinite(price) || price < 0) {
            throw new InvalidPriceException(token);
        }

        return price;
    }

    /**
     * A migration version the plugin actually knows how to run. An unknown version is refused here
     * instead of being announced as a success by the handler.
     */
    @Parser(name = MIGRATE_VERSION_PARSER, suggestions = MIGRATE_VERSION_SUGGESTIONS)
    public MigrateVersion parseMigrateVersion(CommandInput input) {
        String token = input.readString();
        return MigrateVersion.byId(token).orElseThrow(() -> new UnknownMigrateVersionException(token));
    }

    /**
     * Cloud passes the context and the input to a suggestion method only if it asks for them ; the
     * list of versions depends on neither, and Brigadier filters the suggestions on what is typed.
     */
    @Suggestions(MIGRATE_VERSION_SUGGESTIONS)
    public List<String> migrateVersionSuggestions() {
        return MigrateVersion.ids();
    }

    /**
     * The input is not a number at all. Carries the input so the message can name it, like the
     * {@code must_be_a_number} of ACF did.
     */
    public static final class NotANumberException extends IllegalArgumentException {

        private final transient String input;

        NotANumberException(String input) {
            super("Not a number : " + input);
            this.input = input;
        }

        public String getInput() {
            return input;
        }
    }

    /**
     * The input is a number, but not a price : negative, {@code NaN} or infinite.
     */
    public static final class InvalidPriceException extends IllegalArgumentException {

        private final transient String input;

        InvalidPriceException(String input) {
            super("Not a valid price : " + input);
            this.input = input;
        }

        public String getInput() {
            return input;
        }
    }

    public static final class UnknownImporterException extends IllegalArgumentException {

        private final transient String input;

        UnknownImporterException(String input) {
            super("Unknown importer : " + input);
            this.input = input;
        }

        public String getInput() {
            return input;
        }
    }

    public static final class UnknownMigrateVersionException extends IllegalArgumentException {

        private final transient String input;

        UnknownMigrateVersionException(String input) {
            super("Unknown migration version : " + input);
            this.input = input;
        }

        public String getInput() {
            return input;
        }
    }
}