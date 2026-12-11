package it.pik.mmst.engine.ga;

import it.pik.mmst.engine.TradingEngine;
import it.pik.mmst.engine.TradingStrategyConfig;
import it.pik.mmst.model.Tick;
import it.pik.mmst.model.enums.TradingType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Genetic Algorithm Optimizer ported from C++ CGeneticAlgorithm, CPopulation, and CGeneration.
 * Optimizes trading parameters across SQLite historical tick sessions.
 */
public class GeneticOptimizer {

    private static final Logger logger = LoggerFactory.getLogger(GeneticOptimizer.class);

    public interface OptimizationProgressListener {
        void onGenerationCompleted(int generation, int totalGenerations, Chromosome bestChromosome);
    }

    private final List<Tick> historicalTicks;
    private final int populationSize;
    private final int maxGenerations;
    private final double mutationRate;
    private final OptimizationProgressListener listener;

    private List<Chromosome> currentPopulation = new ArrayList<>();
    private Chromosome bestOverallChromosome = null;

    public GeneticOptimizer(List<Tick> historicalTicks, int populationSize, int maxGenerations,
                            double mutationRate, OptimizationProgressListener listener) {
        this.historicalTicks = historicalTicks != null ? historicalTicks : Collections.emptyList();
        this.populationSize = populationSize > 0 ? populationSize : 30;
        this.maxGenerations = maxGenerations > 0 ? maxGenerations : 15;
        this.mutationRate = mutationRate > 0.0 ? mutationRate : 0.15;
        this.listener = listener;
    }

    public List<Chromosome> runOptimization() {
        if (historicalTicks.isEmpty()) {
            logger.warn("Cannot run optimization on empty tick list.");
            return Collections.emptyList();
        }

        logger.info("Starting Genetic Optimization: {} ticks, popSize={}, maxGen={}",
                historicalTicks.size(), populationSize, maxGenerations);

        // 1. Initialize random population
        currentPopulation = initializeRandomPopulation();

        for (int gen = 1; gen <= maxGenerations; gen++) {
            // 2. Evaluate fitness for all chromosomes
            for (Chromosome chr : currentPopulation) {
                evaluateChromosome(chr);
            }

            // 3. Sort chromosomes by fitness (best first)
            Collections.sort(currentPopulation);

            Chromosome genBest = currentPopulation.get(0);
            if (bestOverallChromosome == null || genBest.getFitness() > bestOverallChromosome.getFitness()) {
                bestOverallChromosome = genBest.clone();
            }

            logger.info("Generation {}/{} completed. Gen Best: Profit={}, Ops={}, Fitness={}",
                    gen, maxGenerations, genBest.getProfit(), genBest.getOperationsCount(), genBest.getFitness());

            if (listener != null) {
                listener.onGenerationCompleted(gen, maxGenerations, genBest);
            }

            if (gen < maxGenerations) {
                // 4. Create next generation
                currentPopulation = evolvePopulation(currentPopulation);
            }
        }

        Collections.sort(currentPopulation);
        return currentPopulation;
    }

    private void evaluateChromosome(Chromosome chr) {
        TradingStrategyConfig cfg = chr.getConfig();
        TradingEngine engine = new TradingEngine(cfg);
        engine.setTradingType(TradingType.OPTIMIZER);

        for (Tick tick : historicalTicks) {
            engine.onTick(tick);
        }

        // Close any remaining open trade at the end of the simulation
        Tick lastTick = historicalTicks.get(historicalTicks.size() - 1);
        if (engine.getPosition() != 0) {
            engine.goFlat(lastTick.getLastValue(), "End of Simulation");
        }

        chr.evaluateFitness(engine.getTotalProfit(), engine.getOperationsCount());
    }

    private List<Chromosome> initializeRandomPopulation() {
        List<Chromosome> pop = new ArrayList<>(populationSize);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        for (int i = 0; i < populationSize; i++) {
            TradingStrategyConfig cfg = new TradingStrategyConfig();
            // Randomize parameters within sensible trading bounds
            cfg.setCandleSize(rnd.nextInt(5, 51) * 10.0); // 50 to 500
            cfg.setcPeriods(rnd.nextInt(5, 31)); // 5 to 30
            cfg.setSupertrendPeriods(rnd.nextInt(5, 25)); // 5 to 25
            cfg.setSupertrendMult(rnd.nextDouble(1.5, 4.5)); // 1.5 to 4.5
            cfg.setDs1(rnd.nextDouble(0.5, 3.0));
            cfg.setDs3(rnd.nextDouble(1.0, 5.0));

            pop.add(new Chromosome(i, cfg));
        }

        removeTwins(pop);
        return pop;
    }

