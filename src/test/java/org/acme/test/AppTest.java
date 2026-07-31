package org.acme.test;

import java.net.ServerSocket;
import java.util.List;
import org.acme.App;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AppTest implements WithAssertions {

    @Nested
    class MainMethodPermutations {

        @Test
        void shouldHandleCommandLineArgumentsPermutations() throws Exception {
            var portArgs = List.of("invalid-port", "8089", "-1", "");

            for (var portArg : portArgs) {
                var args = portArg.isEmpty() ? new String[0] : new String[] {portArg};
                var mainThread = Thread.ofVirtual().start(() -> App.main(args));

                // Allow main thread time to execute startup
                Thread.sleep(200);

                // Interrupt main thread to trigger graceful shutdown join interruption branch
                mainThread.interrupt();
                mainThread.join(2000);
            }
        }

        @Test
        void shouldHandleIOExceptionOnServerStart() throws Exception {
            // Pre-occupy port 8088 to force server.start() to throw IOException when App.main runs
            try (var socket = new ServerSocket(8088)) {
                assertThatCode(() -> App.main(new String[] {"8088"})).doesNotThrowAnyException();
            }
        }
    }
}
