package it.pik.mmst.engine;

import it.pik.mmst.analysis.IndicatorUtils;

/**
 * Port of MonitorDDE C++ secondary reversal evaluators:
 * - ValutaReverseEclissi
 * - ValutaReverseSpv (+ CheckGruppiSpv groups 0/1/2)
 * - ValutaReverseS3p
 * - ValutaReverseSc
 * - ValutaReverseTeam (multi-timeframe Primary/Double/Trix consensus)
 */
public final class SecondaryStrategyEvaluator {

    private SecondaryStrategyEvaluator() {
    }

    /**
     * Evaluates enabled MonitorDDE secondary reversal rules for an open position.
     *
     * @return reversal reason string if any enabled rule fires, or {@code null} otherwise
     */
    public static String evaluate(TradingStrategyConfig cfg, TradingPlanciaMetrics m,
                                  int position, double currentPrice, int gain, int gainPick, int lossPick,
                                  double cForecast, double doubleCForecast, double trixCForecast,
                                  double supertrend, double doubleSupertrend, double trixSupertrend) {
        if (position == 0 || cfg == null || m == null) {
            return null;
        }

        if (cfg.isEclissiEnabled() && evaluateEclissi(cfg, m, gainPick)) {
            return "Eclissi Plancia Reverse";
        }
        if ((cfg.isSpvEnabled() || cfg.isSpv8Enabled()) && evaluateSpv(cfg, m, gainPick)) {
            return "SPV Reverse";
        }
        if (cfg.isS3pEnabled() && evaluateS3p(cfg, m, gain, gainPick, lossPick)) {
            return "S3P Reverse";
        }
        if (cfg.isScEnabled() && evaluateSc(cfg, m, gain, gainPick, lossPick)) {
            return "SC Reverse";
        }
        if (cfg.isTeamEnabled() && evaluateTeam(position, currentPrice,
                cForecast, doubleCForecast, trixCForecast,
                supertrend, doubleSupertrend, trixSupertrend)) {
            return "Team Multi-TF Reverse";
        }

        return null;
    }

    /**
     * Port of CTrading::ValutaReverseEclissi.
     */
    static boolean evaluateEclissi(TradingStrategyConfig cfg, TradingPlanciaMetrics m, int gainPick) {
        int tk = m.getTkPlancia();
        int sa = m.getSa();
        int div = m.getDiv();
        int s1 = m.getS1();
        int s2 = m.getS2();
        int s3 = m.getS3();
        int ds1 = m.getDs1();
        int riga90 = m.getRiga90();
        int riga115 = m.getRiga115();
        int risA = m.getRisA();
        int risB = m.getRisB();
        int risC = -s1 - sa;
        double bar = m.getBar();
        int tPkInt = (int) ((tk - risB) / 2.0 - tk);

        boolean preAllarme = !m.isEcliPreallarme();
        boolean b1 = (Math.abs(riga90) == gainPick && gainPick == Math.abs(riga115))
                && (m.getRvStNuovo() == -33)
                && (tPkInt == 0 && (bar == 0.0 || bar == IndicatorUtils.UNDEF_VALUE)
                    && tk == 0 && sa == 0 && div == 0 && s1 == 0 && s2 == 0 && s3 == 0
                    && risA == 0 && risB == 0 && risC == 0);
        preAllarme &= b1;
        b1 &= (riga90 <= -cfg.getEclissi90());

        if (!b1 && preAllarme && !m.isEcliPreallarme()) {
            m.setEcliPreallarme(true);
        }

        boolean b2 = (sa == 0 && div == 0 && s2 == 0 && s3 == 0)
                && (tk + risB + risC == 0)
                && (tk == riga90 + riga115)
                && (tk + riga115 <= 0 || tk == 0)
                && (tk * 2 == riga90 || tk - riga90 <= 5)
                && (gainPick >= 10 && riga115 >= 0 && risA != risB)
                && (risA > 20 || (riga90 + riga115 <= -50 && risA < 0))
                && (bar != IndicatorUtils.UNDEF_VALUE && bar >= 3.0);

        boolean reverse = b1 || b2;
        if (m.isEcliPreallarme()) {
            if (reverse) {
                m.setEcliPreallarme(false);
            } else {
                boolean preTrigger = gainPick >= 20
                        && (tk + gainPick <= 0)
                        && (gainPick + (div * -3) + ds1) >= 0
                        && (riga90 + riga115 <= -100)
                        && (m.getS3p() >= 30 && m.getS3p() >= gainPick);
                if (preTrigger) {
                    reverse = true;
                }
            }
        }
        return reverse;
    }

