package it.pik.mmst.model.enums;

/**
 * Strategy trading execution type ported from C++ enum TradingType.
 */
public enum TradingType {
    UNDEF(-1, "Undefined"),
    REAL_TIME(0, "RealTime"),
    OPTIMIZER(1, "Optimizer"),
    DOUBLE_REAL_TIME(2, "DoubleRealTime"),
    DOUBLE_OPTIMIZER(3, "DoubleOptimizer"),
    TRIX_REAL_TIME(4, "TrixRealTime"),
    TRIX_OPTIMIZER(5, "TrixOptimizer");

    private final int code;
    private final String description;

    TradingType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static TradingType fromCode(int code) {
        for (TradingType tt : values()) {
            if (tt.code == code) {
                return tt;
            }
        }
        return UNDEF;
    }
}
