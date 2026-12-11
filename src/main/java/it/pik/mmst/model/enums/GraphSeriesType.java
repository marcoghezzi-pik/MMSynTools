package it.pik.mmst.model.enums;

/**
 * Series type to display on charts ported from C++ enum GraphSeriesType.
 */
public enum GraphSeriesType {
    UNDEFINED(-1, "Undefined"),
    CANDLES(0, "Candles"),
    OCHL(1, "OCHL"),
    C(2, "C");

    private final int code;
    private final String description;

    GraphSeriesType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static GraphSeriesType fromCode(int code) {
        for (GraphSeriesType gt : values()) {
            if (gt.code == code) {
                return gt;
            }
        }
        return UNDEFINED;
    }
}
