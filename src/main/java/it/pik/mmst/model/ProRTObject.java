package it.pik.mmst.model;

import java.io.Serializable;

/**
 * Real-time object model ported from C++ CProRTObject class.
 * Holds tick and order book/log status for DDE display and table logging.
 */
public class ProRTObject implements Serializable {

    private static final long serialVersionUID = 1L;

    private String time;
    private String strValue;
    private String strDeltaTicks;
    private String strDeltaVolume;

    private String strSLog;
    private String strAzSLog;
    private String strRLog;
    private String strILog;
    private String strAzLog;

    private boolean circleOnS;
    private double value;
    private int deltaTicks;
    private int deltaVolume;

    public ProRTObject() {
        this.time = "";
        this.strValue = "";
        this.strDeltaTicks = "";
        this.strDeltaVolume = "";
        this.strSLog = "";
        this.strAzSLog = "";
        this.strRLog = "";
        this.strILog = "";
        this.strAzLog = "";
        this.circleOnS = false;
        this.value = 0.0;
        this.deltaTicks = 0;
        this.deltaVolume = 0;
    }

    public ProRTObject(String time, String value, String strDeltaTicks, String deltaVolume, double lastValue) {
        this();
        this.time = time;
        this.strValue = value;
        this.strDeltaTicks = strDeltaTicks;
        this.strDeltaVolume = deltaVolume;
        this.value = lastValue;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getStrValue() {
        return strValue;
    }

    public void setStrValue(String strValue) {
        this.strValue = strValue;
    }

    public String getStrDeltaTicks() {
        return strDeltaTicks;
    }

    public void setStrDeltaTicks(String strDeltaTicks) {
        this.strDeltaTicks = strDeltaTicks;
    }

    public String getStrDeltaVolume() {
        return strDeltaVolume;
    }

    public void setStrDeltaVolume(String strDeltaVolume) {
        this.strDeltaVolume = strDeltaVolume;
    }

    public String getStrSLog() {
        return strSLog;
    }

    public void setStrSLog(String strSLog) {
        this.strSLog = strSLog;
    }

    public String getStrAzSLog() {
        return strAzSLog;
    }

    public void setStrAzSLog(String strAzSLog) {
        this.strAzSLog = strAzSLog;
    }

    public String getStrRLog() {
        return strRLog;
    }

    public void setStrRLog(String strRLog) {
        this.strRLog = strRLog;
    }

    public String getStrILog() {
        return strILog;
    }

    public void setStrILog(String strILog) {
        this.strILog = strILog;
    }

    public String getStrAzLog() {
        return strAzLog;
    }

    public void setStrAzLog(String strAzLog) {
        this.strAzLog = strAzLog;
    }

    public boolean isCircleOnS() {
        return circleOnS;
    }

    public void setCircleOnS(boolean circleOnS) {
        this.circleOnS = circleOnS;
    }

    public double getValue() {
        return value;
    }

    public void setValue(double value) {
        this.value = value;
    }

    public int getDeltaTicks() {
        return deltaTicks;
    }

    public void setDeltaTicks(int deltaTicks) {
        this.deltaTicks = deltaTicks;
    }

    public int getDeltaVolume() {
        return deltaVolume;
    }

    public void setDeltaVolume(int deltaVolume) {
        this.deltaVolume = deltaVolume;
    }
}
