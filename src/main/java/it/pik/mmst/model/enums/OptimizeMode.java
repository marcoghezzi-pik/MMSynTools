package it.pik.mmst.model.enums;

/**
 * Optimization strategy mode ported from C++ enum Optimize_Mode.
 */
public enum OptimizeMode {
    ROSSA_DOUBLE_TRIX(0, "Rossa Double Trix"),
    ROSSA_ROSSA_MINLOSS(1, "Rossa Rossa MinLoss"),
    CANDELE_PREZZO_DOUBLE_TRIX(2, "Candele Prezzo Double Trix");

    private final int code;
    private final String description;

    OptimizeMode(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static OptimizeMode fromCode(int code) {
        for (OptimizeMode om : values()) {
            if (om.code == code) {
                return om;
            }
        }
        return ROSSA_DOUBLE_TRIX;
    }
}
