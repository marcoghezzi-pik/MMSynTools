package it.pik.mmst.engine;

import it.pik.mmst.analysis.CandleManager;
import it.pik.mmst.analysis.IndicatorUtils;
import it.pik.mmst.analysis.TicksManager;
import it.pik.mmst.analysis.TradeManager;
import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.Trade;
import it.pik.mmst.model.enums.TradingType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Core trading execution engine ported from C++ CTrading and CMonitorDDEDlg.
 * Processes real-time or simulated ticks, manages candles and indicators,
 * determines entry/exit/reverse signals (Supertrend, Antico, Eclissi, SPV),
 * tracks open position and accumulated profit/loss.
 */
public class TradingEngine {

    private static final Logger logger = LoggerFactory.getLogger(TradingEngine.class);

    private final TradingStrategyConfig config;
    private final TicksManager ticksManager = new TicksManager();
    private final TradeManager tradeManager = new TradeManager();
    private final TradingPlanciaMetrics planciaMetrics = new TradingPlanciaMetrics();

    private CandleManager candleManager;
    private CandleManager doubleCandleManager;
    private CandleManager trixCandleManager;

    private TradingType tradingType = TradingType.REAL_TIME;
    private final List<TradingEngineListener> listeners = new ArrayList<>();

    // Position State: 0 = Flat, 1 = Long, -1 = Short
    private int position = 0;
    private double executed = IndicatorUtils.UNDEF_VALUE;
    private double basePoint = IndicatorUtils.UNDEF_VALUE;
    private double prevBasePoint = IndicatorUtils.UNDEF_VALUE;
    private double pick = IndicatorUtils.UNDEF_VALUE;

    private double cForecast = IndicatorUtils.UNDEF_VALUE;
    private double prevCForecast = IndicatorUtils.UNDEF_VALUE;
    private double doubleCForecast = IndicatorUtils.UNDEF_VALUE;
    private double trixCForecast = IndicatorUtils.UNDEF_VALUE;

    private double supertrend = IndicatorUtils.UNDEF_VALUE;
    private double prevSupertrend = IndicatorUtils.UNDEF_VALUE;
    private double doubleSupertrend = IndicatorUtils.UNDEF_VALUE;
    private double trixSupertrend = IndicatorUtils.UNDEF_VALUE;
    private double atr = IndicatorUtils.UNDEF_VALUE;
    private double prevLastValue = IndicatorUtils.UNDEF_VALUE;

    private boolean preallarmeAntico = false;
    private boolean preallarmeEclissi = false;
    private boolean maxLostTriggered = false;
    private boolean stopped = false;

    private int pendingReverseDirection = 0;
    private int pendingReverseTicks = 0;

    private int gain = 0;
    private int gainPick = 0;
    private int lossPick = 0;
    private int lossPickOverall = 0;

    public TradingEngine(TradingStrategyConfig config) {
        this.config = config != null ? config : new TradingStrategyConfig();
        initManagers();
    }

    private void initManagers() {
        this.candleManager = new CandleManager(config.getCandleType(), config.getCandleSize());
        this.doubleCandleManager = new CandleManager(config.getCandleType(), config.getDoubleCandleSize());
        this.trixCandleManager = new CandleManager(config.getCandleType(), config.getTrixCandleSize());
    }

