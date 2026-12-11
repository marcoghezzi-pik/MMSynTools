package it.pik.mmst.broker;

import com.sun.jna.Native;
import com.sun.jna.win32.StdCallLibrary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * JNA native order execution bridge for NinjaTrader Direct API (NtDirect.dll),
 * ported from C++ CTrading::NinjaFlat/NinjaLong/NinjaShort/NinjaReverse.
 */
public class NinjaTraderOrderBridge implements BrokerOrderBridge {

    private static final Logger logger = LoggerFactory.getLogger(NinjaTraderOrderBridge.class);

    public interface NtDirectLibrary extends StdCallLibrary {
        int Connected(int showMessage);

        int Command(String command, String account, String instrument, String action,
                    int quantity, String orderType, double limitPrice, double stopPrice,
                    String timeInForce, String oco, String orderId, String template, String strategy);

        int SubscribeMarketData(String instrument);

        int UnsubscribeMarketData(String instrument);
    }

    private final String libraryNameOrPath;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private NtDirectLibrary ntDirect;
    private String subscribedInstrument;

    public NinjaTraderOrderBridge() {
        this("NtDirect");
    }

    public NinjaTraderOrderBridge(String libraryNameOrPath) {
        this.libraryNameOrPath = (libraryNameOrPath != null && !libraryNameOrPath.isBlank())
                ? libraryNameOrPath.trim()
                : "NtDirect";
    }

    @Override
    public BrokerType getBrokerType() {
        return BrokerType.NINJA_TRADER;
    }

    @Override
    public String getName() {
        return "NinjaTrader (" + libraryNameOrPath + ")";
    }

    @Override
    public boolean isConnected() {
        if (!connected.get() || ntDirect == null) {
            return false;
        }
        try {
            return ntDirect.Connected(0) == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public synchronized void connect() throws Exception {
        boolean isWindows = System.getProperty("os.name").toLowerCase().contains("win");
        if (!isWindows) {
            throw new UnsupportedOperationException("NinjaTrader NtDirect.dll is only supported on Windows.");
        }

        try {
            ntDirect = Native.load(libraryNameOrPath, NtDirectLibrary.class);
        } catch (UnsatisfiedLinkError e) {
            throw new IllegalStateException("Could not load '" + libraryNameOrPath
                    + "' (ensure NtDirect.dll matching JVM architecture is on PATH or java.library.path).", e);
        }

        int status = ntDirect.Connected(0);
        if (status != 0) {
            throw new IllegalStateException("NinjaTrader ATI is not connected (Connected(0) returned " + status
                    + "). Ensure NinjaTrader is running with Automated Trading Interface enabled.");
        }

        connected.set(true);
        logger.info("Connected to NinjaTrader via {}.", libraryNameOrPath);
    }

    @Override
    public synchronized void disconnect() {
        if (ntDirect != null && subscribedInstrument != null && !subscribedInstrument.isBlank()) {
            try {
                ntDirect.UnsubscribeMarketData(subscribedInstrument);
            } catch (Throwable ignored) {
            }
            subscribedInstrument = null;
        }
        connected.set(false);
        logger.info("Disconnected from NinjaTraderOrderBridge.");
    }

    public synchronized boolean subscribeMarketData(String instrument) {
        if (!isConnected() || instrument == null || instrument.isBlank()) return false;
        this.subscribedInstrument = instrument.trim();
        return ntDirect.SubscribeMarketData(this.subscribedInstrument) == 0;
    }

    @Override
    public synchronized boolean placeLong(String account, String instrument, int quantity, double referencePrice) {
        return sendCommand("PLACE", account, instrument, "BUY", quantity);
    }

    @Override
    public synchronized boolean placeShort(String account, String instrument, int quantity, double referencePrice) {
        return sendCommand("PLACE", account, instrument, "SELL", quantity);
    }

    @Override
    public synchronized boolean reversePosition(String account, String instrument, int targetDirection, int quantity, double referencePrice) {
        String action = targetDirection >= 0 ? "BUY" : "SELL";
        return sendCommand("REVERSEPOSITION", account, instrument, action, quantity);
    }

    @Override
    public synchronized boolean goFlat(String account, String instrument, int currentDirection, int quantity, double referencePrice) {
        String action = currentDirection > 0 ? "SELL" : "BUY";
        return sendCommand("CLOSEPOSITION", account, instrument, action, quantity);
    }

    private boolean sendCommand(String command, String account, String instrument, String action, int quantity) {
        if (!isConnected()) {
            logger.warn("NinjaTrader not connected; skipped {} {} {} {}", command, action, quantity, instrument);
            return false;
        }
        int qty = Math.max(1, quantity);
        int rc = ntDirect.Command(command, safe(account), safe(instrument), action,
                qty, "MARKET", 0.0, 0.0, "DAY", "", "", "", "");
        if (rc != 0) {
            logger.error("NinjaTrader Command({}, {}, {}, {}) failed with code {}",
                    command, account, instrument, action, rc);
            return false;
        }
        logger.info("NinjaTrader Command({}, {}, {}, {}, qty={}) accepted.", command, account, instrument, action, qty);
        return true;
    }

    private static String safe(String s) {
        return s != null ? s.trim() : "";
    }
}
