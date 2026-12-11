package it.pik.mmst;

import it.pik.mmst.db.*;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.engine.ga.Chromosome;
import it.pik.mmst.engine.rto.RealTimeOptimizer;
import it.pik.mmst.feed.MarketDataListener;
import it.pik.mmst.feed.SocketStreamFeed;
import it.pik.mmst.feed.WindowsDdeFeed;
import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.Trade;
import it.pik.mmst.model.enums.CandleType;
import it.pik.mmst.model.enums.ConnectionType;
import it.pik.mmst.model.enums.OptimizeMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class PersistenceAndOptimizerTest {

    private File tempDbFile;
    private DatabaseManager dbManager;

    @BeforeEach
    public void setup() throws Exception {
        tempDbFile = File.createTempFile("mmst_full_test", ".db");
        dbManager = DatabaseManager.init(tempDbFile.getAbsolutePath());
    }

    @AfterEach
    public void cleanup() {
        if (tempDbFile != null && tempDbFile.exists()) {
            tempDbFile.delete();
        }
    }

    @Test
    public void testCandleTradeAndOptimizationRepositories() throws Exception {
        CandleRepository candleRepo = new CandleRepository(dbManager);
        TradeRepository tradeRepo = new TradeRepository(dbManager);
        OptimizationRunRepository optRepo = new OptimizationRunRepository(dbManager);

        Candle c = new Candle(1, 24500.0, "09:30:00", 0);
        c.setSymbol("FIB");
        c.setCandleType(CandleType.VOLUME);
        c.updateLastValue(24520.0);
        c.setClosed(true, 1);
        assertEquals(1, candleRepo.saveBatch("FIB", "2026-12-03", List.of(c)));

        List<Candle> loadedCandles = candleRepo.findBySession("FIB", "2026-12-03", CandleType.VOLUME);
        assertEquals(1, loadedCandles.size());
        assertEquals(24520.0, loadedCandles.get(0).getClosure(), 0.001);

        Trade tr = new Trade(0, 1, 1, 24500.0);
        tr.setSymbol("FIB");
        tr.setGainPick(25);
        tr.setLossPick(-5);
        tr.close(3, 20.0, 24520.0, 20);
        tradeRepo.save("FIB", "2026-12-03", tr);

        List<Trade> loadedTrades = tradeRepo.findBySession("FIB", "2026-12-03");
        assertEquals(1, loadedTrades.size());
        assertEquals(20, loadedTrades.get(0).getGainLoss());
        assertEquals(25, loadedTrades.get(0).getGainPick());

        Chromosome best = new Chromosome(1, new TradingStrategyConfig());
        best.evaluateFitness(120, 6);
        optRepo.saveRun("FIB", OptimizeMode.ROSSA_ROSSA_MINLOSS, best);

        var runs = optRepo.findRecentRuns("FIB", 5);
        assertEquals(1, runs.size());
        assertEquals(120, runs.get(0).profit());
        assertEquals(OptimizeMode.ROSSA_ROSSA_MINLOSS, runs.get(0).mode());
    }

    @Test
    public void testRealTimeOptimizerAllModes() {
        List<Tick> ticks = new ArrayList<>();
        for (int i = 0; i < 160; i++) {
            double price = 24000.0 + Math.sin(i * 0.2) * 80.0;
            Tick t = new Tick(i, "10:00:" + String.format("%02d", i % 60), price, 0, 0);
            t.setDeltaVolume(5);
            t.setTotalVolume((i + 1) * 5);
            ticks.add(t);
        }

        TradingStrategyConfig base = new TradingStrategyConfig();
        base.setCandleSize(20.0);
        base.setcPeriods(6);
        base.setSupertrendPeriods(5);

        for (OptimizeMode mode : OptimizeMode.values()) {
            RealTimeOptimizer rto = new RealTimeOptimizer(base, mode, 160);
            RealTimeOptimizer.RealTimeDecision decision = rto.analyze(ticks);
            assertNotNull(decision.bestScan(), "Best scan should not be null for " + mode);
            assertFalse(decision.allScans().isEmpty(), "Scans should not be empty for " + mode);
        }
    }

    @Test
    public void testSocketStreamFeedAndDdeHelpers() throws Exception {
        // 1. Test SocketStreamFeed against an in-process ServerSocket
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            Thread serverThread = new Thread(() -> {
                try (Socket client = server.accept();
                     PrintWriter out = new PrintWriter(client.getOutputStream(), true)) {
                    out.println("14:30:01,24510.5,120");
                    out.println("14:30:02,24515.0,135");
                } catch (Exception ignored) {
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();

            SocketStreamFeed feed = new SocketStreamFeed("127.0.0.1", port);
            CountDownLatch latch = new CountDownLatch(2);
            List<Tick> received = new ArrayList<>();
            feed.addListener(new MarketDataListener() {
                @Override
                public void onTickReceived(Tick tick) {
                    received.add(tick);
                    latch.countDown();
                }

                @Override
                public void onStatusChanged(String statusMessage, boolean connected) {}

                @Override
                public void onError(String errorMessage, Throwable throwable) {}
            });

            feed.connect("FIB");
            assertTrue(latch.await(3, TimeUnit.SECONDS), "Should receive 2 ticks from socket server");
            feed.disconnect();

            assertEquals(2, received.size());
            assertEquals(24510.5, received.get(0).getLastValue(), 0.001);
            assertEquals(135, received.get(1).getTotalVolume());
        }

        // 2. Test WindowsDdeFeed callback emission without live DDE server
        WindowsDdeFeed ddeFeed = new WindowsDdeFeed(ConnectionType.PROREAL);
        List<Tick> ddeTicks = new ArrayList<>();
        ddeFeed.addListener(new MarketDataListener() {
            @Override
            public void onTickReceived(Tick tick) { ddeTicks.add(tick); }
            @Override
            public void onStatusChanged(String statusMessage, boolean connected) {}
            @Override
            public void onError(String errorMessage, Throwable throwable) {}
        });
        // Verify public onDdeData ignores data when disconnected
        ddeFeed.onDdeData("09:00:00", 24500.0, 10);
        assertTrue(ddeTicks.isEmpty());

        assertEquals("prortdde", WindowsDdeFeed.resolveServiceName(ConnectionType.PROREAL));
        assertEquals("RS", WindowsDdeFeed.resolveServiceName(ConnectionType.VISUAL_CHART_4));
        assertEquals("Cot", WindowsDdeFeed.resolveTopicName(ConnectionType.VISUAL_CHART_4, "FIB"));
        assertEquals("FIB:Last", WindowsDdeFeed.resolveLastItem(ConnectionType.VISUAL_CHART_4, "FIB"));
        assertEquals(24500.50, WindowsDdeFeed.parseDdeDouble("24.500,50"), 0.001);
        assertEquals(24500.50, WindowsDdeFeed.parseDdeDouble("24500.50"), 0.001);
    }
}
