package it.pik.mmst.feed;

import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.ConnectionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Modern TCP Socket streaming feed for real-time market data ticks.
 * Receives line-delimited ticks formatted as: time,lastValue,totalVolume
 */
public class SocketStreamFeed implements MarketDataFeed {

    private static final Logger logger = LoggerFactory.getLogger(SocketStreamFeed.class);
    private static final int CONNECT_TIMEOUT_MS = 5000;

    private final String host;
    private final int port;
    private final List<MarketDataListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean connected = new AtomicBoolean(false);

    private Socket socket;
    private Thread readThread;
    private long tickIdCounter = 1;

    public SocketStreamFeed() {
        this("localhost", 9999);
    }

    public SocketStreamFeed(String host, int port) {
        this.host = (host != null && !host.isBlank()) ? host.trim() : "localhost";
        this.port = port > 0 ? port : 9999;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    @Override
    public ConnectionType getConnectionType() {
        return ConnectionType.NET_TRADER;
    }

    @Override
    public String getName() {
        return "TCP Socket Stream Feed (" + host + ":" + port + ")";
    }

    @Override
    public synchronized void connect(String symbol) throws Exception {
        logger.info("Connecting to TCP Socket Feed at {}:{} for symbol {}...", host, port, symbol);
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        connected.set(true);

        readThread = new Thread(() -> listenLoop(symbol), "socket-feed-listener");
        readThread.setDaemon(true);
        readThread.start();

        notifyStatus("Connected to TCP Stream Feed at " + host + ":" + port, true);
    }

    private void listenLoop(String symbol) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            String line;
            while (connected.get() && (line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                // Expected CSV format: time,price,volume
                String[] parts = line.split("[,;]");
                if (parts.length >= 2) {
                    try {
                        String time = parts[0].trim();
                        double price = Double.parseDouble(parts[1].trim());
                        int vol = parts.length > 2 ? Integer.parseInt(parts[2].trim()) : 0;

                        Tick tick = new Tick();
                        tick.setId(tickIdCounter++);
                        tick.setSymbol(symbol);
                        tick.setTime(time);
                        tick.setLastValue(price);
                        tick.setTotalVolume(vol);

                        for (MarketDataListener l : listeners) {
                            l.onTickReceived(tick);
                        }
                    } catch (Exception parseEx) {
                        logger.warn("Skipping malformed socket line: {}", line);
                    }
                }
            }
        } catch (Exception e) {
            if (connected.get()) {
                logger.error("Error reading from socket feed", e);
                notifyError("Socket feed read error: " + e.getMessage(), e);
                disconnect();
            }
        }
    }

    @Override
    public synchronized void disconnect() {
        if (connected.compareAndSet(true, false)) {
            try {
                if (socket != null && !socket.isClosed()) {
                    socket.close();
                }
            } catch (Exception ignored) {
            }
            notifyStatus("Disconnected from Socket Stream Feed", false);
        }
    }

    @Override
    public boolean isConnected() {
        return connected.get();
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

    private void notifyError(String err, Throwable t) {
        for (MarketDataListener l : listeners) {
            l.onError(err, t);
        }
    }
}
