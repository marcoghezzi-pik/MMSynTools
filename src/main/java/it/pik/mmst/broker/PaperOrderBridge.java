package it.pik.mmst.broker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Paper / Simulated broker bridge for verifying order routing without touching a live account.
 */
public class PaperOrderBridge implements BrokerOrderBridge {

    private static final Logger logger = LoggerFactory.getLogger(PaperOrderBridge.class);
    private final AtomicBoolean connected = new AtomicBoolean(false);

    @Override
    public BrokerType getBrokerType() {
        return BrokerType.PAPER;
    }

    @Override
    public String getName() {
        return "Paper Trading Simulator";
    }

    @Override
    public boolean isConnected() {
        return connected.get();
    }

    @Override
    public void connect() {
        connected.set(true);
        logger.info("PaperOrderBridge connected.");
    }

    @Override
    public void disconnect() {
        connected.set(false);
        logger.info("PaperOrderBridge disconnected.");
    }

    @Override
    public boolean placeLong(String account, String instrument, int quantity, double referencePrice) {
        if (!connected.get()) return false;
        logger.info("[PAPER ORDER] PLACE BUY {} x {} ({}) @ {}", quantity, instrument, account, referencePrice);
        return true;
    }

    @Override
    public boolean placeShort(String account, String instrument, int quantity, double referencePrice) {
        if (!connected.get()) return false;
        logger.info("[PAPER ORDER] PLACE SELL {} x {} ({}) @ {}", quantity, instrument, account, referencePrice);
        return true;
    }

    @Override
    public boolean reversePosition(String account, String instrument, int targetDirection, int quantity, double referencePrice) {
        if (!connected.get()) return false;
        String action = targetDirection >= 0 ? "BUY" : "SELL";
        logger.info("[PAPER ORDER] REVERSEPOSITION {} {} x {} ({}) @ {}", action, quantity, instrument, account, referencePrice);
        return true;
    }

    @Override
    public boolean goFlat(String account, String instrument, int currentDirection, int quantity, double referencePrice) {
        if (!connected.get()) return false;
        String action = currentDirection > 0 ? "SELL" : "BUY";
        logger.info("[PAPER ORDER] CLOSE {} {} x {} ({}) @ {}", action, quantity, instrument, account, referencePrice);
        return true;
    }
}
