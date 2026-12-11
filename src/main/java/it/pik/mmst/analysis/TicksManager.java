package it.pik.mmst.analysis;

import it.pik.mmst.model.Tick;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages in-memory market ticks collection, ported from C++ CTicksManager.
 * Supports efficient sequential lookup, addition, iteration, and volume differential calculation.
 */
public class TicksManager {

    private final List<Tick> ticks = new ArrayList<>();
    private int lastTotalVolume = 0;

    public synchronized void addTick(Tick tick) {
        if (tick == null) return;

        // Calculate delta volume if total volume is accumulating
        if (tick.getDeltaVolume() == 0 && tick.getTotalVolume() > 0) {
            if (lastTotalVolume > 0 && tick.getTotalVolume() >= lastTotalVolume) {
                tick.setDeltaVolume(tick.getTotalVolume() - lastTotalVolume);
            } else {
                tick.setDeltaVolume(1);
            }
        }

        if (tick.getTotalVolume() > 0) {
            lastTotalVolume = tick.getTotalVolume();
        }

        ticks.add(tick);
    }

    public synchronized Tick getFirstTick() {
        return ticks.isEmpty() ? null : ticks.get(0);
    }

    public synchronized Tick getLastTick() {
        return ticks.isEmpty() ? null : ticks.get(ticks.size() - 1);
    }

    public synchronized Tick getTick(int index) {
        if (index >= 0 && index < ticks.size()) {
            return ticks.get(index);
        }
        return null;
    }

    public synchronized int getCount() {
        return ticks.size();
    }

    public synchronized List<Tick> getAllTicks() {
        return Collections.unmodifiableList(new ArrayList<>(ticks));
    }

    public synchronized void removeAll() {
        ticks.clear();
        lastTotalVolume = 0;
    }
}
