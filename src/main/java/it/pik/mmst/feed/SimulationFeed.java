package it.pik.mmst.feed;

import it.pik.mmst.db.TickRepository;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.ConnectionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Market data feed backed by local SQLite historical ticks.
 */
public class SimulationFeed implements MarketDataFeed {

    private static final Logger logger = LoggerFactory.getLogger(SimulationFeed.class);

    private final TickRepository tickRepository;
    private final List<MarketDataListener> listeners = new ArrayList<>();
    private boolean connected = false;
    private String currentSymbol = "";
    private List<Tick> loadedTicks = new ArrayList<>();

    public SimulationFeed() {
        this(new TickRepository());
    }

    public SimulationFeed(TickRepository tickRepository) {
        this.tickRepository = tickRepository;
    }

    @Override
    public ConnectionType getConnectionType() {
        return ConnectionType.SIMULATION;
    }

    @Override
    public String getName() {
        return "SQLite Simulation Feed";
    }

    @Override
    public synchronized void connect(String symbol) throws Exception {
        String sym = symbol != null ? symbol : "DEFAULT";
        List<String> dates = tickRepository.getDistinctDates(sym);
        String sessionDate = !dates.isEmpty() ? dates.get(0) : "TODAY";
        connect(sym, sessionDate);
    }

    public synchronized void connect(String symbol, String sessionDate) throws Exception {
        this.currentSymbol = symbol != null ? symbol : "DEFAULT";
        String targetDate = (sessionDate != null && !sessionDate.isBlank()) ? sessionDate : "TODAY";

        this.loadedTicks = tickRepository.findBySymbolAndDate(currentSymbol, targetDate);
        this.connected = true;

        notifyStatus("Connected to SQLite Simulation for " + currentSymbol + " [" + targetDate + "] ("
                + loadedTicks.size() + " ticks)", true);
        logger.info("SimulationFeed connected to SQLite symbol: {} date: {} with {} ticks.",
                currentSymbol, targetDate, loadedTicks.size());
    }

    public List<String> getAvailableDates(String symbol) throws Exception {
        return tickRepository.getDistinctDates(symbol != null ? symbol : "DEFAULT");
    }

    @Override
    public synchronized void disconnect() {
        this.connected = false;
        notifyStatus("Disconnected from Simulation Feed", false);
        logger.info("SimulationFeed disconnected.");
    }

    @Override
    public synchronized boolean isConnected() {
        return connected;
    }

    public List<Tick> getLoadedTicks() {
        return loadedTicks;
    }

    @Override
    public void addListener(MarketDataListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    @Override
    public void removeListener(MarketDataListener listener) {
        listeners.remove(listener);
    }

    private void notifyStatus(String msg, boolean conn) {
        for (MarketDataListener l : listeners) {
            l.onStatusChanged(msg, conn);
        }
    }

    public void emitTick(Tick tick) {
        for (MarketDataListener l : listeners) {
            l.onTickReceived(tick);
        }
    }
}
