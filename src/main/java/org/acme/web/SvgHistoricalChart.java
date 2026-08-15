package org.acme.web;

import java.util.List;
import java.util.Locale;
import org.acme.analysis.AnomalyDetector;
import org.acme.model.SensorReading;

public final class SvgHistoricalChart {

    private SvgHistoricalChart() {}

    /**
     * Generates an expanded 800x250 SVG line chart representing historical readings for a sensor.
     * Includes background grid lines, linear gradient fill, safe threshold lines, and highlighted
     * anomaly markers.
     *
     * @param readings list of historical sensor readings
     * @param strokeColor primary stroke color (e.g., "#6366f1", "#10b981", "#eab308")
     * @return raw SVG string
     */
    public static String generate(List<SensorReading> readings, String strokeColor) {
        if (readings == null || readings.isEmpty()) {
            return """
                   <svg viewBox="0 0 800 250" class="w-full h-64 font-mono text-gray-400">
                       <text x="400" y="125" text-anchor="middle" fill="#94a3b8" font-size="14">No historical telemetry recorded for this node yet.</text>
                   </svg>
                   """;
        }

        var len = readings.size();
        if (len == 1) {
            var val = readings.get(0).value();
            return """
                   <svg viewBox="0 0 800 250" class="w-full h-64 font-mono">
                       <text x="400" y="125" text-anchor="middle" fill="#6366f1" font-size="16">Single Reading Recorded: %.1f</text>
                   </svg>
                   """
                    .formatted(val);
        }

        var minVal = Double.MAX_VALUE;
        var maxVal = -Double.MAX_VALUE;

        for (var r : readings) {
            var val = r.value();
            if (val < minVal) minVal = val;
            if (val > maxVal) maxVal = val;
        }

        if (Math.abs(maxVal - minVal) < 1e-9) {
            minVal -= 1.0;
            maxVal += 1.0;
        }

        // Add 10% padding top & bottom for aesthetics
        var range = maxVal - minVal;
        minVal -= range * 0.1;
        maxVal += range * 0.1;

        var chartWidth = 800.0;
        var chartHeight = 250.0;
        var paddingLeft = 60.0;
        var paddingRight = 30.0;
        var paddingTop = 30.0;
        var paddingBottom = 40.0;

        var drawWidth = chartWidth - paddingLeft - paddingRight;
        var drawHeight = chartHeight - paddingTop - paddingBottom;

        var sbPath = new StringBuilder();
        var sbAnomalyDots = new StringBuilder();
        var gradId = "hist-grad-" + Math.abs(strokeColor.hashCode());

        var sensorType = readings.get(0).type();
        var rollingAvg = readings.stream().mapToDouble(SensorReading::value).average().orElse(0.0);

        for (var i = 0; i < len; i++) {
            var r = readings.get(i);
            var x = paddingLeft + ((i * drawWidth) / (len - 1));
            var y =
                    paddingTop
                            + drawHeight
                            - (((r.value() - minVal) * drawHeight) / (maxVal - minVal));

            if (i == 0) {
                sbPath.append(String.format(Locale.US, "M %.1f %.1f", x, y));
            } else {
                sbPath.append(String.format(Locale.US, " L %.1f %.1f", x, y));
            }

            // Check anomaly for circle marker
            var anomaly = AnomalyDetector.detect(r, rollingAvg);
            if (anomaly.isPresent()) {
                sbAnomalyDots.append(
                        String.format(
                                Locale.US,
                                """
                                <circle cx="%.1f" cy="%.1f" r="5" fill="#ef4444" stroke="#ffffff" stroke-width="1.5" class="animate-pulse">
                                    <title>%s: %.1f</title>
                                </circle>
                                """,
                                x,
                                y,
                                anomaly.get().message(),
                                r.value()));
            }
        }

        var pathD = sbPath.toString();
        var areaD =
                pathD
                        + String.format(
                                Locale.US,
                                " L %.1f %.1f L %.1f %.1f Z",
                                paddingLeft + drawWidth,
                                paddingTop + drawHeight,
                                paddingLeft,
                                paddingTop + drawHeight);

        // Safe bounds line
        var maxSafeThreshold =
                switch (sensorType) {
                    case TEMPERATURE -> 40.0;
                    case POWER_CONSUMPTION -> 2500.0;
                    case AIR_QUALITY -> 100.0;
                    case HUMIDITY -> 85.0;
                };

        var safeThresholdLineY =
                paddingTop
                        + drawHeight
                        - (((maxSafeThreshold - minVal) * drawHeight) / (maxVal - minVal));
        var hasThresholdLine =
                safeThresholdLineY >= paddingTop && safeThresholdLineY <= (paddingTop + drawHeight);

        var thresholdSvg =
                hasThresholdLine
                        ? String.format(
                                Locale.US,
                                """
                                <line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="#ef4444" stroke-width="1" stroke-dasharray="4,4" opacity="0.6" />
                                <text x="%.1f" y="%.1f" fill="#ef4444" font-size="10" font-family="monospace">Max Safe: %.0f</text>
                                """,
                                paddingLeft,
                                safeThresholdLineY,
                                paddingLeft + drawWidth,
                                safeThresholdLineY,
                                paddingLeft + 10,
                                safeThresholdLineY - 4,
                                maxSafeThreshold)
                        : "";

        return String.format(
                Locale.US,
                """
               <svg viewBox="0 0 800 250" class="w-full h-64" preserveAspectRatio="none">
                   <defs>
                       <linearGradient id="%s" x1="0%%" y1="0%%" x2="0%%" y2="100%%">
                           <stop offset="0%%" stop-color="%s" stop-opacity="0.4" />
                           <stop offset="100%%" stop-color="%s" stop-opacity="0.0" />
                       </linearGradient>
                   </defs>

                   <!-- Grid Background Lines -->
                   <line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="#334155" stroke-width="1" opacity="0.4" />
                   <line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="#334155" stroke-width="1" opacity="0.4" />
                   <line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="#334155" stroke-width="1" opacity="0.4" />

                   <!-- Y-Axis Value Labels -->
                   <text x="%.1f" y="%.1f" fill="#94a3b8" font-size="10" font-family="monospace">%.1f</text>
                   <text x="%.1f" y="%.1f" fill="#94a3b8" font-size="10" font-family="monospace">%.1f</text>

                   <!-- Safe Threshold Line -->
                   %s

                   <!-- Gradient Area Fill -->
                   <path d="%s" fill="url(#%s)" stroke="none" />

                   <!-- Main Trend Line -->
                   <path d="%s" fill="none" stroke="%s" stroke-width="2.5" stroke-linecap="round" />

                   <!-- Anomaly Markers -->
                   %s
               </svg>
               """,
                gradId,
                strokeColor,
                strokeColor,
                paddingLeft,
                paddingTop,
                paddingLeft + drawWidth,
                paddingTop,
                paddingLeft,
                paddingTop + (drawHeight / 2.0),
                paddingLeft + drawWidth,
                paddingTop + (drawHeight / 2.0),
                paddingLeft,
                paddingTop + drawHeight,
                paddingLeft + drawWidth,
                paddingTop + drawHeight,
                paddingLeft - 10.0,
                paddingTop + 4.0,
                maxVal,
                paddingLeft - 10.0,
                paddingTop + drawHeight,
                minVal,
                thresholdSvg,
                areaD,
                gradId,
                pathD,
                strokeColor,
                sbAnomalyDots.toString());
    }
}