    /**
     * Port of CTrading::CheckGruppiSpv + CTrading::ValutaReverseSpv.
     */
    static boolean evaluateSpv(TradingStrategyConfig cfg, TradingPlanciaMetrics m, int gainPick) {
        m.resetSpvGroups();
        boolean[] groups = m.getSpvGroups();

        int s1 = m.getS1();
        int s2 = m.getS2();
        int s3 = m.getS3();
        int sa = m.getSa();
        int div = m.getDiv();
        int ds1 = m.getDs1();
        int ds3 = m.getDs3();
        int tk = m.getTkPlancia();
        int risA = m.getRisA();
        int risB = m.getRisB();
        int risC = m.getRisC();
        double tPk = m.gettPk();
        int riga90 = m.getRiga90();
        int riga115 = m.getRiga115();
        int per = m.getPer();
        int sSum = riga90 + riga115;

        if (cfg.isSpvEnabled()) {
            boolean g0 = (s2 == 0 && s3 == 0 && sa == 0 && div == 0 && ds3 == 0)
                    && (risB + risC + tk == 0)
                    && (tPk == 0.0)
                    && (s1 + risB == 0)
                    && (risC * 3 == risA)
                    && (riga115 - gainPick >= 0);
            if (per > 75) {
                g0 &= (sSum <= -cfg.getSpvS6() || sSum >= cfg.getSpvS6());
            }
            groups[0] = g0;

            boolean g1 = (tk == s1 && s1 == s3)
                    && (s2 == sa && sa == risB)
                    && (sa * 2 == div && div == risA)
                    && (s1 * 3 == ds1 && ds1 == ds3);
            if (per > 75) {
                g1 &= (sSum <= -cfg.getSpvS7() || sSum >= cfg.getSpvS7());
            }
            groups[1] = g1;
        }

        if (cfg.isSpv8Enabled()) {
            boolean b500 = m.getTicksSinceTrade() >= 500;
            boolean g2 = b500
                    && (tk == sa && sa == s3)
                    && (Math.abs(s1) == Math.abs(risB))
                    && (s2 + s3 == 0)
                    && (s3 + risA == 0)
                    && (risA + risC - div == 0)
                    && (m.getS3p() >= 30 && m.getS3p() >= gainPick)
                    && (sSum + riga90 >= 0)
                    && (m.getS3p() >= cfg.getSpv8S3p() || sSum >= gainPick);
            groups[2] = g2;
        }

        if (!m.hasAnySpvGroup()) {
            m.setSpvBlink(false);
            return false;
        }
        m.setSpvBlink(true);

        boolean b1 = (riga90 + gainPick <= 0) && (gainPick >= 25) && (per <= 80);
        boolean b2 = (riga90 + gainPick <= 0) && (gainPick <= 49 && gainPick > 15) && (per <= 50);
        boolean bSpv8 = !groups[0] && !groups[1] && groups[2];
        boolean bCondSpv8 = (per <= cfg.getSpv8Per()) && (sSum >= 0);

        return (!bSpv8 && (b1 || b2)) || (bSpv8 && bCondSpv8);
    }

