package it.pik.mmst.engine.ga;

import it.pik.mmst.engine.TradingStrategyConfig;

import java.io.Serializable;
import java.util.Objects;

/**
 * Chromosome representation for Genetic Algorithm optimization,
 * ported from C++ CChromosome.
 */
public class Chromosome implements Comparable<Chromosome>, Serializable, Cloneable {

    private static final long serialVersionUID = 1L;

    public static final double UNDEF_VALUE = -123456789.0;

    private int id;
    private final TradingStrategyConfig config;
    private double fitness = UNDEF_VALUE;
    private int profit = 0;
    private int operationsCount = 0;

    public Chromosome(int id, TradingStrategyConfig config) {
        this.id = id;
        this.config = config != null ? config.clone() : new TradingStrategyConfig();
    }

    public void evaluateFitness(int profit, int operations) {
        this.profit = profit;
        this.operationsCount = operations;

        if (operations <= 2) {
            // Penalize chromosomes with too few operations
            this.fitness = profit - 10_000.0;
        } else {
            this.fitness = profit;
        }
    }

    @Override
    public int compareTo(Chromosome other) {
        if (other == null) return -1;
        // High fitness first
        if (this.fitness == UNDEF_VALUE && other.fitness == UNDEF_VALUE) return 0;
        if (this.fitness == UNDEF_VALUE) return 1;
        if (other.fitness == UNDEF_VALUE) return -1;

        int fitComp = Double.compare(other.fitness, this.fitness);
        if (fitComp != 0) return fitComp;

        // If equal fitness, prefer more operations
        return Integer.compare(other.operationsCount, this.operationsCount);
    }

    public boolean isTwin(Chromosome other) {
        if (other == null) return false;
        TradingStrategyConfig c1 = this.config;
        TradingStrategyConfig c2 = other.config;
        return Math.abs(c1.getCandleSize() - c2.getCandleSize()) < 0.001 &&
               c1.getcPeriods() == c2.getcPeriods() &&
               c1.getSupertrendPeriods() == c2.getSupertrendPeriods() &&
               Math.abs(c1.getSupertrendMult() - c2.getSupertrendMult()) < 0.001 &&
               Math.abs(c1.getDs1() - c2.getDs1()) < 0.001 &&
               Math.abs(c1.getDs3() - c2.getDs3()) < 0.001;
    }

    // Getters and Setters
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public TradingStrategyConfig getConfig() {
        return config;
    }

    public double getFitness() {
        return fitness;
    }

    public int getProfit() {
        return profit;
    }

    public int getOperationsCount() {
        return operationsCount;
    }

    @Override
    public Chromosome clone() {
        Chromosome copy = new Chromosome(this.id, this.config.clone());
        copy.fitness = this.fitness;
        copy.profit = this.profit;
        copy.operationsCount = this.operationsCount;
        return copy;
    }

    @Override
    public String toString() {
        return String.format("Chr[#%d: profit=%d, ops=%d, fitness=%.1f | %s]",
                id, profit, operationsCount, fitness, config);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Chromosome that = (Chromosome) o;
        return isTwin(that);
    }

    @Override
    public int hashCode() {
        return Objects.hash(config.getCandleSize(), config.getcPeriods(),
                config.getSupertrendPeriods(), config.getSupertrendMult(),
                config.getDs1(), config.getDs3());
    }
}