    public synchronized void reset() {
        ticksManager.removeAll();
        tradeManager.reset();
        planciaMetrics.reset();
        initManagers();
        position = 0;
        executed = IndicatorUtils.UNDEF_VALUE;
        basePoint = IndicatorUtils.UNDEF_VALUE;
        prevBasePoint = IndicatorUtils.UNDEF_VALUE;
        pick = IndicatorUtils.UNDEF_VALUE;
        cForecast = IndicatorUtils.UNDEF_VALUE;
        prevCForecast = IndicatorUtils.UNDEF_VALUE;
        doubleCForecast = IndicatorUtils.UNDEF_VALUE;
        trixCForecast = IndicatorUtils.UNDEF_VALUE;
        supertrend = IndicatorUtils.UNDEF_VALUE;
        prevSupertrend = IndicatorUtils.UNDEF_VALUE;
        doubleSupertrend = IndicatorUtils.UNDEF_VALUE;
        trixSupertrend = IndicatorUtils.UNDEF_VALUE;
        atr = IndicatorUtils.UNDEF_VALUE;
        prevLastValue = IndicatorUtils.UNDEF_VALUE;
        preallarmeAntico = false;
        preallarmeEclissi = false;
        maxLostTriggered = false;
        stopped = false;
        pendingReverseDirection = 0;
        pendingReverseTicks = 0;
        gain = 0;
        gainPick = 0;
        lossPick = 0;
        lossPickOverall = 0;
    }

    /**
     * Reinitializes candle managers when strategy parameters change before a new run.
     */
    public synchronized void applyConfigAndReset() {
        reset();
    }

    /**
     * Main event entry point for every tick (ported from CMonitorDDEDlg::Event and CTrading::NewEvent).
     */
    public synchronized boolean onTick(Tick tick) {
        if (tick == null || tick.isUndef() || stopped) {
            return false;
        }

        ticksManager.addTick(tick);
        double lastValue = tick.getLastValue();

        // 1. Process candles
        Candle prevLastCandle = candleManager.getLastCandle();
        boolean hadPrev = prevLastCandle != null && prevLastCandle.isClosed();

        Candle candle = candleManager.addTick(tick);
        doubleCandleManager.addTick(tick);
        trixCandleManager.addTick(tick);

        if (candle != null && candle.isClosed() && !hadPrev) {
            notifyCandleClosed(prevLastCandle, candle);
        }

        // 2. Evaluate Indicators
        this.prevSupertrend = this.supertrend;
        this.prevCForecast = this.cForecast;

        this.supertrend = candleManager.evaluateSupertrend(config.getSupertrendPeriods(), config.getSupertrendMult());
        this.atr = candleManager.evaluateAtr(config.getSupertrendPeriods());
        this.cForecast = candleManager.evaluateCForecast(config.getcPeriods(), config.getMmType(), lastValue);
        this.doubleCForecast = doubleCandleManager.evaluateCForecast(config.getDoubleCPeriods(), config.getMmType(), lastValue);
        this.trixCForecast = trixCandleManager.evaluateCForecast(config.getTrixCPeriods(), config.getMmType(), lastValue);
        this.doubleSupertrend = doubleCandleManager.evaluateSupertrend(config.getSupertrendPeriods(), config.getSupertrendMult());
        this.trixSupertrend = trixCandleManager.evaluateSupertrend(config.getSupertrendPeriods(), config.getSupertrendMult());

        // Store forecast back in tick and candle for logging, chart & database
        tick.setCForecast(cForecast);
        tick.setDoubleCForecast(doubleCForecast);
        if (candle != null && cForecast != IndicatorUtils.UNDEF_VALUE) {
            candle.setCForecast(cForecast);
        }

        // 3. Evaluate Running Gains, Picks & Plancia Metrics
        evaluateGainsAndPicks(lastValue);
        planciaMetrics.update(position, lastValue, basePoint, pick,
                supertrend, config.getThermometerStep(), gain, gainPick);

        // 4. Check MaxLoss safety stop (ported from CTrading::CheckMaxLost)
        if (checkMaxLost(lastValue)) {
            this.prevLastValue = lastValue;
            notifyTickProcessed(tick, candle);
            return true;
        }

        // 5. Check Reverse and Signal logic
        boolean positionChanged = false;
        if (config.isAutoTradingEnabled() && !maxLostTriggered) {
            positionChanged = checkAndExecuteSignals(lastValue, candle);
        }

        this.prevLastValue = lastValue;

        // 6. Notify listeners
        notifyTickProcessed(tick, candle);

        return positionChanged;
    }

