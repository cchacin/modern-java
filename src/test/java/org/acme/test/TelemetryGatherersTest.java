package org.acme.test;

import java.util.List;
import java.util.stream.Stream;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TelemetryGatherersTest implements WithAssertions {

    @Nested
    class MovingAverage {

        @Test
        void shouldCalculateMovingAverageForWindowSizeThree() {
            List<Double> result =
                    Stream.of(10.0, 20.0, 30.0, 40.0, 50.0)
                            .gather(TelemetryGatherers.movingAverage(3))
                            .toList();

            // Expected calculations:
            // 1. [10.0] -> sum = 10.0, size = 1 -> avg = 10.0
            // 2. [10.0, 20.0] -> sum = 30.0, size = 2 -> avg = 15.0
            // 3. [10.0, 20.0, 30.0] -> sum = 60.0, size = 3 -> avg = 20.0
            // 4. [20.0, 30.0, 40.0] -> sum = 90.0, size = 3 -> avg = 30.0
            // 5. [30.0, 40.0, 50.0] -> sum = 120.0, size = 3 -> avg = 40.0
            assertThat(result).containsExactly(10.0, 15.0, 20.0, 30.0, 40.0);
        }

        @Test
        void shouldThrowExceptionForInvalidWindowSize() {
            assertThatThrownBy(() -> TelemetryGatherers.movingAverage(0))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Window size must be greater than 0");
        }
    }
}
