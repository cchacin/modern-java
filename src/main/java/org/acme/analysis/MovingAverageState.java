package org.acme.analysis;

import java.util.stream.Gatherer;
import org.acme.model.*;

class MovingAverageState {
    private final double[] window;
    private int head = 0;
    private int size = 0;
    private double sum = 0.0;

    public MovingAverageState(int windowSize) {
        if (windowSize <= 0) {
            throw new IllegalArgumentException("Window size must be greater than 0");
        }
        this.window = new double[windowSize];
    }

    public boolean addAndPush(double value, Gatherer.Downstream<? super Double> downstream) {
        if (size == window.length) {
            sum -= window[head];
            window[head] = value;
            head = (head + 1) % window.length;
        } else {
            window[(head + size) % window.length] = value;
            size++;
        }
        sum += value;
        var avg = sum / size;
        return downstream.push(avg);
    }
}
