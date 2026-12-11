package it.pik.mmst.analysis;

import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.CandleType;
import it.pik.mmst.model.enums.MMType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * CandleManager ported from C++ CCandleManager.
 * Aggregates incoming ticks into candlesticks according to CandleType (Volume, Tick, EquiTick),
 * manages candlestick chain, and computes indicators (ATR, Supertrend, Sequence, Time Series Forecast).
 */
public class CandleManager {

    private final List<Candle> candles = new ArrayList<>();
    private final CandleType candleType;
    private final double candleSize;
    private double currentCandleAccumulator = 0.0;
    private int currentTickCount = 0;

    public CandleManager(CandleType candleType, double candleSize) {
        this.candleType = candleType != null ? candleType : CandleType.VOLUME;
        this.candleSize = candleSize > 0 ? candleSize : 100.0;
    }

    public synchronized Candle addTick(Tick tick) {
        if (tick == null || tick.isUndef()) {
            return null;
        }

        Candle currentCandle = getLastCandle();

        if (currentCandle == null) {
            // First candle
            currentCandle = new Candle(0, tick.getLastValue(), tick.getTime(), 0);
            currentCandle.setSymbol(tick.getSymbol());
            currentCandle.setCandleType(candleType);
            currentCandle.setVolumes(tick.getDeltaVolume());
            candles.add(currentCandle);
            currentCandleAccumulator = tick.getDeltaVolume();
            currentTickCount = 1;
            return currentCandle;
        }

        // Check if candle should be closed
        boolean shouldClose = false;
        if (candleType == CandleType.VOLUME) {
            currentCandleAccumulator += tick.getDeltaVolume();
            if (currentCandleAccumulator >= candleSize) {
                shouldClose = true;
            }
        } else if (candleType == CandleType.TICK) {
            currentTickCount++;
            if (currentTickCount >= candleSize) {
                shouldClose = true;
            }
        } else if (candleType == CandleType.EQUI_TICK) {
            currentCandleAccumulator += Math.abs(tick.getLastValue() - currentCandle.getAperture());
            if (currentCandleAccumulator >= candleSize) {
                shouldClose = true;
            }
        }

        currentCandle.updateLastValue(tick.getLastValue());
        currentCandle.setVolumes(currentCandle.getVolumes() + tick.getDeltaVolume());

        if (shouldClose) {
            currentCandle.setClosed(true);

            // Compute sequence based on previous candle
            Candle prevCandle = getPrevCandle(currentCandle);
            if (prevCandle != null) {
                currentCandle.calculateSequence(prevCandle.getClosure(), prevCandle.getSequence(),
                        prevCandle.isStYellow(), prevCandle.isStBlack());
            }

            // Create new candle
            int nextId = candles.size();
            Candle newCandle = new Candle(nextId, tick.getLastValue(), tick.getTime(), (int) tick.getId());
            newCandle.setSymbol(tick.getSymbol());
            newCandle.setCandleType(candleType);
            newCandle.setVolumes(0.0);
            candles.add(newCandle);

            currentCandleAccumulator = 0.0;
            currentTickCount = 0;
            return newCandle;
        }

        return currentCandle;
    }

    public synchronized double evaluateAtr(int periods) {
        if (periods <= 0 || candles.size() < periods) {
            return IndicatorUtils.UNDEF_VALUE;
        }

        double sum = 0.0;
        int count = 0;
        for (int i = candles.size() - 1; i >= 0 && count < periods; i--) {
            Candle c = candles.get(i);
            double h = c.getPickMax();
            double l = c.getPickMin();
            double tr = h - l;

            if (i > 0) {
                double prevClose = candles.get(i - 1).getClosure();
                tr = Math.max(tr, Math.abs(h - prevClose));
                tr = Math.max(tr, Math.abs(prevClose - l));
            }
            sum += tr;
            count++;
        }

        return count > 0 ? (sum / count) : IndicatorUtils.UNDEF_VALUE;
    }

