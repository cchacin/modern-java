package org.acme.test;

import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Test;

class SvgSparklineTest implements WithAssertions {

    @Test
    void shouldReturnEmptySvgOnInvalidInput() {
        var emptySvg =
                "<svg viewBox=\"0 0 120 35\" class=\"w-full h-8\" preserveAspectRatio=\"none\"></svg>";
        assertThat(SvgSparkline.generate(null, "#fff")).isEqualTo(emptySvg);
        assertThat(SvgSparkline.generate(new double[] {}, "#fff")).isEqualTo(emptySvg);
        assertThat(SvgSparkline.generate(new double[] {42.0}, "#fff")).isEqualTo(emptySvg);
    }

    @Test
    void shouldGenerateSvgForConstantValues() {
        double[] history = {10.0, 10.0, 10.0};
        var svg = SvgSparkline.generate(history, "#f97316");
        assertThat(svg)
                .contains("viewBox=\"0 0 120 35\"")
                .contains("fill=\"none\"")
                .contains("stroke=\"#f97316\"")
                .contains("M 0.0")
                .contains("L 60.0")
                .contains("L 120.0");
    }

    @Test
    void shouldGenerateSvgForNormalTrend() {
        double[] history = {10.0, 20.0, 30.0};
        var svg = SvgSparkline.generate(history, "#3b82f6");
        assertThat(svg)
                .contains("viewBox=\"0 0 120 35\"")
                .contains("stroke=\"#3b82f6\"")
                .contains("M 0.0")
                .contains("L 60.0")
                .contains("L 120.0");
    }
}
