package it.pik.mmst.model.enums;

/**
 * Candle generation type ported from C++ enum CandleType.
 */
public enum CandleType {
    VOLUME(0, "Volume"),
    TICK(1, "Tick"),
    EQUI_TICK(2, "EquiTick");

    private final int code;
    private final String description;

    CandleType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static CandleType fromCode(int code) {
        for (CandleType ct : values()) {
            if (ct.code == code) {
                return ct;
            }
        }
        return VOLUME;
    }
}