    /**
     * Port of CTrading::ValutaReverseS3p.
     */
    static boolean evaluateS3p(TradingStrategyConfig cfg, TradingPlanciaMetrics m,
                               int gain, int gainPick, int lossPick) {
        if (gain == 0) return false;

        int s1 = m.getS1();
        int s2 = m.getS2();
        int s3 = m.getS3();
        int sa = m.getSa();
        int div = m.getDiv();
        int ds3 = m.getDs3();
        int tk = m.getTkPlancia();
        int s3p = m.getS3p();
        int riga90 = m.getRiga90();
        int riga115 = m.getRiga115();
        int sSum = riga90 + riga115;
        int risA = m.getRisA();
        int risB = m.getRisB();
        int risC = m.getRisC();
        double tPk = m.gettPk();
        double bar = m.getBar();
        boolean b300 = m.getTicksSinceTrade() >= 300;

        if (gain > 0 && cfg.isS3pPosEnabled()) {
            boolean b11 = (s1 + risB == 0)
                    && (s2 + s3 == 0)
                    && (div == risC * 2)
                    && b300
                    && (tk <= -10)
                    && (sa >= 10)
                    && (tk == ds3)
                    && (tk + risB + risC == 0)
                    && (sa * 2 == div);

            boolean b12 = (gainPick >= 40)
                    && (Math.abs(s3p) == Math.abs(riga115))
                    && (sSum != 0 && Math.abs(s3p - sSum) == Math.abs(riga90))
                    && (tk <= -20);

            if (b12) {
                m.setS3pPp(true);
            }
            return b11 || b12;
        }

        if (gain < 0 && cfg.isS3pNegEnabled()) {
            boolean barCheck = bar != IndicatorUtils.UNDEF_VALUE
                    && ((s3p / 10.0 >= bar) || (tk + bar == 0.0) || (s3p >= -5 * gainPick));
            boolean b11 = (s3p <= -cfg.getS3pNeg())
                    && barCheck
                    && (-2 * risC == div)
                    && (tPk + s3p >= 0);

            boolean b12 = false;
            if (cfg.isS3pLpkEnabled()) {
                b12 = (lossPick + sa <= -50)
                        && (gain <= -20)
                        && (risA >= 0)
                        && (risA < risB)
                        && (risB > risC);
            }

            boolean locked = false;
            if (tk == m.getPrevTkPlancia() && s3p == m.getPrevS3p()) {
                m.incrementS3PbCount();
                locked = m.getS3PbCount() >= 10;
            } else {
                m.resetS3PbCount();
            }

            boolean b14 = (gainPick <= 20)
                    && locked
                    && (s3p <= -cfg.getS3pNeg() || sSum >= cfg.getS3pS())
                    && (tPk >= 20 && tPk < 40)
                    && (div <= -80)
                    && (s3p >= -65);
            if (sSum < 200 && lossPick > -60) {
                b14 &= (risA >= 20 || risA <= -20 || risB >= 30) && (sa >= -20);
            }

            boolean b13 = (tk - sa >= 10)
                    && (s1 + s2 + risA == 0)
                    && (s3 - s1 - risC == 0 || s3 - s1 - (risC * 2.0) == 0.0)
                    && (s3p <= -50 || (gainPick == 0 && tk == 0 && s2 == 0 && s3p == 0))
                    && (risA < risB)
                    && (risA >= 0)
                    && (risB > risC);

            boolean result = b11 || b12 || b13 || b14;
            if (result && b12) m.setS3pLpk(true);
            if (result && b14) m.setS3pb(true);
            return result;
        }

        return false;
    }

    /**
     * Port of CTrading::ValutaReverseSc.
     */
    static boolean evaluateSc(TradingStrategyConfig cfg, TradingPlanciaMetrics m,
                              int gain, int gainPick, int lossPick) {
        if (gain == 0) return false;

        int risA = m.getRisA();
        int risB = m.getRisB();
        int risC = m.getRisC();
        double bar = m.getBar();

        if (gain > 0) {
            return (lossPick <= -20)
                    && (gainPick >= 10)
                    && (risA >= 10)
                    && (bar != IndicatorUtils.UNDEF_VALUE)
                    && ((bar >= 10.0 && risA <= 25) || (bar >= 5.0 && risA >= 25))
                    && (risA / (double) gain >= cfg.getScFrazP());
        } else {
            return (lossPick <= -20)
                    && (risB >= 10)
                    && (gain <= -10)
                    && (risB / (double) gain <= -cfg.getScFrazN())
                    && (risA >= 0)
                    && (risA < risB)
                    && (risB > risC)
                    && ((risA * 2.0) + m.getDiv() >= 1.0);
        }
    }

    /**
     * Port of CTrading::ValutaReverseTeam consensus across Primary, Double, and Trix series.
     */
    static boolean evaluateTeam(int position, double currentPrice,
                                double cForecast, double doubleCForecast, double trixCForecast,
                                double supertrend, double doubleSupertrend, double trixSupertrend) {
        if (cForecast == IndicatorUtils.UNDEF_VALUE
                || doubleCForecast == IndicatorUtils.UNDEF_VALUE
                || trixCForecast == IndicatorUtils.UNDEF_VALUE
                || supertrend == IndicatorUtils.UNDEF_VALUE
                || doubleSupertrend == IndicatorUtils.UNDEF_VALUE
                || trixSupertrend == IndicatorUtils.UNDEF_VALUE) {
            return false;
        }

        if (position == 1) {
            // All three timeframes (price vs forecast & supertrend) agree bearish
            return currentPrice < cForecast && currentPrice < doubleCForecast && currentPrice < trixCForecast
                    && currentPrice < supertrend && currentPrice < doubleSupertrend && currentPrice < trixSupertrend;
        } else if (position == -1) {
            // All three timeframes agree bullish
            return currentPrice > cForecast && currentPrice > doubleCForecast && currentPrice > trixCForecast
                    && currentPrice > supertrend && currentPrice > doubleSupertrend && currentPrice > trixSupertrend;
        }
        return false;
    }
}
