package it.pik.mmst.engine;

import it.pik.mmst.model.Candle;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.Trade;

/**
 * Listener interface for trading events emitted by the TradingEngine.
 */
public interface TradingEngineListener {

    void onTickProcessed(Tick tick, Candle candle, double cForecast, double supertrend);

    void onCandleClosed(Candle closedCandle, Candle newCandle);

    void onPositionChanged(int newPosition, double executedPrice, String reason);

    void onTradeExecuted(Trade trade);
}
