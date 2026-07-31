package org.acme.test;

import java.util.List;
import java.util.stream.Stream;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;

class TelemetryGatherersPropertiesTest implements WithAssertions {

    @Property
    void constantValueProducesConstantAverage(
            @ForAll @DoubleRange(min = -100.0, max = 1000.0) double value,
            @ForAll @IntRange(min = 1, max = 50) int windowSize,
            @ForAll @IntRange(min = 1, max = 100) int size) {

        var inputs = Stream.generate(() -> value).limit(size).toList();

        var averages =
                inputs.stream().gather(TelemetryGatherers.movingAverage(windowSize)).toList();

        assertThat(averages).hasSize(size);
        for (var avg : averages) {
            assertThat(avg).isCloseTo(value, offset(1e-9));
        }
    }

    @Property
    void averageIsAlwaysBoundedByMinAndMaxOfWindow(
            @ForAll @Size(min = 1, max = 100)
                    List<@DoubleRange(min = -100.0, max = 1000.0) Double> inputs,
            @ForAll @IntRange(min = 1, max = 20) int windowSize) {

        var averages =
                inputs.stream().gather(TelemetryGatherers.movingAverage(windowSize)).toList();

        assertThat(averages).hasSize(inputs.size());

        for (var i = 0; i < inputs.size(); i++) {
            var start = Math.max(0, i - windowSize + 1);
            var window = inputs.subList(start, i + 1);
            var min = window.stream().mapToDouble(d -> d).min().orElseThrow();
            var max = window.stream().mapToDouble(d -> d).max().orElseThrow();
            var avg = averages.get(i);

            assertThat(avg).isGreaterThanOrEqualTo(min - 1e-9);
            assertThat(avg).isLessThanOrEqualTo(max + 1e-9);
        }
    }
}
