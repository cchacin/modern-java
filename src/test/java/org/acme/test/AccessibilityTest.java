package org.acme.test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import org.acme.web.ArchitectureModalHandler;
import org.acme.web.HubServer;
import org.acme.web.SensorHistoryHandler;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AccessibilityTest implements WithAssertions {

    private String loadStaticAsset(String resourcePath, String filePath) {
        try (InputStream is = HubServer.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                var content = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                if (!content.isBlank()) {
                    return content;
                }
            }
        } catch (Exception ignored) {
        }

        try {
            var path = Paths.get(filePath);
            if (Files.exists(path)) {
                return Files.readString(path, StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
        }

        return "";
    }

    @Nested
    class WcagDomAccessibilityValidation {

        @Test
        void indexHtmlShouldComplyWithWcagLandmarksAndAriaLiveRegions() {
            var html = loadStaticAsset("/web/index.html", "src/main/resources/web/index.html");
            assertThat(html).isNotBlank();

            // 1. Language attribute
            assertThat(html).contains("<html lang=\"en\">");

            // 2. Structural Landmarks
            assertThat(html).contains("<header class=\"app-header\" role=\"banner\">");
            assertThat(html).contains("<main class=\"main-container\" role=\"main\"");

            // 3. Tablist and Tab ARIA Semantics
            assertThat(html).contains("role=\"tablist\"");
            assertThat(html).contains("role=\"tab\"");
            assertThat(html).contains("aria-selected=\"true\"");
            assertThat(html).contains("aria-controls=\"tab-monitoring\"");
            assertThat(html).contains("role=\"tabpanel\"");

            // 4. ARIA Live Regions for Streaming Updates
            assertThat(html).contains("role=\"alert\"");
            assertThat(html).contains("aria-live=\"assertive\"");
            assertThat(html).contains("aria-live=\"polite\"");
            assertThat(html).contains("aria-atomic=\"false\"");

            // 5. Accessible Name Attributes for Interactive Controls
            assertThat(html).contains("aria-label=\"Toggle audio alert chime\"");
            assertThat(html).contains("aria-label=\"Run 12-second automated demo scenario\"");
        }

        @Test
        void mainCssShouldIncludeFocusVisibleAndReducedMotionQueries() {
            var css = loadStaticAsset("/web/main.css", "src/main/resources/web/main.css");
            assertThat(css).isNotBlank();

            // High-Contrast Focus Ring
            assertThat(css).contains(":focus-visible");
            assertThat(css).contains("outline: 2px solid var(--indigo)");

            // Reduced Motion Media Query
            assertThat(css).contains("@media (prefers-reduced-motion: reduce)");
        }

        @Test
        void architectureModalShouldContainDialogRoleAndAriaAttributes() {
            var handler = new ArchitectureModalHandler();
            var exchange = new FakeHttpExchange("GET", "/api/architecture");
            assertThatCode(() -> handler.handle(exchange)).doesNotThrowAnyException();

            var response = exchange.getResponseString();
            assertThat(response).contains("role=\"dialog\"");
            assertThat(response).contains("aria-modal=\"true\"");
            assertThat(response).contains("aria-labelledby=\"architecture-modal-title\"");
            assertThat(response).contains("aria-label=\"Close architecture modal dialog\"");
        }

        @Test
        void historyModalShouldContainDialogRoleAndAriaAttributes() {
            var handler = new SensorHistoryHandler((id, limit) -> List.of());
            var exchange = new FakeHttpExchange("GET", "/api/sensor/history?id=living-room-temp");
            assertThatCode(() -> handler.handle(exchange)).doesNotThrowAnyException();

            var response = exchange.getResponseString();
            assertThat(response).contains("role=\"dialog\"");
            assertThat(response).contains("aria-modal=\"true\"");
            assertThat(response).contains("aria-labelledby=\"history-modal-title\"");
            assertThat(response).contains("aria-label=\"Close historical trends modal dialog\"");
        }
    }
}
