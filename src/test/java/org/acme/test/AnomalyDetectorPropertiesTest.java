package org.acme.test;

import java.time.Instant;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;

class AnomalyDetectorPropertiesTest implements WithAssertions {

    @Property
    void safeHumidityNeverTriggersAlert(@ForAll @DoubleRange(min = 15.0, max = 85.0) double value) {
        var reading = new SensorReading("h1", SensorType.HUMIDITY, value, Instant.now());
        var alertOpt = AnomalyDetector.detect(reading, 50.0);
        assertThat(alertOpt).isEmpty();
    }

    @Property
    void safeAirQualityNeverTriggersAlert(
            @ForAll @DoubleRange(min = 0.0, max = 100.0) double value) {
        var reading = new SensorReading("aq1", SensorType.AIR_QUALITY, value, Instant.now());
        var alertOpt = AnomalyDetector.detect(reading, 50.0);
        assertThat(alertOpt).isEmpty();
    }

    @Property
    void safeTemperatureWithoutShiftNeverTriggersAlert(
            @ForAll @DoubleRange(min = 5.0, max = 40.0) double value) {
        var reading = new SensorReading("t1", SensorType.TEMPERATURE, value, Instant.now());
        var alertOpt = AnomalyDetector.detect(reading, value);
        assertThat(alertOpt).isEmpty();
    }

    @Property
    void safePowerWithoutShiftNeverTriggersAlert(
            @ForAll @DoubleRange(min = 0.0, max = 3000.0) double value) {
        var reading = new SensorReading("p1", SensorType.POWER_CONSUMPTION, value, Instant.now());
        var alertOpt = AnomalyDetector.detect(reading, value);
        assertThat(alertOpt).isEmpty();
    }
}
