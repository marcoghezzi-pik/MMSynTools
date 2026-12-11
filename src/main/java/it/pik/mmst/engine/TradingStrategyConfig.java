package it.pik.mmst.engine;

import it.pik.mmst.model.enums.CandleType;
import it.pik.mmst.model.enums.MMType;

import java.io.Serializable;

/**
 * Strategy configuration parameters ported from AgDlg1/2/3 and CMonitorDDEDlg.
 */
public class TradingStrategyConfig implements Serializable, Cloneable {

    private static final long serialVersionUID = 1L;

    private String symbol = "DEFAULT";
    private CandleType candleType = CandleType.VOLUME;
    private MMType mmType = MMType.TIME_SERIES;

    // Primary series parameters
    private double candleSize = 100.0;
    private int cPeriods = 14;
    private int supertrendPeriods = 10;
    private double supertrendMult = 3.0;

    // Double series parameters
    private double doubleCandleSize = 200.0;
    private int doubleCPeriods = 20;

    // Trix series parameters
    private double trixCandleSize = 400.0;
    private int trixCPeriods = 30;

    // Strategy threshold parameters
    private double ds1 = 1.0;
    private double ds3 = 3.0;
    private boolean reverseConDelay = false;
    private int reverseDelayTicks = 0;
    private int maxLoss = 0; // 0 = disabled, otherwise max negative profit before flat & stop
    private boolean useMultiTimeframeFilter = false;
    private boolean autoTradingEnabled = true;

    // Secondary MonitorDDE CTrading rules (opt-in)
    private double thermometerStep = 5.0;
    private boolean eclissiEnabled = false;
    private int eclissi90 = 50;
    private boolean spvEnabled = false;
    private boolean spv8Enabled = false;
    private int spvS6 = 20;
    private int spvS7 = 20;
    private int spv8Per = 50;
    private int spv8S3p = 100;
    private boolean s3pEnabled = false;
    private boolean s3pPosEnabled = true;
    private boolean s3pNegEnabled = true;
    private boolean s3pLpkEnabled = true;
    private int s3pPos = 30;
    private int s3pNeg = 30;
    private int s3pS = 100;
    private boolean scEnabled = false;
    private double scFrazP = 0.75;
    private double scFrazN = 1.5;
    private boolean teamEnabled = false;

    public TradingStrategyConfig() {
    }

    public TradingStrategyConfig(TradingStrategyConfig other) {
        if (other != null) {
            this.symbol = other.symbol;
            this.candleType = other.candleType;
            this.mmType = other.mmType;
            this.candleSize = other.candleSize;
            this.cPeriods = other.cPeriods;
            this.supertrendPeriods = other.supertrendPeriods;
            this.supertrendMult = other.supertrendMult;
            this.doubleCandleSize = other.doubleCandleSize;
            this.doubleCPeriods = other.doubleCPeriods;
            this.trixCandleSize = other.trixCandleSize;
            this.trixCPeriods = other.trixCPeriods;
            this.ds1 = other.ds1;
            this.ds3 = other.ds3;
            this.reverseConDelay = other.reverseConDelay;
            this.reverseDelayTicks = other.reverseDelayTicks;
            this.maxLoss = other.maxLoss;
            this.useMultiTimeframeFilter = other.useMultiTimeframeFilter;
            this.autoTradingEnabled = other.autoTradingEnabled;
            this.thermometerStep = other.thermometerStep;
            this.eclissiEnabled = other.eclissiEnabled;
            this.eclissi90 = other.eclissi90;
            this.spvEnabled = other.spvEnabled;
            this.spv8Enabled = other.spv8Enabled;
            this.spvS6 = other.spvS6;
            this.spvS7 = other.spvS7;
            this.spv8Per = other.spv8Per;
            this.spv8S3p = other.spv8S3p;
            this.s3pEnabled = other.s3pEnabled;
            this.s3pPosEnabled = other.s3pPosEnabled;
            this.s3pNegEnabled = other.s3pNegEnabled;
            this.s3pLpkEnabled = other.s3pLpkEnabled;
            this.s3pPos = other.s3pPos;
            this.s3pNeg = other.s3pNeg;
            this.s3pS = other.s3pS;
            this.scEnabled = other.scEnabled;
            this.scFrazP = other.scFrazP;
            this.scFrazN = other.scFrazN;
            this.teamEnabled = other.teamEnabled;
        }
    }

    // Getters and Setters
    public String getSymbol() {
        return symbol;
    }

    public void setSymbol(String symbol) {
        this.symbol = symbol;
    }

    public CandleType getCandleType() {
        return candleType;
    }

    public void setCandleType(CandleType candleType) {
        this.candleType = candleType;
    }

    public MMType getMmType() {
        return mmType;
    }

    public void setMmType(MMType mmType) {
        this.mmType = mmType;
    }

    public double getCandleSize() {
        return candleSize;
    }

    public void setCandleSize(double candleSize) {
        this.candleSize = candleSize;
    }

    public int getcPeriods() {
        return cPeriods;
    }

    public void setcPeriods(int cPeriods) {
        this.cPeriods = cPeriods;
    }

    public int getSupertrendPeriods() {
        return supertrendPeriods;
    }

    public void setSupertrendPeriods(int supertrendPeriods) {
        this.supertrendPeriods = supertrendPeriods;
    }

    public double getSupertrendMult() {
        return supertrendMult;
    }

    public void setSupertrendMult(double supertrendMult) {
        this.supertrendMult = supertrendMult;
    }

    public double getDoubleCandleSize() {
        return doubleCandleSize;
    }

