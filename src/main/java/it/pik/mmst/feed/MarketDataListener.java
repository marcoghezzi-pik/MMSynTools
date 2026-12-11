package it.pik.mmst.feed;

import it.pik.mmst.model.Tick;

/**
 * Callback listener interface for incoming market data ticks and feed status events.
 */
public interface MarketDataListener {

    void onTickReceived(Tick tick);

    void onStatusChanged(String statusMessage, boolean connected);

    void onError(String errorMessage, Throwable throwable);
}
