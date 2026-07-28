package org.acme;

import java.util.stream.Gatherer;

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

        class MovingAverageState {
            final double[] window = new double[windowSize];
            int head = 0;
            int size = 0;
            double sum = 0.0;

            boolean addAndPush(double value, Gatherer.Downstream<? super Double> downstream) {
                if (size == window.length) {
                    sum -= window[head];
                    window[head] = value;
                    head = (head + 1) % window.length;
                } else {
                    window[(head + size) % window.length] = value;
                    size++;
                }
                sum += value;
                double avg = sum / size;
                return downstream.push(avg);
            }
        }

        return Gatherer.ofSequential(
                MovingAverageState::new,
                (state, element, downstream) -> state.addAndPush(element, downstream));
    }
}
