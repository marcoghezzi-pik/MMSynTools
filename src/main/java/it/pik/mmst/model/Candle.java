package it.pik.mmst.model;

import it.pik.mmst.model.enums.CandleType;
import java.io.Serializable;

/**
 * Candlestick model ported from C++ CCandle class.
 * Represents an aggregated candlestick bar with OHLC, volume, sequence, and technical bands.
 */
public class Candle implements Serializable, Cloneable {

    private static final long serialVersionUID = 1L;

    public static final double UNDEF_VALUE = -123456789.0;

    private int id;
    private String symbol;
    private int lastStartId;
    private double volumes;
    private String time;
    private CandleType candleType;

    private double aperture;
    private double closure;
    private double pickMax;
    private double pickMin;

    private double upperBand;
    private double lowerBand;
    private double supertrend;
    private double cForecast;
    private double priceStep;

    private boolean closed;
    private int trade;
    private int sequence;

    private boolean stYellow;
    private boolean stBlack;

    public Candle() {
        this.id = 0;
        this.symbol = "";
        this.lastStartId = 0;
        this.volumes = 0.0;
        this.time = "";
        this.candleType = CandleType.VOLUME;
        this.aperture = UNDEF_VALUE;
        this.closure = UNDEF_VALUE;
        this.pickMax = UNDEF_VALUE;
        this.pickMin = UNDEF_VALUE;
        this.upperBand = UNDEF_VALUE;
        this.lowerBand = UNDEF_VALUE;
        this.supertrend = UNDEF_VALUE;
        this.cForecast = UNDEF_VALUE;
        this.priceStep = 0.0;
        this.closed = false;
        this.trade = 0;
        this.sequence = 0;
        this.stYellow = false;
        this.stBlack = false;
    }

    public Candle(int id, double aperture, String time, int lastStartId) {
        this();
        this.id = id;
        this.aperture = aperture;
        this.closure = aperture;
        this.pickMax = aperture;
        this.pickMin = aperture;
        this.time = time != null ? time : "";
        this.lastStartId = lastStartId;
    }

    public Candle(Candle other) {
        if (other != null) {
            this.id = other.id;
            this.symbol = other.symbol;
            this.lastStartId = other.lastStartId;
            this.volumes = other.volumes;
            this.time = other.time;
            this.candleType = other.candleType;
            this.aperture = other.aperture;
            this.closure = other.closure;
            this.pickMax = other.pickMax;
            this.pickMin = other.pickMin;
            this.upperBand = other.upperBand;
            this.lowerBand = other.lowerBand;
            this.supertrend = other.supertrend;
            this.cForecast = other.cForecast;
            this.priceStep = other.priceStep;
            this.closed = other.closed;
            this.trade = other.trade;
            this.sequence = other.sequence;
            this.stYellow = other.stYellow;
            this.stBlack = other.stBlack;
        }
    }

    public void updateLastValue(double lastValue) {
        if (lastValue == UNDEF_VALUE) {
            return;
        }
        this.closure = lastValue;
        if (this.pickMax == UNDEF_VALUE || lastValue > this.pickMax) {
            this.pickMax = lastValue;
        }
        if (this.pickMin == UNDEF_VALUE || lastValue < this.pickMin) {
            this.pickMin = lastValue;
        }
    }

    public double getMedianPrice() {
        if (pickMax == UNDEF_VALUE || pickMin == UNDEF_VALUE) {
            return closure != UNDEF_VALUE ? closure : aperture;
        }
        return (pickMax + pickMin) / 2.0;
    }

    public void calculateSequence(double prevClosure, int prevCandleSequence, boolean bPrevYellow, boolean bPrevBlack) {
        if (closure == UNDEF_VALUE || prevClosure == UNDEF_VALUE) {
            return;
        }

        if (closure > prevClosure) {
            this.stBlack = false;
            if (prevCandleSequence > 0) {
                this.sequence = prevCandleSequence + 1;
                this.stYellow = false;
            } else {
                this.sequence = 1;
                this.stYellow = true;
            }
        } else if (closure < prevClosure) {
            this.stYellow = false;
            if (prevCandleSequence < 0) {
                this.sequence = prevCandleSequence - 1;
                this.stBlack = false;
            } else {
                this.sequence = -1;
                this.stBlack = true;
            }
        } else {
            this.sequence = prevCandleSequence;
            this.stYellow = bPrevYellow;
            this.stBlack = bPrevBlack;
        }
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getSymbol() {
        return symbol;
    }

    public void setSymbol(String symbol) {
        this.symbol = symbol;
    }

    public int getLastStartId() {
        return lastStartId;
    }

    public void setLastStartId(int lastStartId) {
        this.lastStartId = lastStartId;
    }

    public double getVolumes() {
        return volumes;
    }

    public void setVolumes(double volumes) {
        this.volumes = volumes;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public CandleType getCandleType() {
        return candleType;
    }

    public void setCandleType(CandleType candleType) {
        this.candleType = candleType;
    }

    public double getAperture() {
        return aperture;
    }

    public void setAperture(double aperture) {
        this.aperture = aperture;
    }

    public double getClosure() {
        return closure;
    }

    public void setClosure(double closure) {
        this.closure = closure;
    }

    public double getPickMax() {
        return pickMax;
    }

    public void setPickMax(double pickMax) {
        this.pickMax = pickMax;
    }

    public double getPickMin() {
        return pickMin;
    }

    public void setPickMin(double pickMin) {
        this.pickMin = pickMin;
    }

    public double getUpperBand() {
        return upperBand;
    }

    public void setUpperBand(double upperBand) {
        this.upperBand = upperBand;
    }

    public double getLowerBand() {
        return lowerBand;
    }

    public void setLowerBand(double lowerBand) {
        this.lowerBand = lowerBand;
    }

    public double getSupertrend() {
        return supertrend;
    }

    public void setSupertrend(double supertrend) {
        this.supertrend = supertrend;
    }

    public double getCForecast() {
        return cForecast;
    }

    public void setCForecast(double cForecast) {
        this.cForecast = cForecast;
    }

    public double getPriceStep() {
        return priceStep;
    }

    public void setPriceStep(double priceStep) {
        this.priceStep = priceStep;
    }

    public boolean isClosed() {
        return closed;
    }

    public void setClosed(boolean closed, int trade) {
        this.closed = closed;
        this.trade = trade;
    }

    public void setClosed(boolean closed) {
        this.closed = closed;
    }

    public int getTrade() {
        return trade;
    }

    public void setTrade(int trade) {
        this.trade = trade;
    }

    public int getSequence() {
        return sequence;
    }

    public void setSequence(int sequence) {
        this.sequence = sequence;
    }

    public boolean isStYellow() {
        return stYellow;
    }

    public void setStYellow(boolean stYellow) {
        this.stYellow = stYellow;
    }

    public boolean isStBlack() {
        return stBlack;
    }

    public void setStBlack(boolean stBlack) {
        this.stBlack = stBlack;
    }

    public boolean isBullish() {
        return closure >= aperture;
    }

    @Override
    public Candle clone() {
        return new Candle(this);
    }

    @Override
    public String toString() {
        return String.format("Candle[id=%d, O=%.4f, H=%.4f, L=%.4f, C=%.4f, vol=%.1f, closed=%b, seq=%d]",
                id, aperture, pickMax, pickMin, closure, volumes, closed, sequence);
    }
}
