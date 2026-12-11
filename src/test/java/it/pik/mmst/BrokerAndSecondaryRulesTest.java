package it.pik.mmst;

import it.pik.mmst.broker.*;
import it.pik.mmst.engine.SecondaryStrategyEvaluator;
import it.pik.mmst.engine.TradingEngine;
import it.pik.mmst.engine.TradingPlanciaMetrics;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.CandleType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class BrokerAndSecondaryRulesTest {

    @Test
    public void testBrokerManagerPaperDispatchAndSimulationGuard() throws Exception {
        BrokerManager manager = new BrokerManager();
        manager.configure(BrokerType.PAPER, "Sim101", "MES 03-27", 2, false);
        manager.connect();
        assertTrue(manager.isConnected());

        // Should skip routing when in simulation and routeInSimulation=false
        assertNull(manager.dispatchPositionChange(0, 1, 5100.0, true));
        assertTrue(manager.getOrderHistory().isEmpty());

        // Real-time routing should dispatch PLACE BUY -> REVERSE SELL -> CLOSE BUY
        BrokerOrderRecord openRec = manager.dispatchPositionChange(0, 1, 5100.0, false);
        assertNotNull(openRec);
        assertTrue(openRec.accepted());
        assertEquals("PLACE", openRec.command());
        assertEquals("BUY", openRec.action());
        assertEquals(2, openRec.quantity());

        BrokerOrderRecord revRec = manager.dispatchPositionChange(1, -1, 5110.0, false);
        assertNotNull(revRec);
        assertEquals("REVERSE", revRec.command());
        assertEquals("SELL", revRec.action());

        BrokerOrderRecord flatRec = manager.dispatchPositionChange(-1, 0, 5105.0, false);
        assertNotNull(flatRec);
        assertEquals("CLOSE", flatRec.command());
        assertEquals("BUY", flatRec.action());

        assertEquals(3, manager.getOrderHistory().size());

        manager.disconnect();
        assertFalse(manager.isConnected());
    }

    @Test
    public void testTradingPlanciaMetricsAndSecondaryRulesIntegration() {
        TradingStrategyConfig cfg = new TradingStrategyConfig();
        cfg.setCandleSize(5.0);
        cfg.setCandleType(CandleType.TICK);
        cfg.setcPeriods(4);
        cfg.setSupertrendPeriods(4);
        cfg.setSupertrendMult(1.5);
        cfg.setThermometerStep(5.0);
        cfg.setEclissiEnabled(true);
        cfg.setSpvEnabled(true);
        cfg.setSpv8Enabled(true);
        cfg.setS3pEnabled(true);
        cfg.setScEnabled(true);
        cfg.setTeamEnabled(true);

        TradingEngine engine = new TradingEngine(cfg);
        List<String> reasons = new ArrayList<>();
        engine.addListener(new it.pik.mmst.engine.TradingEngineListener() {
            @Override
            public void onTickProcessed(Tick tick, it.pik.mmst.model.Candle candle, double cForecast, double supertrend) {}
            @Override
            public void onCandleClosed(it.pik.mmst.model.Candle closedCandle, it.pik.mmst.model.Candle newCandle) {}
            @Override
            public void onPositionChanged(int newPosition, double executedPrice, String reason) { reasons.add(reason); }
            @Override
            public void onTradeExecuted(it.pik.mmst.model.Trade trade) {}
        });

        for (int i = 0; i < 100; i++) {
            double price = 24000.0 + Math.sin(i * 0.25) * 60.0;
            Tick t = new Tick(i, "10:00:" + String.format("%02d", i % 60), price, 0, 0);
            t.setDeltaVolume(1);
            t.setTotalVolume(i + 1);
            engine.onTick(t);
        }

        TradingPlanciaMetrics m = engine.getPlanciaMetrics();
        assertNotNull(m);
        assertTrue(m.getTicksSinceTrade() >= 0);

        // Verify SecondaryStrategyEvaluator handles team consensus directly
        String teamRev = SecondaryStrategyEvaluator.evaluate(
                cfg, m, 1, 23900.0, -20, 10, -20,
                23950.0, 23960.0, 23970.0,
                23940.0, 23955.0, 23965.0
        );
        assertNotNull(teamRev);
        assertTrue(teamRev.contains("Team"));
    }
}
