package it.pik.mmst.model.enums;

/**
 * Enumeration of available connection types ported from C++ enum ConnectionType.
 */
public enum ConnectionType {
    PROREAL(0, "ProRealTime"),
    VISUAL_CHART_4(1, "VisualChart 4"),
    VISUAL_CHART_5(2, "VisualChart 5"),
    NET_TRADER(3, "NetTrader"),
    SIMULATION(4, "Simulation (SQLite)");

    private final int code;
    private final String description;

    ConnectionType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static ConnectionType fromCode(int code) {
        for (ConnectionType ct : values()) {
            if (ct.code == code) {
                return ct;
            }
        }
        return SIMULATION;
    }

    @Override
    public String toString() {
        return description;
    }
}
