package it.pik.mmst.model.enums;

/**
 * Moving Average / Forecast type ported from C++ enum MMType.
 */
public enum MMType {
    TIME_SERIES(0, "TS - Time Series"),
    SIMPLE(1, "MAS - Simple"),
    MME(2, "MME - Exponential"),
    DEMA(3, "DEMA - Double Exponential");

    private final int code;
    private final String description;

    MMType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static MMType fromCode(int code) {
        for (MMType mt : values()) {
            if (mt.code == code) {
                return mt;
            }
        }
        return TIME_SERIES;
    }
}
