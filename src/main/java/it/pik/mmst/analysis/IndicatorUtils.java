package it.pik.mmst.analysis;

import it.pik.mmst.model.Tick;

/**
 * Technical indicators and mathematical utility functions ported from C++ MMUtils.cpp.
 * Includes Linear Regression, Time Series Forecast (TSA), Exponential Moving Average (EMA),
 * ATR (Average True Range), Supertrend, and time converters.
 */
public final class IndicatorUtils {

    public static final double UNDEF_VALUE = Tick.UNDEF_VALUE;

    private IndicatorUtils() {
    }

    /**
     * Calculates Linear Regression Indicator:
     * offset + (slope * candleID)
     */
    public static double getLinearRegressionIndicator(double candleId, int nPeriods, int[] pX, double[] pY) {
        if (candleId == UNDEF_VALUE || nPeriods <= 0 || pX == null || pY == null || pX.length < nPeriods || pY.length < nPeriods) {
            return UNDEF_VALUE;
        }

        double xySum = 0;
        long xSum = 0;
        double ySum = 0;
        double xQuadSum = 0;

        for (int i = 0; i < nPeriods; i++) {
            xySum += ((double) pX[i] * pY[i]);
            xSum += pX[i];
            ySum += pY[i];
            xQuadSum += ((double) pX[i] * pX[i]);
        }

        double xSumQuad = ((double) xSum * xSum);
        double denom = ((nPeriods * xQuadSum) - xSumQuad);
        if (Math.abs(denom) < 1e-12) {
            return UNDEF_VALUE;
        }

        double slope = ((nPeriods * xySum) - (xSum * ySum)) / denom;
        double offset = (ySum - (slope * xSum)) / nPeriods;

        return offset + (slope * candleId);
    }

    /**
     * Calculates Linear Regression Slope:
     * ((nPeriods * xySum) - (xSum * ySum)) / ((nPeriods * xQuadSum) - xSumQuad)
     */
    public static double getLinearRegressionSlope(int nPeriods, int[] pX, double[] pY) {
        if (nPeriods <= 0 || pX == null || pY == null || pX.length < nPeriods || pY.length < nPeriods) {
            return UNDEF_VALUE;
        }

        double xySum = 0;
        long xSum = 0;
        double ySum = 0;
        double xQuadSum = 0;

        for (int i = 0; i < nPeriods; i++) {
            xySum += ((double) pX[i] * pY[i]);
            xSum += pX[i];
            ySum += pY[i];
            xQuadSum += ((double) pX[i] * pX[i]);
        }

        double xSumQuad = ((double) xSum * xSum);
        double denom = ((nPeriods * xQuadSum) - xSumQuad);
        if (Math.abs(denom) < 1e-12) {
            return UNDEF_VALUE;
        }

        return ((nPeriods * xySum) - (xSum * ySum)) / denom;
    }

    /**
     * Calculates Time Series Forecast:
     * TSAGetTimeSeriesForecast = slope + linRegr
     */
    public static double getTimeSeriesForecast(double candleId, int nPeriods, int[] pX, double[] pY) {
        if (nPeriods <= 0 || pX == null || pY == null) {
            return UNDEF_VALUE;
        }

        double linRegr = getLinearRegressionIndicator(candleId, nPeriods, pX, pY);
        double slope = getLinearRegressionSlope(nPeriods, pX, pY);

        if (linRegr == UNDEF_VALUE || slope == UNDEF_VALUE) {
            return UNDEF_VALUE;
        }

        return slope + linRegr;
    }

    /**
     * Calculates Exponential Moving Average:
     * alpha = 2 / (nPeriods + 1)
     * EMA = (refValue * alpha) + (prevEma * (1 - alpha))
     */
    public static double getEma(int nPeriods, double prevEma, double refValue) {
        if (nPeriods <= 0 || prevEma == UNDEF_VALUE || refValue == UNDEF_VALUE || prevEma == 0.0 || refValue == 0.0) {
            return UNDEF_VALUE;
        }

        double mainPerc = 2.0 / (double) (nPeriods + 1);
        return (refValue * mainPerc) + (prevEma * (1.0 - mainPerc));
    }

    /**
     * Checks if two values have discordant algebraic signs.
     */
    public static boolean areSignsDiscordant(double v1, double v2) {
        return (v1 > 0.0 && v2 < 0.0) || (v1 < 0.0 && v2 > 0.0);
    }

    /**
     * Converts seconds from midnight to HH:mm:ss string.
     */
    public static String fromMidnightSecondsToTime(long seconds) {
        if (seconds < 0 || seconds > 86400) {
            return "00:00:00";
        }
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        return String.format("%02d:%02d:%02d", h, m, s);
    }

    /**
     * Parses HH:mm:ss or HH:mm string to seconds from midnight.
     */
    public static long parseTimeToSeconds(String timeStr) {
        if (timeStr == null || timeStr.trim().isEmpty()) {
            return 0;
        }
        String[] parts = timeStr.trim().split(":");
        try {
            long h = Long.parseLong(parts[0]);
            long m = parts.length > 1 ? Long.parseLong(parts[1]) : 0;
            long s = parts.length > 2 ? Long.parseLong(parts[2]) : 0;
            return (h * 3600) + (m * 60) + s;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