    private void evaluateGainsAndPicks(double currentPrice) {
        if (position == 0 || executed == IndicatorUtils.UNDEF_VALUE) {
            gain = 0;
            return;
        }

        if (position == 1) { // Long
            gain = (int) Math.round(currentPrice - executed);
            if (pick == IndicatorUtils.UNDEF_VALUE || currentPrice > pick) {
                pick = currentPrice;
            }
        } else if (position == -1) { // Short
            gain = (int) Math.round(executed - currentPrice);
            if (pick == IndicatorUtils.UNDEF_VALUE || currentPrice < pick) {
                pick = currentPrice;
            }
        }

        if (gain > gainPick) {
            gainPick = gain;
        }
        if (gain < lossPick) {
            lossPick = gain;
        }
        if (gain < lossPickOverall) {
            lossPickOverall = gain;
        }

        tradeManager.updateOpenTradeMetrics(pick, gainPick, lossPick, atr, supertrend, cForecast);
    }

    private boolean checkMaxLost(double currentPrice) {
        int maxLoss = config.getMaxLoss();
        if (maxLoss <= 0 || maxLostTriggered) {
            return false;
        }
        int effectiveProfit = tradeManager.getTotalProfit() + gain;
        if (effectiveProfit < -maxLoss) {
            maxLostTriggered = true;
            stopped = true;
            logger.warn("MaxLoss threshold (-{}) breached (effective profit={}). Closing position and stopping engine.",
                    maxLoss, effectiveProfit);
            if (position != 0) {
                goFlat(currentPrice, "MaxLoss Stop");
            }
            return true;
        }
        return false;
    }

    private boolean checkAndExecuteSignals(double currentPrice, Candle candle) {
        if (candle == null) return false;

        int desiredDirection = 0;
        String signalReason = null;

        // 1. Supertrend crossing logic (requires valid previous state so initialization never fires a false cross)
        if (supertrend != IndicatorUtils.UNDEF_VALUE && prevSupertrend != IndicatorUtils.UNDEF_VALUE
                && prevLastValue != IndicatorUtils.UNDEF_VALUE) {
            boolean crossedAbove = prevLastValue <= prevSupertrend && currentPrice > supertrend;
            boolean crossedBelow = prevLastValue >= prevSupertrend && currentPrice < supertrend;

            if (position <= 0 && crossedAbove) {
                if (isMultiTimeframeAligned(1, currentPrice)) {
                    desiredDirection = 1;
                    signalReason = "Supertrend Bullish Cross";
                }
            } else if (position >= 0 && crossedBelow) {
                if (isMultiTimeframeAligned(-1, currentPrice)) {
                    desiredDirection = -1;
                    signalReason = "Supertrend Bearish Cross";
                }
            }
        }

        // 2. Antico & Eclissi reverse conditions (based on forecast divergence and ds1/ds3 thresholds)
        if (desiredDirection == 0 && cForecast != IndicatorUtils.UNDEF_VALUE
                && basePoint != IndicatorUtils.UNDEF_VALUE && position != 0) {
            double delta = currentPrice - basePoint;
            double forecastDelta = currentPrice - cForecast;

            if (position == 1 && delta < -config.getDs3()) {
                preallarmeAntico = true;
                if (forecastDelta < -config.getDs1()) {
                    desiredDirection = -1;
                    signalReason = "Antico Reverse Bearish";
                }
            } else if (position == -1 && delta > config.getDs3()) {
                preallarmeAntico = true;
                if (forecastDelta > config.getDs1()) {
                    desiredDirection = 1;
                    signalReason = "Antico Reverse Bullish";
                }
            }

            // Eclissi pre-alarm & reversal on sharp pullback from gainPick
            if (desiredDirection == 0 && gainPick >= 10 && (gainPick - gain) >= Math.max(5, config.getDs3() * 2.0)) {
                preallarmeEclissi = true;
                if (prevCForecast != IndicatorUtils.UNDEF_VALUE) {
                    if (position == 1 && currentPrice < cForecast && cForecast < prevCForecast) {
                        desiredDirection = -1;
                        signalReason = "Eclissi Drawdown Reverse Bearish";
                    } else if (position == -1 && currentPrice > cForecast && cForecast > prevCForecast) {
                        desiredDirection = 1;
                        signalReason = "Eclissi Drawdown Reverse Bullish";
                    }
                }
            }

            // Secondary MonitorDDE rules (Eclissi Plancia, SPV, S3P, SC, Team)
            if (desiredDirection == 0) {
                String secReason = SecondaryStrategyEvaluator.evaluate(
                        config, planciaMetrics, position, currentPrice, gain, gainPick, lossPick,
                        cForecast, doubleCForecast, trixCForecast,
                        supertrend, doubleSupertrend, trixSupertrend);
                if (secReason != null) {
                    desiredDirection = -position;
                    signalReason = secReason;
                }
            }
        }

        if (desiredDirection == 0) {
            pendingReverseDirection = 0;
            pendingReverseTicks = 0;
            return false;
        }

        // Optional reverse delay confirmation (ported from reverseConDelay / reverseDelayTicks)
        if (config.isReverseConDelay() && config.getReverseDelayTicks() > 0) {
            if (pendingReverseDirection == desiredDirection) {
                pendingReverseTicks++;
            } else {
                pendingReverseDirection = desiredDirection;
                pendingReverseTicks = 1;
            }
            if (pendingReverseTicks < config.getReverseDelayTicks()) {
                return false;
            }
            pendingReverseDirection = 0;
            pendingReverseTicks = 0;
        }

        return desiredDirection == 1
                ? reverseToLong(currentPrice, signalReason)
                : reverseToShort(currentPrice, signalReason);
    }

