package fr.florianpal.fauction.managers.commandmanagers;

import fr.florianpal.fauction.FAuctionTestBase;
import fr.florianpal.fauction.objects.BidHistoric;
import fr.florianpal.fauction.queries.BidHistoricQueries;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BidHistoricCommandManagerTest extends FAuctionTestBase {

    @Test
    @DisplayName("Bids ended at the same time from several threads are all recorded, each under its own id")
    void concurrentEndsAreAllRecorded() throws InterruptedException {

        BidHistoricQueries queries = mock(BidHistoricQueries.class);
        when(queries.getBidHistorics()).thenReturn(new ArrayList<>());
        when(plugin.getBidHistoricQueries()).thenReturn(queries);
        BidHistoricCommandManager manager = new BidHistoricCommandManager(plugin);

        int threads = 32;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            int index = i;
            new Thread(() -> {
                try {
                    start.await();
                    manager.addBidHistoric(bid(index + 1, SELLER, 10.0), BUYER, "Buyer");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }).start();
        }

        start.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS), "The writers did not finish in time");

        List<BidHistoric> recorded = manager.getBidHistorics(SELLER);
        assertEquals(threads, recorded.size());
        Set<Integer> ids = recorded.stream().map(BidHistoric::getId).collect(Collectors.toSet());
        assertEquals(threads, ids.size(), "two records share an id");
    }
}
