package it.pik.mmst.analysis;

import it.pik.mmst.model.Trade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages executed and pending trades, ported from C++ CTradeManager.
 * Tracks trade executions, P&L accumulation, active trade status, and statistics.
 */
public class TradeManager {

    private final List<Trade> trades = new ArrayList<>();
    private Trade currentOpenTrade = null;
    private int totalProfit = 0;
    private int operationsCount = 0;

    public synchronized Trade openTrade(int tradeType, int apertureCandleId, double executedPrice, String symbol) {
        return openTrade(tradeType, apertureCandleId, executedPrice, symbol,
                Trade.UNDEF_VALUE, Trade.UNDEF_VALUE, Trade.UNDEF_VALUE);
    }

    public synchronized Trade openTrade(int tradeType, int apertureCandleId, double executedPrice, String symbol,
                                        double atr, double supertrend, double cForecast) {
        if (currentOpenTrade != null) {
            closeCurrentTrade(apertureCandleId, executedPrice);
        }

        int newId = trades.size();
        currentOpenTrade = new Trade(newId, tradeType, apertureCandleId, executedPrice);
        currentOpenTrade.setSymbol(symbol);
        currentOpenTrade.setBasePoint(executedPrice);
        currentOpenTrade.setPick(executedPrice);
        currentOpenTrade.setAtr(atr);
        currentOpenTrade.setSupertrend(supertrend);
        currentOpenTrade.setCForecast(cForecast);
        trades.add(currentOpenTrade);
        operationsCount++;
        return currentOpenTrade;
    }

    public synchronized void updateOpenTradeMetrics(double pick, int gainPick, int lossPick,
                                                    double atr, double supertrend, double cForecast) {
        if (currentOpenTrade == null) {
            return;
        }
        currentOpenTrade.setPick(pick);
        currentOpenTrade.setGainPick(gainPick);
        currentOpenTrade.setLossPick(lossPick);
        if (atr != Trade.UNDEF_VALUE) currentOpenTrade.setAtr(atr);
        if (supertrend != Trade.UNDEF_VALUE) currentOpenTrade.setSupertrend(supertrend);
        if (cForecast != Trade.UNDEF_VALUE) currentOpenTrade.setCForecast(cForecast);
    }

    public synchronized Trade closeCurrentTrade(int closureCandleId, double closurePrice) {
        if (currentOpenTrade == null) {
            return null;
        }

        int gainLoss = 0;
        if (currentOpenTrade.isLong()) {
            gainLoss = (int) Math.round(closurePrice - currentOpenTrade.getExecuted());
        } else if (currentOpenTrade.isShort()) {
            gainLoss = (int) Math.round(currentOpenTrade.getExecuted() - closurePrice);
        }

        double priceStep = currentOpenTrade.getExecuted() != Trade.UNDEF_VALUE
                ? closurePrice - currentOpenTrade.getExecuted()
                : 0.0;
        currentOpenTrade.close(closureCandleId, priceStep, closurePrice, gainLoss);
        totalProfit += gainLoss;

        Trade closedTrade = currentOpenTrade;
        currentOpenTrade = null;
        return closedTrade;
    }

    public synchronized Trade getCurrentOpenTrade() {
        return currentOpenTrade;
    }

    public synchronized boolean hasOpenPosition() {
        return currentOpenTrade != null;
    }

    public synchronized int getTotalProfit() {
        return totalProfit;
    }

    public synchronized int getOperationsCount() {
        return operationsCount;
    }

    public synchronized List<Trade> getAllTrades() {
        return Collections.unmodifiableList(new ArrayList<>(trades));
    }

    public synchronized Trade getLastTrade() {
        return trades.isEmpty() ? null : trades.get(trades.size() - 1);
    }

    public synchronized void reset() {
        trades.clear();
        currentOpenTrade = null;
        totalProfit = 0;
        operationsCount = 0;
    }
}