    private boolean isMultiTimeframeAligned(int targetDirection, double currentPrice) {
        if (!config.isUseMultiTimeframeFilter()) {
            return true;
        }
        if (doubleCForecast != IndicatorUtils.UNDEF_VALUE) {
            if (targetDirection == 1 && currentPrice < doubleCForecast) return false;
            if (targetDirection == -1 && currentPrice > doubleCForecast) return false;
        }
        if (trixSupertrend != IndicatorUtils.UNDEF_VALUE) {
            if (targetDirection == 1 && currentPrice < trixSupertrend) return false;
            if (targetDirection == -1 && currentPrice > trixSupertrend) return false;
        }
        return true;
    }

    public synchronized boolean reverseToLong(double price, String reason) {
        if (position == 1) {
            return false;
        }
        int candleId = candleManager.getLastCandle() != null ? candleManager.getLastCandle().getId() : 0;
        if (position != 0) {
            tradeManager.closeCurrentTrade(candleId, price);
        }
        prevBasePoint = basePoint;
        position = 1;
        executed = price;
        basePoint = price;
        pick = price;
        gain = 0;
        gainPick = 0;
        lossPick = 0;
        preallarmeAntico = false;
        preallarmeEclissi = false;
        planciaMetrics.resetTradeFlags();

        Trade trade = tradeManager.openTrade(1, candleId, price, config.getSymbol(), atr, supertrend, cForecast);
        notifyPositionChanged(position, price, reason);
        notifyTradeExecuted(trade);
        return true;
    }

    public synchronized boolean reverseToShort(double price, String reason) {
        if (position == -1) {
            return false;
        }
        int candleId = candleManager.getLastCandle() != null ? candleManager.getLastCandle().getId() : 0;
        if (position != 0) {
            tradeManager.closeCurrentTrade(candleId, price);
        }
        prevBasePoint = basePoint;
        position = -1;
        executed = price;
        basePoint = price;
        pick = price;
        gain = 0;
        gainPick = 0;
        lossPick = 0;
        preallarmeAntico = false;
        preallarmeEclissi = false;
        planciaMetrics.resetTradeFlags();

        Trade trade = tradeManager.openTrade(-1, candleId, price, config.getSymbol(), atr, supertrend, cForecast);
        notifyPositionChanged(position, price, reason);
        notifyTradeExecuted(trade);
        return true;
    }

