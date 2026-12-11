package it.pik.mmst;

import it.pik.mmst.analysis.CandleManager;
import it.pik.mmst.analysis.IndicatorUtils;
import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.CandleType;
import it.pik.mmst.model.enums.MMType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class IndicatorTest {

    @Test
    public void testLinearRegressionAndSlope() {
        int[] x = new int[]{1, 2, 3, 4, 5};
        double[] y = new double[]{10.0, 20.0, 30.0, 40.0, 50.0};

        double slope = IndicatorUtils.getLinearRegressionSlope(5, x, y);
        assertEquals(10.0, slope, 0.001);

        double indicatorAt6 = IndicatorUtils.getLinearRegressionIndicator(6, 5, x, y);
        assertEquals(60.0, indicatorAt6, 0.001);

        double forecastAt5 = IndicatorUtils.getTimeSeriesForecast(5, 5, x, y);
        assertEquals(60.0, forecastAt5, 0.001);
    }

    @Test
    public void testEmaCalculation() {
        int periods = 9;
        double prevEma = 100.0;
        double refValue = 110.0;

        // alpha = 2 / 10 = 0.2
        // ema = (110 * 0.2) + (100 * 0.8) = 22 + 80 = 102
        double ema = IndicatorUtils.getEma(periods, prevEma, refValue);
        assertEquals(102.0, ema, 0.001);
    }

    @Test
    public void testTimeFormatting() {
        String formatted = IndicatorUtils.fromMidnightSecondsToTime(3665);
        assertEquals("01:01:05", formatted);

        long seconds = IndicatorUtils.parseTimeToSeconds("01:01:05");
        assertEquals(3665, seconds);
    }

    @Test
    public void testSimpleMovingAverageAndSupertrendInit() {
        CandleManager cm = new CandleManager(CandleType.TICK, 1.0);
        double[] prices = new double[]{100.0, 110.0, 120.0, 130.0};
        for (int i = 0; i < prices.length; i++) {
            Tick t = new Tick(i, "09:00:0" + i, prices[i], 0, 0);
            t.setDeltaVolume(1);
            cm.addTick(t);
        }

        double sma = cm.evaluateCForecast(3, MMType.SIMPLE, 130.0);
        assertNotEquals(IndicatorUtils.UNDEF_VALUE, sma);
        Candle last = cm.getLastCandle();
        assertEquals(sma, last.getCForecast(), 0.001);

        double st = cm.evaluateSupertrend(3, 2.0);
        assertNotEquals(IndicatorUtils.UNDEF_VALUE, st);
        assertTrue(st < 130.0, "Bullish initial Supertrend on rising prices should lie below price");
    }
}
