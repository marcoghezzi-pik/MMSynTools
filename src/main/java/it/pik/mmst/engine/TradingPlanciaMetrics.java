package it.pik.mmst.engine;

import it.pik.mmst.analysis.IndicatorUtils;

/**
 * Port of C++ CTrading::CalcolaMembers and CMonitorDDEDlg plancia metrics
 * (Ticker, Tpk, Step1/2/3, Div, SA, TkPlancia, S3P, Per, RvSt, riga90, riga115, risA/B/C, bar).
 */
public class TradingPlanciaMetrics {

    private int curRoofLast = 0;
    private int ticker = 0;
    private int tpk = 0;
    private int tpkTicker = 0;
    private int div = 0;
    private int s1 = 0;
    private int s2 = 0;
    private int s3 = 0;
    private int sa = 0;
    private int tkPlancia = 0;
    private int prevTkPlancia = 0;
    private int per = 0;
    private int rvSt = 0;
    private int rvStNuovo = 0;
    private int s3p = 0;
    private int prevS3p = 0;

    private int ds1 = 0;
    private int ds3 = 0;
    private int riga90 = 0;
    private int riga115 = 0;
    private int risA = 0;
    private int risB = 0;
    private int risC = 0;
    private double tPk = 0.0;
    private double bar = IndicatorUtils.UNDEF_VALUE;

    private int s3PbCount = 0;
    private int ticksSinceTrade = 0;
    private final boolean[] spvGroups = new boolean[3];
    private boolean spvBlink = false;
    private boolean s3pLpk = false;
    private boolean s3pb = false;
    private boolean s3pPp = false;
    private boolean ecliPreallarme = false;

    public void reset() {
        curRoofLast = 0;
        ticker = 0;
        tpk = 0;
        tpkTicker = 0;
        div = 0;
        s1 = 0;
        s2 = 0;
        s3 = 0;
        sa = 0;
        tkPlancia = 0;
        prevTkPlancia = 0;
        per = 0;
        rvSt = 0;
        rvStNuovo = 0;
        s3p = 0;
        prevS3p = 0;
        ds1 = 0;
        ds3 = 0;
        riga90 = 0;
        riga115 = 0;
        risA = 0;
        risB = 0;
        risC = 0;
        tPk = 0.0;
        bar = IndicatorUtils.UNDEF_VALUE;
        resetTradeFlags();
    }

    public void resetTradeFlags() {
        s3PbCount = 0;
        ticksSinceTrade = 0;
        resetSpvGroups();
        spvBlink = false;
        s3pLpk = false;
        s3pb = false;
        s3pPp = false;
        ecliPreallarme = false;
    }

    public void resetSpvGroups() {
        spvGroups[0] = false;
        spvGroups[1] = false;
        spvGroups[2] = false;
    }