    public void setDoubleCandleSize(double doubleCandleSize) {
        this.doubleCandleSize = doubleCandleSize;
    }

    public int getDoubleCPeriods() {
        return doubleCPeriods;
    }

    public void setDoubleCPeriods(int doubleCPeriods) {
        this.doubleCPeriods = doubleCPeriods;
    }

    public double getTrixCandleSize() {
        return trixCandleSize;
    }

    public void setTrixCandleSize(double trixCandleSize) {
        this.trixCandleSize = trixCandleSize;
    }

    public int getTrixCPeriods() {
        return trixCPeriods;
    }

    public void setTrixCPeriods(int trixCPeriods) {
        this.trixCPeriods = trixCPeriods;
    }

    public double getDs1() {
        return ds1;
    }

    public void setDs1(double ds1) {
        this.ds1 = ds1;
    }

    public double getDs3() {
        return ds3;
    }

    public void setDs3(double ds3) {
        this.ds3 = ds3;
    }

    public boolean isReverseConDelay() {
        return reverseConDelay;
    }

    public void setReverseConDelay(boolean reverseConDelay) {
        this.reverseConDelay = reverseConDelay;
    }

    public int getReverseDelayTicks() {
        return reverseDelayTicks;
    }

    public void setReverseDelayTicks(int reverseDelayTicks) {
        this.reverseDelayTicks = reverseDelayTicks;
    }

    public int getMaxLoss() {
        return maxLoss;
    }

    public void setMaxLoss(int maxLoss) {
        this.maxLoss = Math.max(0, maxLoss);
    }

    public boolean isUseMultiTimeframeFilter() {
        return useMultiTimeframeFilter;
    }

    public void setUseMultiTimeframeFilter(boolean useMultiTimeframeFilter) {
        this.useMultiTimeframeFilter = useMultiTimeframeFilter;
    }

    public boolean isAutoTradingEnabled() {
        return autoTradingEnabled;
    }

    public void setAutoTradingEnabled(boolean autoTradingEnabled) {
        this.autoTradingEnabled = autoTradingEnabled;
    }

    public double getThermometerStep() { return thermometerStep; }
    public void setThermometerStep(double thermometerStep) { this.thermometerStep = thermometerStep > 0 ? thermometerStep : 1.0; }
    public boolean isEclissiEnabled() { return eclissiEnabled; }
    public void setEclissiEnabled(boolean eclissiEnabled) { this.eclissiEnabled = eclissiEnabled; }
    public int getEclissi90() { return eclissi90; }
    public void setEclissi90(int eclissi90) { this.eclissi90 = eclissi90; }
    public boolean isSpvEnabled() { return spvEnabled; }
    public void setSpvEnabled(boolean spvEnabled) { this.spvEnabled = spvEnabled; }
    public boolean isSpv8Enabled() { return spv8Enabled; }
    public void setSpv8Enabled(boolean spv8Enabled) { this.spv8Enabled = spv8Enabled; }
    public int getSpvS6() { return spvS6; }
    public void setSpvS6(int spvS6) { this.spvS6 = spvS6; }
    public int getSpvS7() { return spvS7; }
    public void setSpvS7(int spvS7) { this.spvS7 = spvS7; }
    public int getSpv8Per() { return spv8Per; }
    public void setSpv8Per(int spv8Per) { this.spv8Per = spv8Per; }
    public int getSpv8S3p() { return spv8S3p; }
    public void setSpv8S3p(int spv8S3p) { this.spv8S3p = spv8S3p; }
    public boolean isS3pEnabled() { return s3pEnabled; }
    public void setS3pEnabled(boolean s3pEnabled) { this.s3pEnabled = s3pEnabled; }
    public boolean isS3pPosEnabled() { return s3pPosEnabled; }
    public void setS3pPosEnabled(boolean s3pPosEnabled) { this.s3pPosEnabled = s3pPosEnabled; }
    public boolean isS3pNegEnabled() { return s3pNegEnabled; }
    public void setS3pNegEnabled(boolean s3pNegEnabled) { this.s3pNegEnabled = s3pNegEnabled; }
    public boolean isS3pLpkEnabled() { return s3pLpkEnabled; }
    public void setS3pLpkEnabled(boolean s3pLpkEnabled) { this.s3pLpkEnabled = s3pLpkEnabled; }
    public int getS3pPos() { return s3pPos; }
    public void setS3pPos(int s3pPos) { this.s3pPos = s3pPos; }
    public int getS3pNeg() { return s3pNeg; }
    public void setS3pNeg(int s3pNeg) { this.s3pNeg = s3pNeg; }
    public int getS3pS() { return s3pS; }
    public void setS3pS(int s3pS) { this.s3pS = s3pS; }
    public boolean isScEnabled() { return scEnabled; }
    public void setScEnabled(boolean scEnabled) { this.scEnabled = scEnabled; }
    public double getScFrazP() { return scFrazP; }
    public void setScFrazP(double scFrazP) { this.scFrazP = scFrazP; }
    public double getScFrazN() { return scFrazN; }
    public void setScFrazN(double scFrazN) { this.scFrazN = scFrazN; }
    public boolean isTeamEnabled() { return teamEnabled; }
    public void setTeamEnabled(boolean teamEnabled) { this.teamEnabled = teamEnabled; }

    @Override
    public TradingStrategyConfig clone() {
        return new TradingStrategyConfig(this);
    }

    @Override
    public String toString() {
        return String.format("Config[size=%.0f, cPer=%d, stPer=%d, stMult=%.2f, ds1=%.1f, ds3=%.1f]",
                candleSize, cPeriods, supertrendPeriods, supertrendMult, ds1, ds3);
    }
}
