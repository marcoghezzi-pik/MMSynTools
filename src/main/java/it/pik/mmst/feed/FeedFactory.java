package it.pik.mmst.feed;

import it.pik.mmst.db.TickRepository;
import it.pik.mmst.model.enums.ConnectionType;

/**
 * Factory class to instantiate MarketDataFeed instances based on ConnectionType.
 */
public final class FeedFactory {

    private FeedFactory() {
    }

    public static MarketDataFeed createFeed(ConnectionType type, TickRepository tickRepository) {
        return createFeed(type, tickRepository, "localhost", 9999);
    }

    public static MarketDataFeed createFeed(ConnectionType type, TickRepository tickRepository,
                                            String socketHost, int socketPort) {
        if (type == null) {
            type = ConnectionType.SIMULATION;
        }

        switch (type) {
            case PROREAL:
            case VISUAL_CHART_4:
            case VISUAL_CHART_5:
                return new WindowsDdeFeed(type);
            case NET_TRADER:
                return new SocketStreamFeed(socketHost, socketPort);
            case SIMULATION:
            default:
                return new SimulationFeed(tickRepository != null ? tickRepository : new TickRepository());
        }
    }
}
