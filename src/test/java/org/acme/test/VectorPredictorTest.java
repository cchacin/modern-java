package org.acme.test;

import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class VectorPredictorTest implements WithAssertions {

    @Nested
    class Predictions {

        @Test
        void shouldReturnNaNOnInvalidInput() {
            assertThat(VectorPredictor.predictNextValue(null)).isNaN();
            assertThat(VectorPredictor.predictNextValue(new double[] {})).isNaN();
            assertThat(VectorPredictor.predictNextValue(new double[] {42.0})).isNaN();
        }

        @Test
        void shouldPredictConstantValue() {
            double[] history = {10.0, 10.0, 10.0, 10.0, 10.0};
            assertThat(VectorPredictor.predictNextValue(history)).isCloseTo(10.0, within(1e-9));
        }

        @Test
        void shouldPredictIncreasingLinearTrend() {
            double[] history = {1.0, 2.0, 3.0, 4.0, 5.0};
            assertThat(VectorPredictor.predictNextValue(history)).isCloseTo(6.0, within(1e-9));
        }

        @Test
        void shouldPredictDecreasingLinearTrend() {
            double[] history = {10.0, 8.0, 6.0, 4.0, 2.0};
            assertThat(VectorPredictor.predictNextValue(history)).isCloseTo(0.0, within(1e-9));
        }
    }

    @Nested
    class VectorOperations {

        @Test
        void shouldCalculateSumOfArray() {
            double[] arr = {1.5, 2.5, 3.5, 4.5};
            assertThat(VectorPredictor.sum(arr)).isCloseTo(12.0, within(1e-9));
        }

        @Test
        void shouldCalculateDotProduct() {
            double[] a = {1.0, 2.0, 3.0};
            double[] b = {4.0, 5.0, 6.0};
            // 1*4 + 2*5 + 3*6 = 4 + 10 + 18 = 32
            assertThat(VectorPredictor.dotProduct(a, b)).isCloseTo(32.0, within(1e-9));
        }

        @Test
        void shouldThrowOnMismatchingLengthsForDotProduct() {
            assertThatThrownBy(
                            () ->
                                    VectorPredictor.dotProduct(
                                            new double[] {1.0}, new double[] {1.0, 2.0}))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Arrays must have the same length");
        }
    }
}
