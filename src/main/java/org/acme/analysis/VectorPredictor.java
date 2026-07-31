package org.acme.analysis;

import jdk.incubator.vector.DoubleVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import org.acme.model.*;

public final class VectorPredictor {

    private static final LazyConstant<VectorSpecies<Double>> SPECIES =
            LazyConstant.of(() -> DoubleVector.SPECIES_PREFERRED);

    private VectorPredictor() {}

    /**
     * Predicts the next value in a series using simple linear regression. Computes sum and dot
     * product operations using the JDK Vector API for SIMD acceleration.
     *
     * @param history the historical double data points
     * @return the predicted next double value, or Double.NaN if history has less than 2 elements
     */
    public static double predictNextValue(double[] history) {
        if (history == null || history.length < 2) {
            return Double.NaN;
        }

        var n = history.length;
        var x = new double[n];
        for (var i = 0; i < n; i++) {
            x[i] = i;
        }

        var sumX = sum(x);
        var sumY = sum(history);
        var sumXX = dotProduct(x, x);
        var sumXY = dotProduct(x, history);

        var denominator = n * sumXX - sumX * sumX;
        if (Math.abs(denominator) < 1e-9) {
            return history[n - 1]; // Return last value if slope is vertical or degenerate
        }

        var slope = (n * sumXY - sumX * sumY) / denominator;
        var intercept = (sumY - slope * sumX) / n;

        // Predict the value at the next index (n)
        return slope * n + intercept;
    }

    /** Computes the sum of elements in a double array using Vector API. */
    public static double sum(double[] a) {
        var species = SPECIES.get();
        var limit = species.loopBound(a.length);
        var sumVector = DoubleVector.zero(species);
        var i = 0;
        for (; i < limit; i += species.length()) {
            var va = DoubleVector.fromArray(species, a, i);
            sumVector = sumVector.add(va);
        }
        var sum = sumVector.reduceLanes(VectorOperators.ADD);
        for (; i < a.length; i++) {
            sum += a[i];
        }
        return sum;
    }

    /** Computes the dot product of two double arrays using Vector API. */
    public static double dotProduct(double[] a, double[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("Arrays must have the same length");
        }
        var species = SPECIES.get();
        var limit = species.loopBound(a.length);
        var sumVector = DoubleVector.zero(species);
        var i = 0;
        for (; i < limit; i += species.length()) {
            var va = DoubleVector.fromArray(species, a, i);
            var vb = DoubleVector.fromArray(species, b, i);
            sumVector = va.mul(vb).add(sumVector);
        }
        var sum = sumVector.reduceLanes(VectorOperators.ADD);
        for (; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }
}
