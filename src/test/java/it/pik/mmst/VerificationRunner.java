package it.pik.mmst;

import it.pik.mmst.analysis.IndicatorUtils;
import it.pik.mmst.db.DatabaseManager;
import it.pik.mmst.db.TickRepository;
import it.pik.mmst.db.tct.TctMigrationService;
import it.pik.mmst.engine.TradingEngine;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.engine.ga.Chromosome;
import it.pik.mmst.engine.ga.GeneticOptimizer;
import it.pik.mmst.model.Tick;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Standalone verification runner to test all MMSynTools core subsystems.
 */
public class VerificationRunner {

    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("  MMSynTools Subsystems Automated Verification   ");
        System.out.println("==================================================");

        try {
            testIndicators();
            testDatabaseAndTctMigration();
            testTradingEngineAndSimulation();
            testGeneticOptimizer();

            System.out.println("\n>>> ALL VERIFICATION TESTS PASSED SUCCESSFULLY! <<<");
        } catch (Throwable t) {
            System.err.println("\n>>> VERIFICATION FAILED! <<<");
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void testIndicators() {
        System.out.print("[1/4] Testing Indicators (Linear Regression, TSA, EMA, Time)... ");
        int[] x = new int[]{1, 2, 3, 4, 5};
        double[] y = new double[]{10.0, 20.0, 30.0, 40.0, 50.0};

        double slope = IndicatorUtils.getLinearRegressionSlope(5, x, y);
        if (Math.abs(slope - 10.0) > 0.001) throw new AssertionError("Slope mismatch: " + slope);

        double forecast = IndicatorUtils.getTimeSeriesForecast(5, 5, x, y);
        if (Math.abs(forecast - 60.0) > 0.001) throw new AssertionError("Forecast mismatch: " + forecast);

        double ema = IndicatorUtils.getEma(9, 100.0, 110.0);
        if (Math.abs(ema - 102.0) > 0.001) throw new AssertionError("EMA mismatch: " + ema);

        String time = IndicatorUtils.fromMidnightSecondsToTime(3665);
        if (!"01:01:05".equals(time)) throw new AssertionError("Time mismatch: " + time);

        System.out.println("OK");
    }

    private static void testDatabaseAndTctMigration() throws Exception {
        System.out.print("[2/4] Testing SQLite Database & .tct Binary Migration... ");
        File tempDb = File.createTempFile("verify_mmst", ".db");
        File tempTct = File.createTempFile("FIB_2022 03 08", ".tct");

        try {
            DatabaseManager db = DatabaseManager.init(tempDb.getAbsolutePath());
            TickRepository repo = new TickRepository(db);
            TctMigrationService migService = new TctMigrationService(repo);

            List<Tick> sourceTicks = new ArrayList<>();
            for (int i = 0; i < 100; i++) {
                Tick t = new Tick(i, "09:00:" + String.format("%02d", i % 60), 24000.0 + i, 24005.0, 24002.0);
                t.setSymbol("FIB");
                t.setSessionDate("2022 03 08");
                t.setDeltaVolume(3);
                t.setTotalVolume((i + 1) * 3);
                sourceTicks.add(t);
            }

            // Export to .tct
            migService.exportToTct(sourceTicks, tempTct);

            // Import .tct into SQLite
            int imported = migService.importTctToDatabase(tempTct, "FIB", "2022 03 08");
            if (imported != 100) throw new AssertionError("Expected 100 imported ticks, got: " + imported);

            List<Tick> dbTicks = repo.findBySymbolAndDate("FIB", "2022 03 08");
            if (dbTicks.size() != 100) throw new AssertionError("Expected 100 DB ticks, got: " + dbTicks.size());
            if (Math.abs(dbTicks.get(0).getLastValue() - 24000.0) > 0.001) {
                throw new AssertionError("DB tick price mismatch: " + dbTicks.get(0).getLastValue());
            }

            System.out.println("OK (100 ticks exported to .tct and imported into SQLite)");
        } finally {
            tempDb.delete();
            tempTct.delete();
        }
    }

    private static void testTradingEngineAndSimulation() {
        System.out.print("[3/4] Testing Trading Engine, Reverses & P&L... ");
        TradingStrategyConfig cfg = new TradingStrategyConfig();
        cfg.setCandleSize(10.0);
        cfg.setcPeriods(5);
        cfg.setSupertrendPeriods(5);
        cfg.setSupertrendMult(2.0);

        TradingEngine engine = new TradingEngine(cfg);

        for (int i = 0; i < 50; i++) {
            Tick t = new Tick(i, "10:00:" + String.format("%02d", i % 60), 100.0 + (i * 1.5), 105.0, 102.0);
            t.setDeltaVolume(2);
            t.setTotalVolume((i + 1) * 2);
            engine.onTick(t);
        }

        if (engine.getCandleManager().getCount() <= 1) {
            throw new AssertionError("Candles not generated!");
        }

        // Test manual orders
        engine.reverseToLong(200.0, "Long Test");
        if (engine.getPosition() != 1) throw new AssertionError("Position should be 1 (Long)");

        engine.reverseToShort(215.0, "Short Test");
        if (engine.getPosition() != -1) throw new AssertionError("Position should be -1 (Short)");
        if (engine.getTotalProfit() != 15) throw new AssertionError("Profit should be +15, got: " + engine.getTotalProfit());

        engine.goFlat(210.0, "Flat Test");
        if (engine.getPosition() != 0) throw new AssertionError("Position should be 0 (Flat)");
        if (engine.getTotalProfit() != 20) throw new AssertionError("Profit should be +20, got: " + engine.getTotalProfit());

        System.out.println("OK (Candles generated, signals processed, P&L verified)");
    }

    private static void testGeneticOptimizer() {
        System.out.print("[4/4] Testing Genetic Algorithm Optimizer... ");
        List<Tick> ticks = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            double price = 1000.0 + Math.sin(i * 0.15) * 50.0;
            Tick t = new Tick(i, "11:00:" + String.format("%02d", i % 60), price, price + 1, price - 1);
            t.setDeltaVolume(5);
            t.setTotalVolume((i + 1) * 5);
            ticks.add(t);
        }

        GeneticOptimizer optimizer = new GeneticOptimizer(ticks, 15, 3, 0.15, null);
        List<Chromosome> results = optimizer.runOptimization();

        if (results.isEmpty()) throw new AssertionError("GA returned empty chromosome list");
        Chromosome best = results.get(0);
        if (best == null) throw new AssertionError("GA best chromosome is null");

        System.out.println("OK (Optimized 15 chromosomes over 3 generations, best profit: " + best.getProfit() + ")");
    }
}