    /**
     * Recomputes all plancia metrics for the current tick (from CTrading::CalcolaMembers).
     */
    public void update(int position, double currentPrice, double basePoint, double pick,
                       double roof, double thermometerStep, int gain, int gainPick) {
        ticksSinceTrade++;
        double step = thermometerStep > 0.0 ? thermometerStep : 1.0;

        if (roof != IndicatorUtils.UNDEF_VALUE && position != 0) {
            if (position == 1) {
                curRoofLast = (int) ((currentPrice - roof) / step);
            } else {
                curRoofLast = (int) ((roof - currentPrice) / step);
            }
        } else {
            curRoofLast = 0;
        }

        if (basePoint != IndicatorUtils.UNDEF_VALUE) {
            ticker = (int) ((Math.abs(currentPrice - basePoint) / step) + (step / 2.0));
        } else {
            ticker = 0;
        }

        if (pick != IndicatorUtils.UNDEF_VALUE && basePoint != IndicatorUtils.UNDEF_VALUE) {
            tpk = (int) (Math.abs((pick - basePoint) / step) + (step / 2.0));
        } else {
            tpk = 0;
        }

        tpkTicker = tpk - ticker;
        s1 = ticker - tpk;
        s2 = Math.abs(s1) - Math.abs(curRoofLast);
        s3 = Math.abs(curRoofLast) + Math.abs(ticker) - Math.abs(tpk);
        div = s2 - s3;
        sa = tpkTicker + curRoofLast;

        prevTkPlancia = tkPlancia;
        tkPlancia = curRoofLast + s1;

        int effGainPick = Math.max(5, gainPick);
        per = (int) ((gain / (double) effGainPick) * 100.0);

        rvSt = curRoofLast - s1;
        int adjS1 = (s1 <= 0 && s1 >= -3) ? -10 : s1;
        int adjS2 = (s2 <= 0 && s2 >= -3) ? -10 : s2;
        int adjS3 = (s3 <= 0 && s3 >= -3) ? -10 : s3;
        rvStNuovo = (adjS1 * adjS2 * adjS3) / 30;

        ds1 = s1 - div;
        ds3 = s3 - div;
        riga90 = sa + ds1 - gainPick;
        riga115 = (int) (gainPick - (3.0 * div) + ds1);

        risA = sa - (curRoofLast + s1) - curRoofLast;
        risB = gainPick - gain;
        risC = curRoofLast - (curRoofLast + s1) - sa;
        tPk = (tkPlancia + risC - risA) / 2.0 - tkPlancia;

        prevS3p = s3p;
        s3p = gain - risA + tkPlancia;

        if (gainPick != 0 && tkPlancia != 0) {
            bar = (tkPlancia / (double) gainPick) - 3.0 * (gainPick / (double) tkPlancia);
        } else {
            bar = IndicatorUtils.UNDEF_VALUE;
        }
    }

    public int getCurRoofLast() { return curRoofLast; }
    public int getTicker() { return ticker; }
    public int getTpk() { return tpk; }
    public int getTpkTicker() { return tpkTicker; }
    public int getDiv() { return div; }
    public int getS1() { return s1; }
    public int getS2() { return s2; }
    public int getS3() { return s3; }
    public int getSa() { return sa; }
    public int getTkPlancia() { return tkPlancia; }
    public int getPrevTkPlancia() { return prevTkPlancia; }
    public int getPer() { return per; }
    public int getRvSt() { return rvSt; }
    public int getRvStNuovo() { return rvStNuovo; }
    public int getS3p() { return s3p; }
    public int getPrevS3p() { return prevS3p; }
    public int getDs1() { return ds1; }
    public int getDs3() { return ds3; }
    public int getRiga90() { return riga90; }
    public int getRiga115() { return riga115; }
    public int getRisA() { return risA; }
    public int getRisB() { return risB; }
    public int getRisC() { return risC; }
    public double gettPk() { return tPk; }
    public double getBar() { return bar; }
    public int getTicksSinceTrade() { return ticksSinceTrade; }
    public int getS3PbCount() { return s3PbCount; }
    public void incrementS3PbCount() { this.s3PbCount++; }
    public void resetS3PbCount() { this.s3PbCount = 0; }

    public boolean[] getSpvGroups() { return spvGroups; }
    public boolean hasAnySpvGroup() { return spvGroups[0] || spvGroups[1] || spvGroups[2]; }
    public boolean isSpvBlink() { return spvBlink; }
    public void setSpvBlink(boolean spvBlink) { this.spvBlink = spvBlink; }
    public boolean isS3pLpk() { return s3pLpk; }
    public void setS3pLpk(boolean s3pLpk) { this.s3pLpk = s3pLpk; }
    public boolean isS3pb() { return s3pb; }
    public void setS3pb(boolean s3pb) { this.s3pb = s3pb; }
    public boolean isS3pPp() { return s3pPp; }
    public void setS3pPp(boolean s3pPp) { this.s3pPp = s3pPp; }
    public boolean isEcliPreallarme() { return ecliPreallarme; }
    public void setEcliPreallarme(boolean ecliPreallarme) { this.ecliPreallarme = ecliPreallarme; }
}
