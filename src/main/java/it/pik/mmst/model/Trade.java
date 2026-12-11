package it.pik.mmst.model;

import java.io.Serializable;

/**
 * Trade model ported from C++ CTrade class.
 * Records executed positions (Long/Short), entry/exit candles, gains/losses, and technical indicators.
 */
public class Trade implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final double UNDEF_VALUE = -123456789.0;

    private int id;
    private String symbol;
    private int tradeType; // 1 = Long, -1 = Short, 0 = Flat
    private int apertureCandleId;
    private int closureCandleId;

    private double roofPriceStep;
    private double roofValue;
    private double startRoofValue;
    private double cForecast;
    private double doubleCForecast;
    private double trixCForecast;
    private double supertrend;
    private double doubleSupertrend;
    private double trixSupertrend;

    private double executed;
    private double ntExecuted;

    private double basePoint;
    private double doubleBasePoint;
    private double trixBasePoint;
    private double prevBasePoint;
    private double pick;

    private double shiCForecast;
    private double cPick;
    private double atr;

    private double prevLastValue;
    private double lastVolume;
    private int curCandleVolume;

    private int gainPick;
    private int lossPick;
    private int gainLoss;

    public Trade() {
        this.id = 0;
        this.symbol = "";
        this.tradeType = 0;
        this.apertureCandleId = 0;
        this.closureCandleId = 0;
        this.roofPriceStep = 0.0;
        this.roofValue = UNDEF_VALUE;
        this.startRoofValue = UNDEF_VALUE;
        this.cForecast = UNDEF_VALUE;
        this.doubleCForecast = UNDEF_VALUE;
        this.trixCForecast = UNDEF_VALUE;
        this.supertrend = UNDEF_VALUE;
        this.doubleSupertrend = UNDEF_VALUE;
        this.trixSupertrend = UNDEF_VALUE;
        this.executed = UNDEF_VALUE;
        this.ntExecuted = UNDEF_VALUE;
        this.basePoint = UNDEF_VALUE;
        this.doubleBasePoint = UNDEF_VALUE;
        this.trixBasePoint = UNDEF_VALUE;
        this.prevBasePoint = UNDEF_VALUE;
        this.pick = UNDEF_VALUE;
        this.shiCForecast = UNDEF_VALUE;
        this.cPick = UNDEF_VALUE;
        this.atr = UNDEF_VALUE;
        this.gainPick = 0;
        this.lossPick = 0;
        this.gainLoss = 0;
    }

    public Trade(int id, int tradeType, int apertureCandleId, double executed) {
        this();
        this.id = id;
        this.tradeType = tradeType;
        this.apertureCandleId = apertureCandleId;
        this.executed = executed;
    }

    public void close(int closureCandleId, double roofPriceStep, double roofValue, int gainLoss) {
        this.closureCandleId = closureCandleId;
        this.roofPriceStep = roofPriceStep;
        this.roofValue = roofValue;
        this.gainLoss = gainLoss;
    }

    // Getters and Setters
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

    public int getTradeType() {
        return tradeType;
    }

    public void setTradeType(int tradeType) {
        this.tradeType = tradeType;
    }

    public int getApertureCandleId() {
        return apertureCandleId;
    }

    public void setApertureCandleId(int apertureCandleId) {
        this.apertureCandleId = apertureCandleId;
    }

    public int getClosureCandleId() {
        return closureCandleId;
    }

    public void setClosureCandleId(int closureCandleId) {
        this.closureCandleId = closureCandleId;
    }

    public double getRoofPriceStep() {
        return roofPriceStep;
    }

    public void setRoofPriceStep(double roofPriceStep) {
        this.roofPriceStep = roofPriceStep;
    }

    public double getRoofValue() {
        return roofValue;
    }

    public void setRoofValue(double roofValue) {
        this.roofValue = roofValue;
    }

    public double getStartRoofValue() {
        return startRoofValue;
    }

    public void setStartRoofValue(double startRoofValue) {
        this.startRoofValue = startRoofValue;
    }

    public double getCForecast() {
        return cForecast;
    }

    public void setCForecast(double cForecast) {
        this.cForecast = cForecast;
    }

    public double getDoubleCForecast() {
        return doubleCForecast;
    }

    public void setDoubleCForecast(double doubleCForecast) {
        this.doubleCForecast = doubleCForecast;
    }

    public double getTrixCForecast() {
        return trixCForecast;
    }

    public void setTrixCForecast(double trixCForecast) {
        this.trixCForecast = trixCForecast;
    }

    public double getSupertrend() {
        return supertrend;
    }

    public void setSupertrend(double supertrend) {
        this.supertrend = supertrend;
    }

    public double getDoubleSupertrend() {
        return doubleSupertrend;
    }

    public void setDoubleSupertrend(double doubleSupertrend) {
        this.doubleSupertrend = doubleSupertrend;
    }

    public double getTrixSupertrend() {
        return trixSupertrend;
    }

    public void setTrixSupertrend(double trixSupertrend) {
        this.trixSupertrend = trixSupertrend;
    }

    public double getExecuted() {
        return executed;
    }

    public void setExecuted(double executed) {
        this.executed = executed;
    }

    public double getNtExecuted() {
        return ntExecuted;
    }

    public void setNtExecuted(double ntExecuted) {
        this.ntExecuted = ntExecuted;
    }

    public double getBasePoint() {
        return basePoint;
    }

    public void setBasePoint(double basePoint) {
        this.basePoint = basePoint;
    }

    public double getDoubleBasePoint() {
        return doubleBasePoint;
    }

    public void setDoubleBasePoint(double doubleBasePoint) {
        this.doubleBasePoint = doubleBasePoint;
    }

    public double getTrixBasePoint() {
        return trixBasePoint;
    }

    public void setTrixBasePoint(double trixBasePoint) {
        this.trixBasePoint = trixBasePoint;
    }

    public double getPrevBasePoint() {
        return prevBasePoint;
    }

    public void setPrevBasePoint(double prevBasePoint) {
        this.prevBasePoint = prevBasePoint;
    }

    public double getPick() {
        return pick;
    }

    public void setPick(double pick) {
        this.pick = pick;
    }

    public double getShiCForecast() {
        return shiCForecast;
    }

    public void setShiCForecast(double shiCForecast) {
        this.shiCForecast = shiCForecast;
    }

    public double getCPick() {
        return cPick;
    }

    public void setCPick(double cPick) {
        this.cPick = cPick;
    }

    public double getAtr() {
        return atr;
    }

    public void setAtr(double atr) {
        this.atr = atr;
    }

    public double getPrevLastValue() {
        return prevLastValue;
    }

    public void setPrevLastValue(double prevLastValue) {
        this.prevLastValue = prevLastValue;
    }

    public double getLastVolume() {
        return lastVolume;
    }

    public void setLastVolume(double lastVolume) {
        this.lastVolume = lastVolume;
    }

    public int getCurCandleVolume() {
        return curCandleVolume;
    }

    public void setCurCandleVolume(int curCandleVolume) {
        this.curCandleVolume = curCandleVolume;
    }

    public int getGainPick() {
        return gainPick;
    }

    public void setGainPick(int gainPick) {
        this.gainPick = gainPick;
    }

    public int getLossPick() {
        return lossPick;
    }

    public void setLossPick(int lossPick) {
        this.lossPick = lossPick;
    }

    public int getGainLoss() {
        return gainLoss;
    }

    public void setGainLoss(int gainLoss) {
        this.gainLoss = gainLoss;
    }

    public boolean isLong() {
        return tradeType == 1;
    }

    public boolean isShort() {
        return tradeType == -1;
    }

    @Override
    public String toString() {
        return String.format("Trade[id=%d, type=%s, entryCandle=%d, exitCandle=%d, exec=%.4f, gainLoss=%d]",
                id, (isLong() ? "LONG" : (isShort() ? "SHORT" : "FLAT")), apertureCandleId, closureCandleId, executed, gainLoss);
    }
}
