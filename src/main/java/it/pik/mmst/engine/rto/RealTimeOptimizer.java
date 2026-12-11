package it.pik.mmst.engine.rto;

import it.pik.mmst.engine.TradingEngine;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.OptimizeMode;
import it.pik.mmst.model.enums.TradingType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Real-Time Optimizer ported from C++ CRealTimeOptimizerDlg, CRtOptAnalyzer, and RtOptReverseDecider.
 * Runs fast parameter grid scans over a sliding window of recent market ticks
 * according to the selected OptimizeMode, then decides the best configuration and reverse bias.
 */
public class RealTimeOptimizer {

    private static final Logger logger = LoggerFactory.getLogger(RealTimeOptimizer.class);

    public record ScanResult(
            TradingStrategyConfig config,
            int profit,
            int operations,
            double score
    ) implements Comparable<ScanResult> {
        @Override
        public int compareTo(ScanResult o) {
            int cmp = Double.compare(o.score, this.score);
            if (cmp != 0) return cmp;
            cmp = Integer.compare(o.profit, this.profit);
            if (cmp != 0) return cmp;
            return Integer.compare(this.operations, o.operations);
        }
    }

    public record RealTimeDecision(
            boolean reverseRecommended,
            boolean allPositive,
            boolean allNegative,
            int positiveCount,
            int negativeCount,
            ScanResult bestScan,
            List<ScanResult> allScans,
            String summary
    ) {}

    private final TradingStrategyConfig baseConfig;
    private final OptimizeMode mode;
    private final int maxWindowTicks;

    public RealTimeOptimizer(TradingStrategyConfig baseConfig, OptimizeMode mode, int maxWindowTicks) {
        this.baseConfig = baseConfig != null ? baseConfig.clone() : new TradingStrategyConfig();
        this.mode = mode != null ? mode : OptimizeMode.ROSSA_DOUBLE_TRIX;
        this.maxWindowTicks = maxWindowTicks > 20 ? maxWindowTicks : 300;
    }

    public RealTimeDecision analyze(List<Tick> ticks) {
        if (ticks == null || ticks.size() < 10) {
            return new RealTimeDecision(false, false, false, 0, 0, null,
                    Collections.emptyList(), "Not enough ticks for Real-Time Optimization.");
        }

        int fromIdx = Math.max(0, ticks.size() - maxWindowTicks);
        List<Tick> window = ticks.subList(fromIdx, ticks.size());
        List<TradingStrategyConfig> candidates = buildCandidates();
        List<ScanResult> results = new ArrayList<>(candidates.size());

        for (TradingStrategyConfig cfg : candidates) {
            results.add(evaluateCandidate(cfg, window));
        }

        Collections.sort(results);

        int posCount = 0;
        int negCount = 0;
        boolean allPos = !results.isEmpty();
        boolean allNeg = !results.isEmpty();

        for (ScanResult r : results) {
            if (r.profit() > 0) posCount++;
            if (r.profit() < 0) negCount++;
            allPos &= (r.profit() > 0);
            allNeg &= (r.profit() < 0);
        }

        ScanResult best = chooseBestScan(results, allPos, allNeg);
        boolean reverseRecommended = allNeg || allPos || (best != null && Math.abs(best.profit()) > 0);

        String summary = String.format("Mode=%s | Window=%d ticks | Scans=%d (Pos=%d, Neg=%d) | Best Profit=%d pt (%d ops)",
                mode.getDescription(), window.size(), results.size(), posCount, negCount,
                best != null ? best.profit() : 0, best != null ? best.operations() : 0);
        logger.info("RT Optimizer finished: {}", summary);

        return new RealTimeDecision(reverseRecommended, allPos, allNeg, posCount, negCount,
                best, Collections.unmodifiableList(results), summary);
    }

