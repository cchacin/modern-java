package org.acme;

import jdk.incubator.vector.DoubleVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

public final class VectorPredictor {

    private static final VectorSpecies<Double> SPECIES = DoubleVector.SPECIES_PREFERRED;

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

        int n = history.length;
        double[] x = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = i;
        }

        double sumX = sum(x);
        double sumY = sum(history);
        double sumXX = dotProduct(x, x);
        double sumXY = dotProduct(x, history);

        double denominator = n * sumXX - sumX * sumX;
        if (Math.abs(denominator) < 1e-9) {
            return history[n - 1]; // Return last value if slope is vertical or degenerate
        }

        double slope = (n * sumXY - sumX * sumY) / denominator;
        double intercept = (sumY - slope * sumX) / n;

        // Predict the value at the next index (n)
        return slope * n + intercept;
    }

    /** Computes the sum of elements in a double array using Vector API. */
    public static double sum(double[] a) {
        int limit = SPECIES.loopBound(a.length);
        var sumVector = DoubleVector.zero(SPECIES);
        int i = 0;
        for (; i < limit; i += SPECIES.length()) {
            var va = DoubleVector.fromArray(SPECIES, a, i);
            sumVector = sumVector.add(va);
        }
        double sum = sumVector.reduceLanes(VectorOperators.ADD);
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
        int limit = SPECIES.loopBound(a.length);
        var sumVector = DoubleVector.zero(SPECIES);
        int i = 0;
        for (; i < limit; i += SPECIES.length()) {
            var va = DoubleVector.fromArray(SPECIES, a, i);
            var vb = DoubleVector.fromArray(SPECIES, b, i);
            sumVector = va.mul(vb).add(sumVector);
        }
        double sum = sumVector.reduceLanes(VectorOperators.ADD);
        for (; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }
}
