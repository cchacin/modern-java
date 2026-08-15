package org.acme.test;

import java.time.Duration;
import java.util.List;
import org.acme.analysis.TelemetryAnalyzer;
import org.acme.model.FaultType;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.simulator.SensorDevice;
import org.acme.simulator.SensorNetworkSimulator;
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

            SensorNetworkSimulator simulator = new SensorNetworkSimulator(analyzer::analyze);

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

        @Test
        void shouldHandleDeviceExceptionsGracefully() {
            var analyzer = new TelemetryAnalyzer();
            var failingDevice =
                    new SensorDevice("failing-device", SensorType.TEMPERATURE, 50, 20.0, 0.5, 0.0) {
                        @Override
                        public SensorReading generateReading() {
                            throw new RuntimeException("Simulated device failure");
                        }
                    };

            var simulator = new SensorNetworkSimulator(analyzer::analyze, List.of(failingDevice));

            assertThat(simulator.isRunning()).isFalse();
            simulator.start();
            assertThat(simulator.isRunning()).isTrue();

            // Wait a short time to let the loop execute and throw the exception
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            // The simulator should still be running because the exception was caught and ignored
            assertThat(simulator.isRunning()).isTrue();
            simulator.stop();
            assertThat(simulator.isRunning()).isFalse();
        }

        @Test
        void shouldHandleInterruptedExceptionInStop() {
            var analyzer = new TelemetryAnalyzer();
            var simulator = new SensorNetworkSimulator(analyzer::analyze);
            simulator.start();

            // Interrupt current thread prior to calling stop() to trigger InterruptedException in
            // join()
            Thread.currentThread().interrupt();
            simulator.stop();

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            // Clear interrupted status for clean test environment
            Thread.interrupted();
            assertThat(simulator.isRunning()).isFalse();
        }

        @Test
        void shouldInjectFaultsForVariousTypes() {
            var analyzer = new TelemetryAnalyzer();
            var simulator = new SensorNetworkSimulator(analyzer::analyze);

            simulator.injectFault(FaultType.FIRE_HAZARD);
            simulator.injectFault(FaultType.POWER_SURGE);
            simulator.injectFault(FaultType.POOR_AQI);
            simulator.injectFault(null);
            simulator.injectFault(FaultType.NONE);

            assertThat(analyzer.getRecentReadings()).isNotEmpty();
        }
    }
}
