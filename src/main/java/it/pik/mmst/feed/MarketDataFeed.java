package it.pik.mmst.feed;

import it.pik.mmst.model.enums.ConnectionType;

/**
 * Common interface for market data feed providers (DDE, SQLite Simulation, Sockets, Broker APIs).
 */
public interface MarketDataFeed {

    ConnectionType getConnectionType();

    String getName();

    void connect(String symbol) throws Exception;

    void disconnect();

    boolean isConnected();

    void addListener(MarketDataListener listener);

    void removeListener(MarketDataListener listener);
}
