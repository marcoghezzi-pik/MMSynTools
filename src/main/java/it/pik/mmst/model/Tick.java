package it.pik.mmst.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Tick model ported from C++ CTick class.
 * Represents an individual market tick with timestamp, price, volume, and forecast indicators.
 */
public class Tick implements Serializable, Cloneable {

    private static final long serialVersionUID = 1L;

    public static final double UNDEF_VALUE = -123456789.0;
    public static final int CURRENT_TICK_VERSION = 102;

    private long id;
    private String symbol;
    private String time;
    private int deltaVolume;
    private int totalVolume;
    private double lastValue;
    private double doubleCForecast;
    private double cForecast;
    private String sessionDate;

    public Tick() {
        this.id = 0;
        this.symbol = "";
        this.time = "";
        this.deltaVolume = 0;
        this.totalVolume = 0;
        this.lastValue = UNDEF_VALUE;
        this.doubleCForecast = UNDEF_VALUE;
        this.cForecast = UNDEF_VALUE;
        this.sessionDate = "";
    }

    public Tick(long id, String time, double value, double doubleCForecast, double cForecast) {
        this.id = id;
        this.symbol = "";
        this.time = time != null ? time : "";
        this.lastValue = value;
        this.doubleCForecast = doubleCForecast;
        this.cForecast = cForecast;
        this.deltaVolume = 0;
        this.totalVolume = 0;
        this.sessionDate = "";
    }

    public Tick(Tick other) {
        if (other != null) {
            this.id = other.id;
            this.symbol = other.symbol;
            this.time = other.time;
            this.deltaVolume = other.deltaVolume;
            this.totalVolume = other.totalVolume;
            this.lastValue = other.lastValue;
            this.doubleCForecast = other.doubleCForecast;
            this.cForecast = other.cForecast;
            this.sessionDate = other.sessionDate;
        }
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getSymbol() {
        return symbol;
    }

    public void setSymbol(String symbol) {
        this.symbol = symbol;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public int getDeltaVolume() {
        return deltaVolume;
    }

    public void setDeltaVolume(int deltaVolume) {
        this.deltaVolume = deltaVolume;
    }

    public int getTotalVolume() {
        return totalVolume;
    }

    public void setTotalVolume(int totalVolume) {
        this.totalVolume = totalVolume;
    }

    public double getLastValue() {
        return lastValue;
    }

    public void setLastValue(double lastValue) {
        this.lastValue = lastValue;
    }

    public double getDoubleCForecast() {
        return doubleCForecast;
    }

    public void setDoubleCForecast(double doubleCForecast) {
        this.doubleCForecast = doubleCForecast;
    }

    public double getCForecast() {
        return cForecast;
    }

    public void setCForecast(double cForecast) {
        this.cForecast = cForecast;
    }

    public String getSessionDate() {
        return sessionDate;
    }

    public void setSessionDate(String sessionDate) {
        this.sessionDate = sessionDate;
    }

    public boolean isUndef() {
        return Math.abs(lastValue - UNDEF_VALUE) < 0.0001;
    }

    @Override
    public Tick clone() {
        return new Tick(this);
    }

    @Override
    public String toString() {
        return String.format("Tick[id=%d, time=%s, last=%.4f, deltaVol=%d, totalVol=%d, cForecast=%.4f]",
                id, time, lastValue, deltaVolume, totalVolume, cForecast);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Tick tick = (Tick) o;
        return id == tick.id &&
                deltaVolume == tick.deltaVolume &&
                totalVolume == tick.totalVolume &&
                Double.compare(tick.lastValue, lastValue) == 0 &&
                Objects.equals(symbol, tick.symbol) &&
                Objects.equals(time, tick.time);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, symbol, time, lastValue, deltaVolume, totalVolume);
    }
}
