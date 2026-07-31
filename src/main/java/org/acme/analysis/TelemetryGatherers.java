package org.acme.analysis;

import java.util.stream.Gatherer;
import org.acme.model.*;

public final class TelemetryGatherers {

    private TelemetryGatherers() {}

    /**
     * Creates a Gatherer that calculates the rolling (moving) average of double values over a
     * sliding window.
     *
     * @param windowSize the size of the sliding window
     * @return a gatherer that emits rolling averages
     */
    public static Gatherer<Double, ?, Double> movingAverage(int windowSize) {
        if (windowSize <= 0) {
            throw new IllegalArgumentException("Window size must be greater than 0");
        }

        return Gatherer.ofSequential(
                () -> new MovingAverageState(windowSize),
                (state, element, downstream) -> state.addAndPush(element, downstream));
    }
}
