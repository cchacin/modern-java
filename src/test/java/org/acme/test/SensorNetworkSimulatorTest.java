package org.acme.test;

import java.time.Duration;
import java.util.List;
import org.acme.SensorDevice;
import org.acme.SensorNetworkSimulator;
import org.acme.SensorType;
import org.acme.TelemetryAnalyzer;
import org.assertj.core.api.WithAssertions;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SensorNetworkSimulatorTest implements WithAssertions {

    @Nested
    class SimulationLifecycle {

        @Test
        void shouldGenerateReadingsConcurrentlyAndStopSuccessfully() {
            TelemetryAnalyzer analyzer = new TelemetryAnalyzer();

            // Define two fast sensors to keep tests quick
            List<SensorDevice> devices =
                    List.of(
                            new SensorDevice(
                                    "fast-temp", SensorType.TEMPERATURE, 50, 20.0, 0.5, 0.0),
                            new SensorDevice(
                                    "fast-humidity", SensorType.HUMIDITY, 50, 50.0, 1.0, 0.0));

            SensorNetworkSimulator simulator = new SensorNetworkSimulator(analyzer, devices);

            assertThat(simulator.isRunning()).isFalse();

            // Start simulation
            simulator.start();
            assertThat(simulator.isRunning()).isTrue();

            // Wait until some readings are ingested
            Awaitility.await()
                    .atMost(Duration.ofSeconds(2))
                    .untilAsserted(
                            () -> {
                                assertThat(analyzer.getRecentReadings().size())
                                        .isGreaterThanOrEqualTo(4);
                            });

            // Capture reading size after starting
            int countAfterStart = analyzer.getRecentReadings().size();

            // Stop simulation
            simulator.stop();
            assertThat(simulator.isRunning()).isFalse();

            // Wait another short period and ensure reading counts have halted
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            int countAfterStop = analyzer.getRecentReadings().size();

            // Check that the count did not grow (or grew by at most 1 due to racing threads
            // exiting)
            assertThat(countAfterStop - countAfterStart).isLessThanOrEqualTo(2);
        }
    }
}