    private List<Chromosome> evolvePopulation(List<Chromosome> population) {
        List<Chromosome> nextGen = new ArrayList<>(populationSize);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        // Elitism: keep top 20%
        int eliteCount = Math.max(2, populationSize / 5);
        for (int i = 0; i < eliteCount && i < population.size(); i++) {
            nextGen.add(population.get(i).clone());
        }

        // Breed remaining chromosomes
        while (nextGen.size() < populationSize) {
            Chromosome parent1 = selectParent(population);
            Chromosome parent2 = selectParent(population);

            Chromosome child = crossover(parent1, parent2, nextGen.size());
            if (rnd.nextDouble() < mutationRate) {
                mutate(child);
            }
            nextGen.add(child);
        }

        removeTwins(nextGen);
        return nextGen;
    }

    private Chromosome selectParent(List<Chromosome> population) {
        // Tournament selection of size 3
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Chromosome best = population.get(rnd.nextInt(population.size()));
        for (int i = 0; i < 2; i++) {
            Chromosome competitor = population.get(rnd.nextInt(population.size()));
            if (competitor.compareTo(best) < 0) {
                best = competitor;
            }
        }
        return best;
    }

    private Chromosome crossover(Chromosome p1, Chromosome p2, int newId) {
        TradingStrategyConfig c1 = p1.getConfig();
        TradingStrategyConfig c2 = p2.getConfig();
        TradingStrategyConfig childCfg = new TradingStrategyConfig();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        childCfg.setCandleSize(rnd.nextBoolean() ? c1.getCandleSize() : c2.getCandleSize());
        childCfg.setcPeriods(rnd.nextBoolean() ? c1.getcPeriods() : c2.getcPeriods());
        childCfg.setSupertrendPeriods(rnd.nextBoolean() ? c1.getSupertrendPeriods() : c2.getSupertrendPeriods());
        childCfg.setSupertrendMult(rnd.nextBoolean() ? c1.getSupertrendMult() : c2.getSupertrendMult());
        childCfg.setDs1(rnd.nextBoolean() ? c1.getDs1() : c2.getDs1());
        childCfg.setDs3(rnd.nextBoolean() ? c1.getDs3() : c2.getDs3());

        return new Chromosome(newId, childCfg);
    }

    private void mutate(Chromosome chr) {
        TradingStrategyConfig cfg = chr.getConfig();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int gene = rnd.nextInt(6);

        switch (gene) {
            case 0 -> cfg.setCandleSize(Math.max(50.0, cfg.getCandleSize() + (rnd.nextInt(-2, 3) * 10.0)));
            case 1 -> cfg.setcPeriods(Math.max(3, cfg.getcPeriods() + rnd.nextInt(-2, 3)));
            case 2 -> cfg.setSupertrendPeriods(Math.max(3, cfg.getSupertrendPeriods() + rnd.nextInt(-2, 3)));
            case 3 -> cfg.setSupertrendMult(Math.max(1.0, cfg.getSupertrendMult() + rnd.nextDouble(-0.5, 0.5)));
            case 4 -> cfg.setDs1(Math.max(0.2, cfg.getDs1() + rnd.nextDouble(-0.3, 0.3)));
            case 5 -> cfg.setDs3(Math.max(0.5, cfg.getDs3() + rnd.nextDouble(-0.5, 0.5)));
        }
    }

    private void removeTwins(List<Chromosome> pop) {
        for (int i = 0; i < pop.size(); i++) {
            for (int j = i + 1; j < pop.size(); j++) {
                if (pop.get(i).isTwin(pop.get(j))) {
                    // Mutate twin
                    mutate(pop.get(j));
                }
            }
        }
    }

    public Chromosome getBestOverallChromosome() {
        return bestOverallChromosome;
    }
}