    public synchronized double evaluateSupertrend(int periods, double multiplier) {
        double atr = evaluateAtr(periods);
        if (atr == IndicatorUtils.UNDEF_VALUE || candles.size() < periods) {
            return IndicatorUtils.UNDEF_VALUE;
        }

        Candle last = getLastCandle();
        if (last == null) return IndicatorUtils.UNDEF_VALUE;

        Candle prev = getPrevCandle(last);
        double median = last.getMedianPrice();
        double basicUpper = median + (multiplier * atr);
        double basicLower = median - (multiplier * atr);

        if (prev == null
                || prev.getUpperBand() == IndicatorUtils.UNDEF_VALUE
                || prev.getLowerBand() == IndicatorUtils.UNDEF_VALUE
                || prev.getSupertrend() == IndicatorUtils.UNDEF_VALUE) {
            last.setUpperBand(basicUpper);
            last.setLowerBand(basicLower);
            double st = (last.getClosure() >= median) ? basicLower : basicUpper;
            last.setSupertrend(st);
            return st;
        }

        double prevClose = prev.getClosure();
        double prevUpper = prev.getUpperBand();
        double prevLower = prev.getLowerBand();
        double prevST = prev.getSupertrend();

        double upperBand = (basicUpper < prevUpper || prevClose > prevUpper) ? basicUpper : prevUpper;
        double lowerBand = (basicLower > prevLower || prevClose < prevLower) ? basicLower : prevLower;

        double st = prevST;
        double close = last.getClosure();

        if (prevST == prevUpper && close <= upperBand) {
            st = upperBand;
        } else if (prevST == prevUpper && close > upperBand) {
            st = lowerBand;
        } else if (prevST == prevLower && close >= lowerBand) {
            st = lowerBand;
        } else if (prevST == prevLower && close < lowerBand) {
            st = upperBand;
        }

        last.setUpperBand(upperBand);
        last.setLowerBand(lowerBand);
        last.setSupertrend(st);
        return st;
    }

    public synchronized double evaluateCForecast(int periods, MMType mmType, double currentPrice) {
        if (periods <= 0 || candles.size() < periods) {
            return IndicatorUtils.UNDEF_VALUE;
        }

        Candle last = getLastCandle();
        double forecast = IndicatorUtils.UNDEF_VALUE;

        if (mmType == MMType.MME || mmType == MMType.DEMA) {
            Candle prev = getPrevCandle(last);
            if (prev == null) return IndicatorUtils.UNDEF_VALUE;

            double ema = prev.getClosure();
            for (int i = Math.max(0, candles.size() - periods); i < candles.size(); i++) {
                double cClose = candles.get(i).isClosed() ? candles.get(i).getClosure() : currentPrice;
                ema = IndicatorUtils.getEma(periods, ema, cClose);
            }
            if (mmType == MMType.DEMA && ema != IndicatorUtils.UNDEF_VALUE) {
                double emaOfEma = IndicatorUtils.getEma(periods, ema, ema);
                forecast = (ema * 2.0) - emaOfEma;
            } else {
                forecast = ema;
            }
        } else {
            // Time Series Forecast or Simple Moving Average
            int[] px = new int[periods];
            double[] py = new double[periods];

            int start = candles.size() - periods;
            for (int i = 0; i < periods; i++) {
                Candle c = candles.get(start + i);
                px[i] = c.getId();
                double o = c.getAperture();
                double cl = c.isClosed() ? c.getClosure() : currentPrice;
                double h = c.getPickMax();
                double l = c.getPickMin();
                py[i] = (o + cl + h + l) / 4.0;
            }

            if (mmType == MMType.SIMPLE) {
                double sum = 0.0;
                for (double v : py) {
                    sum += v;
                }
                forecast = sum / periods;
            } else {
                forecast = IndicatorUtils.getTimeSeriesForecast(candles.size() - 1, periods, px, py);
            }
        }

        if (last != null && forecast != IndicatorUtils.UNDEF_VALUE) {
            last.setCForecast(forecast);
        }
        return forecast;
    }

    public synchronized Candle getFirstCandle() {
        return candles.isEmpty() ? null : candles.get(0);
    }

    public synchronized Candle getLastCandle() {
        return candles.isEmpty() ? null : candles.get(candles.size() - 1);
    }

    public synchronized Candle getPrevCandle(Candle candle) {
        if (candle == null) return null;
        int idx = candles.indexOf(candle);
        return idx > 0 ? candles.get(idx - 1) : null;
    }

    public synchronized Candle getNextCandle(Candle candle) {
        if (candle == null) return null;
        int idx = candles.indexOf(candle);
        return (idx >= 0 && idx + 1 < candles.size()) ? candles.get(idx + 1) : null;
    }

    public synchronized Candle getCandle(int index) {
        if (index >= 0 && index < candles.size()) {
            return candles.get(index);
        }
        return null;
    }

    public synchronized int getCount() {
        return candles.size();
    }

    public synchronized List<Candle> getAllCandles() {
        return Collections.unmodifiableList(new ArrayList<>(candles));
    }

    public synchronized void removeAll() {
        candles.clear();
        currentCandleAccumulator = 0.0;
        currentTickCount = 0;
    }

    public CandleType getCandleType() {
        return candleType;
    }

    public double getCandleSize() {
        return candleSize;
    }
}
