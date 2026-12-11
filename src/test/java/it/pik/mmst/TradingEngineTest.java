package it.pik.mmst;

import it.pik.mmst.engine.TradingEngine;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.Trade;
import it.pik.mmst.model.enums.CandleType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TradingEngineTest {

    @Test
    public void testTradingEngineCandleAggregationAndSignals() {
        TradingStrategyConfig cfg = new TradingStrategyConfig();
        cfg.setCandleSize(10.0);
        cfg.setCandleType(CandleType.VOLUME);
        cfg.setcPeriods(5);
        cfg.setSupertrendPeriods(5);
        cfg.setSupertrendMult(2.0);

        TradingEngine engine = new TradingEngine(cfg);

        // Feed 30 rising ticks with volume = 2 each (should produce candles)
        for (int i = 0; i < 30; i++) {
            Tick t = new Tick(i, "10:00:" + String.format("%02d", i), 100.0 + (i * 2.0), 105.0, 102.0);
            t.setDeltaVolume(2);
            t.setTotalVolume((i + 1) * 2);
            engine.onTick(t);
        }

        assertTrue(engine.getCandleManager().getCount() > 1, "Candles should have formed");
        assertEquals(30, engine.getTicksManager().getCount(), "All 30 ticks should be stored");

        // Test manual position change
        engine.reverseToLong(160.0, "Test Long");
        assertEquals(1, engine.getPosition());
        assertEquals(160.0, engine.getExecuted(), 0.001);

        engine.reverseToShort(170.0, "Test Short");
        assertEquals(-1, engine.getPosition());
        assertEquals(170.0, engine.getExecuted(), 0.001);
        assertEquals(10, engine.getTotalProfit(), "Long trade from 160 to 170 should yield +10 pts");

        engine.goFlat(165.0, "Test Flat");
        assertEquals(0, engine.getPosition());
        assertEquals(15, engine.getTotalProfit(), "Short trade from 170 to 165 should yield +5 pts (total 15)");
        Trade lastTrade = engine.getTradeManager().getLastTrade();
        assertNotNull(lastTrade);
        assertEquals(-5.0, lastTrade.getRoofPriceStep(), 0.001);
    }

    @Test
    public void testOscillatingAutoSignalsAndMaxLossStop() {
        TradingStrategyConfig cfg = new TradingStrategyConfig();
        cfg.setCandleSize(5.0);
        cfg.setCandleType(CandleType.TICK);
        cfg.setcPeriods(5);
        cfg.setSupertrendPeriods(4);
        cfg.setSupertrendMult(1.5);
        cfg.setMaxLoss(30);

        TradingEngine engine = new TradingEngine(cfg);
        for (int i = 0; i < 80; i++) {
            double price = 1000.0 + Math.sin(i * 0.25) * 40.0;
            Tick t = new Tick(i, "10:00:" + String.format("%02d", i % 60), price, 0, 0);
            t.setDeltaVolume(1);
            t.setTotalVolume(i + 1);
            engine.onTick(t);
        }

        assertTrue(engine.getOperationsCount() >= 1, "Oscillating series should trigger auto signals");

        // Trigger MaxLoss stop explicitly
        engine.reset();
        cfg.setMaxLoss(20);
        engine.reverseToLong(1000.0, "Manual Entry");
        Tick drop = new Tick(100, "11:00:00", 970.0, 0, 0);
        drop.setDeltaVolume(1);
        drop.setTotalVolume(1);
        engine.onTick(drop);

        assertTrue(engine.isMaxLostTriggered());
        assertTrue(engine.isStopped());
        assertEquals(0, engine.getPosition());
    }
}
