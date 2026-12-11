package it.pik.mmst.broker;

/**
 * Supported external order execution brokers ported from MonitorDDE.
 */
public enum BrokerType {
    NONE(0, "Disabled (No Broker)"),
    PAPER(1, "Paper Trading (Simulated Log)"),
    NINJA_TRADER(2, "NinjaTrader (NtDirect.dll)"),
    VISUAL_CHART_COM(3, "VisualChart (COM/ActiveX)");

    private final int code;
    private final String description;

    BrokerType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static BrokerType fromCode(int code) {
        for (BrokerType bt : values()) {
            if (bt.code == code) {
                return bt;
            }
        }
        return NONE;
    }

    @Override
    public String toString() {
        return description;
    }
}