    public synchronized boolean goFlat(double price, String reason) {
        if (position == 0) return false;
        int candleId = candleManager.getLastCandle() != null ? candleManager.getLastCandle().getId() : 0;
        Trade trade = tradeManager.closeCurrentTrade(candleId, price);
        position = 0;
        executed = IndicatorUtils.UNDEF_VALUE;
        gain = 0;
        planciaMetrics.resetTradeFlags();
        notifyPositionChanged(0, price, reason);
        if (trade != null) {
            notifyTradeExecuted(trade);
        }
        return true;
    }

    public void addListener(TradingEngineListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(TradingEngineListener listener) {
        listeners.remove(listener);
    }

    private void notifyTickProcessed(Tick tick, Candle candle) {
        for (TradingEngineListener l : listeners) {
            l.onTickProcessed(tick, candle, cForecast, supertrend);
        }
    }

    private void notifyCandleClosed(Candle closed, Candle newCandle) {
        for (TradingEngineListener l : listeners) {
            l.onCandleClosed(closed, newCandle);
        }
    }

    private void notifyPositionChanged(int newPos, double price, String reason) {
        for (TradingEngineListener l : listeners) {
            l.onPositionChanged(newPos, price, reason);
        }
    }

    private void notifyTradeExecuted(Trade trade) {
        for (TradingEngineListener l : listeners) {
            l.onTradeExecuted(trade);
        }
    }

    // Getters
    public TradingStrategyConfig getConfig() {
        return config;
    }

    public int getPosition() {
        return position;
    }

    public double getExecuted() {
        return executed;
    }

    public int getGain() {
        return gain;
    }

    public int getTotalProfit() {
        return tradeManager.getTotalProfit();
    }

    public int getOperationsCount() {
        return tradeManager.getOperationsCount();
    }

    public double getCForecast() {
        return cForecast;
    }

    public double getDoubleCForecast() {
        return doubleCForecast;
    }

    public double getTrixCForecast() {
        return trixCForecast;
    }

    public double getSupertrend() {
        return supertrend;
    }

    public double getDoubleSupertrend() {
        return doubleSupertrend;
    }

    public double getTrixSupertrend() {
        return trixSupertrend;
    }

    public double getAtr() {
        return atr;
    }

    public int getGainPick() {
        return gainPick;
    }

    public int getLossPick() {
        return lossPick;
    }

    public int getLossPickOverall() {
        return lossPickOverall;
    }

    public boolean isPreallarmeAntico() {
        return preallarmeAntico;
    }

    public boolean isPreallarmeEclissi() {
        return preallarmeEclissi;
    }

    public boolean isMaxLostTriggered() {
        return maxLostTriggered;
    }

    public CandleManager getCandleManager() {
        return candleManager;
    }

    public CandleManager getDoubleCandleManager() {
        return doubleCandleManager;
    }

    public CandleManager getTrixCandleManager() {
        return trixCandleManager;
    }

    public TradingPlanciaMetrics getPlanciaMetrics() {
        return planciaMetrics;
    }

    public TicksManager getTicksManager() {
        return ticksManager;
    }

    public TradeManager getTradeManager() {
        return tradeManager;
    }

    public TradingType getTradingType() {
        return tradingType;
    }

    public void setTradingType(TradingType tradingType) {
        this.tradingType = tradingType;
    }

    public boolean isStopped() {
        return stopped;
    }

    public void setStopped(boolean stopped) {
        this.stopped = stopped;
    }
}