    private ScanResult evaluateCandidate(TradingStrategyConfig cfg, List<Tick> window) {
        TradingEngine engine = new TradingEngine(cfg);
        engine.setTradingType(TradingType.OPTIMIZER);

        for (Tick t : window) {
            engine.onTick(t);
        }
        Tick last = window.get(window.size() - 1);
        if (engine.getPosition() != 0) {
            engine.goFlat(last.getLastValue(), "RT Opt End");
        }

        int profit = engine.getTotalProfit();
        int ops = engine.getOperationsCount();
        double score = computeScore(profit, ops, engine.getLossPickOverall());
        return new ScanResult(cfg, profit, ops, score);
    }

    private double computeScore(int profit, int ops, int lossPickOverall) {
        if (ops == 0) {
            return -10_000.0;
        }
        if (mode == OptimizeMode.ROSSA_ROSSA_MINLOSS) {
            // Reward profit while penalizing deep drawdown
            return profit + (lossPickOverall * 0.5);
        }
        return profit - (ops > 15 ? (ops - 15) * 2.0 : 0.0);
    }

    private ScanResult chooseBestScan(List<ScanResult> sortedResults, boolean allPos, boolean allNeg) {
        if (sortedResults.isEmpty()) return null;
        if (allPos || allNeg) {
            return sortedResults.get(0);
        }
        // Mixed situation ("SituazioneAMezzo"): prefer strongest absolute edge, tie-breaking by score
        ScanResult strongest = sortedResults.get(0);
        for (ScanResult r : sortedResults) {
            if (r.profit() > strongest.profit()
                    || (r.profit() == strongest.profit() && r.operations() < strongest.operations())) {
                strongest = r;
            }
        }
        return strongest;
    }

    private List<TradingStrategyConfig> buildCandidates() {
        List<TradingStrategyConfig> list = new ArrayList<>();
        double baseSize = Math.max(20.0, baseConfig.getCandleSize());
        int baseCPer = Math.max(4, baseConfig.getcPeriods());
        int baseStPer = Math.max(4, baseConfig.getSupertrendPeriods());

        switch (mode) {
            case ROSSA_ROSSA_MINLOSS -> {
                for (int cPer : new int[]{Math.max(4, baseCPer - 4), baseCPer, baseCPer + 4}) {
                    for (double mult : new double[]{2.0, 2.5, 3.0, 3.5}) {
                        for (double ds3 : new double[]{2.0, 3.0, 4.5}) {
                            TradingStrategyConfig c = baseConfig.clone();
                            c.setcPeriods(cPer);
                            c.setSupertrendMult(mult);
                            c.setDs3(ds3);
                            list.add(c);
                        }
                    }
                }
            }
            case CANDELE_PREZZO_DOUBLE_TRIX -> {
                for (double size : new double[]{Math.max(20.0, baseSize * 0.5), baseSize, baseSize * 1.5}) {
                    for (int cPer : new int[]{Math.max(4, baseCPer - 3), baseCPer, baseCPer + 3}) {
                        for (int stPer : new int[]{Math.max(4, baseStPer - 2), baseStPer, baseStPer + 2}) {
                            TradingStrategyConfig c = baseConfig.clone();
                            c.setCandleSize(size);
                            c.setDoubleCandleSize(size * 2.0);
                            c.setTrixCandleSize(size * 4.0);
                            c.setcPeriods(cPer);
                            c.setSupertrendPeriods(stPer);
                            c.setUseMultiTimeframeFilter(true);
                            list.add(c);
                        }
                    }
                }
            }
            case ROSSA_DOUBLE_TRIX -> {
                for (int cPer : new int[]{Math.max(4, baseCPer - 4), baseCPer, baseCPer + 4}) {
                    for (int doublePer : new int[]{12, 20, 28}) {
                        for (int trixPer : new int[]{20, 30, 40}) {
                            TradingStrategyConfig c = baseConfig.clone();
                            c.setcPeriods(cPer);
                            c.setDoubleCPeriods(doublePer);
                            c.setTrixCPeriods(trixPer);
                            c.setUseMultiTimeframeFilter(true);
                            list.add(c);
                        }
                    }
                }
            }
        }
        return list;
    }
}
