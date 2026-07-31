package org.acme.web;

import java.util.Locale;
import org.acme.analysis.*;
import org.acme.model.*;

public final class SvgSparkline {

    private SvgSparkline() {}

    /**
     * Generates a mini SVG line chart (sparkline) for a series of values. Uses Locale.US to ensure
     * correct floating point formatting inside SVG path strings.
     *
     * @param history the historical data points
     * @param strokeColor the color code or Tailwind stroke name
     * @return the raw SVG string
     */
    public static String generate(double[] history, String strokeColor) {
        if (history == null || history.length < 2) {
            return "<svg viewBox=\"0 0 120 35\" class=\"w-full h-8\" preserveAspectRatio=\"none\"></svg>";
        }

        var len = history.length;
        var min = Double.MAX_VALUE;
        var max = -Double.MAX_VALUE;

        for (var val : history) {
            if (val < min) min = val;
            if (val > max) max = val;
        }

        // Avoid divide-by-zero for flat lines
        if (Math.abs(max - min) < 1e-9) {
            min -= 1.0;
            max += 1.0;
        }

        var sbPath = new StringBuilder();
        var width = 120.0;
        var height = 35.0;
        var padding = 2.0;
        var activeHeight = height - (padding * 2.0);

        for (var i = 0; i < len; i++) {
            var x = (i * width) / (len - 1);
            var y = height - (((history[i] - min) * activeHeight) / (max - min) + padding);

            if (i == 0) {
                sbPath.append("M ").append(String.format(Locale.US, "%.1f %.1f", x, y));
            } else {
                sbPath.append(" L ").append(String.format(Locale.US, "%.1f %.1f", x, y));
            }
        }

        var pathD = sbPath.toString();
        var areaD =
                pathD
                        + String.format(
                                Locale.US, " L %.1f %.1f L 0.0 %.1f Z", width, height, height);
        var gradId = "grad-" + Math.abs(strokeColor.hashCode());

        var sb = new StringBuilder();
        sb.append("<svg viewBox=\"0 0 120 35\" class=\"w-full h-8\" preserveAspectRatio=\"none\">");
        sb.append("<defs><linearGradient id=\"")
                .append(gradId)
                .append("\" x1=\"0%\" y1=\"0%\" x2=\"0%\" y2=\"100%\">");
        sb.append("<stop offset=\"0%\" stop-color=\"")
                .append(strokeColor)
                .append("\" stop-opacity=\"0.35\" />");
        sb.append("<stop offset=\"100%\" stop-color=\"")
                .append(strokeColor)
                .append("\" stop-opacity=\"0.0\" />");
        sb.append("</linearGradient></defs>");
        sb.append("<path d=\"")
                .append(areaD)
                .append("\" fill=\"url(#")
                .append(gradId)
                .append(")\" stroke=\"none\" />");
        sb.append("<path d=\"")
                .append(pathD)
                .append("\" fill=\"none\" stroke=\"")
                .append(strokeColor)
                .append("\" stroke-width=\"1.5\" />");
        sb.append("</svg>");

        return sb.toString();
    }
}
