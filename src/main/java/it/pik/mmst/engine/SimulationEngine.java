package it.pik.mmst.engine;

import it.pik.mmst.model.Tick;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Historical simulation engine ported from CSimulationDlg and CMonitorDDEDlg.
 * Replays market ticks retrieved from SQLite database with variable speed playback,
 * step-by-step navigation, and fast non-blocking batch simulations.
 */
public class SimulationEngine {

    private static final Logger logger = LoggerFactory.getLogger(SimulationEngine.class);

    public interface SimulationListener {
        void onProgress(int currentTickIndex, int totalTicks, Tick currentTick);
        void onSimulationFinished(int totalTicks, int profit, int operations);
    }

    private final TradingEngine tradingEngine;
    private List<Tick> tickBuffer = new ArrayList<>();
    private int currentIndex = 0;

    private final AtomicBoolean playing = new AtomicBoolean(false);
    private int speedMultiplier = 1; // 1x, 2x, 5x, 10x
    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> playTask;
    private SimulationListener listener;

    public SimulationEngine(TradingEngine tradingEngine) {
        this.tradingEngine = tradingEngine;
    }

    public synchronized void loadTicks(List<Tick> ticks) {
        pause();
        this.tickBuffer = ticks != null ? new ArrayList<>(ticks) : new ArrayList<>();
        this.currentIndex = 0;
        tradingEngine.reset();
        logger.info("Loaded {} simulation ticks into SimulationEngine.", tickBuffer.size());
    }

    public synchronized void setListener(SimulationListener listener) {
        this.listener = listener;
    }

    public synchronized void play() {
        if (tickBuffer.isEmpty() || currentIndex >= tickBuffer.size()) {
            return;
        }

        if (playing.get()) {
            return;
        }

        playing.set(true);
        if (scheduler == null || scheduler.isShutdown()) {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "simulation-runner");
                t.setDaemon(true);
                return t;
            });
        }

        long delayMs = Math.max(5, 50 / speedMultiplier);
        playTask = scheduler.scheduleWithFixedDelay(this::playNextTick, 0, delayMs, TimeUnit.MILLISECONDS);
        logger.info("Simulation playback started at {}x speed.", speedMultiplier);
    }

    public synchronized void pause() {
        playing.set(false);
        if (playTask != null) {
            playTask.cancel(false);
            playTask = null;
        }
        logger.info("Simulation playback paused at tick {}/{}.", currentIndex, tickBuffer.size());
    }

    public synchronized boolean step() {
        pause();
        return playNextTick();
    }

    public synchronized void goToTick(int targetIndex) {
        pause();
        if (targetIndex < 0 || targetIndex >= tickBuffer.size()) {
            return;
        }

        if (targetIndex < currentIndex) {
            // Need to replay from start
            tradingEngine.reset();
            currentIndex = 0;
        }

        while (currentIndex < targetIndex) {
            Tick tick = tickBuffer.get(currentIndex++);
            tradingEngine.onTick(tick);
        }

        if (currentIndex < tickBuffer.size()) {
            Tick current = tickBuffer.get(currentIndex);
            tradingEngine.onTick(current);
            if (listener != null) {
                listener.onProgress(currentIndex, tickBuffer.size(), current);
            }
        }
    }

    public synchronized void goToTheEnd() {
        pause();
        fastSimulation();
    }

    public synchronized void goToReverse() {
        pause();
        int initialPos = tradingEngine.getPosition();
        while (currentIndex < tickBuffer.size()) {
            Tick tick = tickBuffer.get(currentIndex++);
            boolean posChanged = tradingEngine.onTick(tick);
            if (listener != null) {
                listener.onProgress(currentIndex, tickBuffer.size(), tick);
            }
            if (posChanged && tradingEngine.getPosition() != initialPos && tradingEngine.getPosition() != 0) {
                break;
            }
        }
    }

    public synchronized void fastSimulation() {
        pause();
        logger.info("Executing fast simulation over {} ticks...", tickBuffer.size());
        long start = System.currentTimeMillis();

        while (currentIndex < tickBuffer.size()) {
            Tick tick = tickBuffer.get(currentIndex++);
            tradingEngine.onTick(tick);
        }

        long elapsed = System.currentTimeMillis() - start;
        logger.info("Fast simulation completed in {} ms. Total profit: {}, Operations: {}",
                elapsed, tradingEngine.getTotalProfit(), tradingEngine.getOperationsCount());

        if (listener != null) {
            listener.onProgress(currentIndex, tickBuffer.size(),
                    !tickBuffer.isEmpty() ? tickBuffer.get(tickBuffer.size() - 1) : null);
            listener.onSimulationFinished(tickBuffer.size(), tradingEngine.getTotalProfit(), tradingEngine.getOperationsCount());
        }
    }

    private synchronized boolean playNextTick() {
        if (currentIndex >= tickBuffer.size()) {
            pause();
            if (listener != null) {
                listener.onSimulationFinished(tickBuffer.size(), tradingEngine.getTotalProfit(), tradingEngine.getOperationsCount());
            }
            return false;
        }

        Tick tick = tickBuffer.get(currentIndex++);
        tradingEngine.onTick(tick);

        if (listener != null) {
            listener.onProgress(currentIndex, tickBuffer.size(), tick);
        }
        return true;
    }

    public synchronized void setSpeed(int multiplier) {
        this.speedMultiplier = Math.max(1, multiplier);
        if (playing.get()) {
            pause();
            play();
        }
    }

    public synchronized void shutdown() {
        pause();
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    public synchronized boolean isPlaying() {
        return playing.get();
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public int getTotalTicks() {
        return tickBuffer.size();
    }

    public TradingEngine getTradingEngine() {
        return tradingEngine;
    }
}
