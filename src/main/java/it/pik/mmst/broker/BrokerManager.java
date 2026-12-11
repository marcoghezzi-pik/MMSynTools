package it.pik.mmst.broker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Coordinates active BrokerOrderBridge selection, order dispatch, and audit log history.
 */
public class BrokerManager {

    public interface BrokerListener {
        void onOrderDispatched(BrokerOrderRecord record);
        void onBrokerStatusChanged(String statusMessage, boolean connected);
    }

    private final List<BrokerOrderRecord> orderHistory = new CopyOnWriteArrayList<>();
    private final List<BrokerListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicLong idSeq = new AtomicLong(1);

    private BrokerOrderBridge activeBridge;
    private BrokerType brokerType = BrokerType.NONE;
    private String account = "";
    private String instrument = "";
    private int quantity = 1;
    private boolean routeInSimulation = false;

    public synchronized void configure(BrokerType type, String account, String instrument,
                                       int quantity, boolean routeInSimulation) {
        this.brokerType = type != null ? type : BrokerType.NONE;
        this.account = account != null ? account.trim() : "";
        this.instrument = instrument != null ? instrument.trim() : "";
        this.quantity = Math.max(1, quantity);
        this.routeInSimulation = routeInSimulation;
    }

    public synchronized void connect() throws Exception {
        disconnect();
        if (brokerType == BrokerType.NONE) {
            notifyStatus("Broker disabled", false);
            return;
        }
        activeBridge = createBridge(brokerType);
        activeBridge.connect();
        notifyStatus("Broker Connected: " + activeBridge.getName(), true);
    }

    public synchronized void disconnect() {
        if (activeBridge != null) {
            activeBridge.disconnect();
            activeBridge = null;
            notifyStatus("Broker Disconnected", false);
        }
    }

    public boolean isConnected() {
        return activeBridge != null && activeBridge.isConnected();
    }

    public synchronized BrokerOrderRecord dispatchPositionChange(int prevPos, int newPos, double price, boolean isSimulation) {
        if (isSimulation && !routeInSimulation) {
            return null;
        }
        if (brokerType == BrokerType.NONE || activeBridge == null || !activeBridge.isConnected()) {
            return null;
        }
        if (prevPos == newPos) {
            return null;
        }

        boolean ok;
        String command;
        String action;

        if (newPos == 0) {
            command = "CLOSE";
            action = prevPos > 0 ? "SELL" : "BUY";
            ok = activeBridge.goFlat(account, instrument, prevPos, quantity, price);
        } else if (prevPos == 0) {
            command = "PLACE";
            action = newPos > 0 ? "BUY" : "SELL";
            ok = newPos > 0
                    ? activeBridge.placeLong(account, instrument, quantity, price)
                    : activeBridge.placeShort(account, instrument, quantity, price);
        } else {
            command = "REVERSE";
            action = newPos > 0 ? "BUY" : "SELL";
            ok = activeBridge.reversePosition(account, instrument, newPos, quantity, price);
        }

        BrokerOrderRecord rec = BrokerOrderRecord.create(
                idSeq.getAndIncrement(),
                brokerType,
                account,
                instrument,
                command,
                action,
                quantity,
                price,
                ok,
                ok ? "Accepted by " + activeBridge.getName() : "Rejected/Failed on " + activeBridge.getName()
        );
        orderHistory.add(0, rec);
        for (BrokerListener l : listeners) {
            l.onOrderDispatched(rec);
        }
        return rec;
    }

    private BrokerOrderBridge createBridge(BrokerType type) {
        return switch (type) {
            case PAPER -> new PaperOrderBridge();
            case NINJA_TRADER -> new NinjaTraderOrderBridge();
            case VISUAL_CHART_COM -> new VisualChartComOrderBridge();
            case NONE -> null;
        };
    }

    public List<BrokerOrderRecord> getOrderHistory() {
        return Collections.unmodifiableList(new ArrayList<>(orderHistory));
    }

    public BrokerType getBrokerType() {
        return brokerType;
    }

    public String getAccount() {
        return account;
    }

    public String getInstrument() {
        return instrument;
    }

    public int getQuantity() {
        return quantity;
    }

    public boolean isRouteInSimulation() {
        return routeInSimulation;
    }

    public void addListener(BrokerListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    private void notifyStatus(String msg, boolean conn) {
        for (BrokerListener l : listeners) {
            l.onBrokerStatusChanged(msg, conn);
        }
    }
}
