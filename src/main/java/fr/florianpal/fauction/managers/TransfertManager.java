package fr.florianpal.fauction.managers;

import fr.florianpal.fauction.FAuction;
import fr.florianpal.fauction.utils.SerializationUtil;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

public class TransfertManager {

    private final FAuction plugin;

    public TransfertManager(FAuction plugin) {
        this.plugin = plugin;
    }

    public void transfertBDD(boolean toPaper) {
        transfert(toPaper, () -> plugin.getAuctionQueries().getAuctionsBrut(), plugin.getAuctionQueries()::updateItem);
        transfert(toPaper, () -> plugin.getExpireQueries().getExpiresBrut(), plugin.getExpireQueries()::updateItem);
        // The bids hold items too : left out, they could no longer be read once the server has
        // switched between Spigot and Paper.
        transfert(toPaper, () -> plugin.getBidQueries().getBidsBrut(), plugin.getBidQueries()::updateItem);
    }

    /**
     * Rewrites every item of a table from one serialization format to the other.
     */
    private void transfert(boolean toPaper, Supplier<Map<Integer, byte[]>> read, BiConsumer<Integer, byte[]> write) {

        FAuction.newChain().asyncFirst(read).asyncLast(items -> {
            try {
                for (Map.Entry<Integer, byte[]> entry : items.entrySet()) {
                    write.accept(entry.getKey(), convert(toPaper, entry.getValue()));
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }).execute();
    }

    static byte[] convert(boolean toPaper, byte[] serialized) throws IOException {
        if (toPaper) {
            ItemStack item = SerializationUtil.deserializeBukkit(serialized);
            return SerializationUtil.serializePaper(item);
        }
        ItemStack item = SerializationUtil.deserializePaper(serialized);
        return SerializationUtil.serializeBukkit(item);
    }
}
