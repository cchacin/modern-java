package org.acme;

import java.util.Locale;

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

        int len = history.length;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;

        for (double val : history) {
            if (val < min) min = val;
            if (val > max) max = val;
        }

        // Avoid divide-by-zero for flat lines
        if (Math.abs(max - min) < 1e-9) {
            min -= 1.0;
            max += 1.0;
        }

        var sb = new StringBuilder();
        sb.append("<svg viewBox=\"0 0 120 35\" class=\"w-full h-8\" preserveAspectRatio=\"none\">");
        sb.append("<path d=\"");

        double width = 120.0;
        double height = 35.0;
        double padding = 2.0;
        double activeHeight = height - (padding * 2.0);

        for (int i = 0; i < len; i++) {
            double x = (i * width) / (len - 1);
            double y = height - (((history[i] - min) * activeHeight) / (max - min) + padding);

            if (i == 0) {
                sb.append("M ").append(String.format(Locale.US, "%.1f %.1f", x, y));
            } else {
                sb.append(" L ").append(String.format(Locale.US, "%.1f %.1f", x, y));
            }
        }

        sb.append("\" fill=\"none\" stroke=\"")
                .append(strokeColor)
                .append("\" stroke-width=\"1.5\" />");
        sb.append("</svg>");

        return sb.toString();
    }
}
