package io.github.b077as.jpack.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** {@code App mcp}: the installed stub as the program an AI client starts. */
class BridgeTest {

    @BeforeAll
    static void needAStub() {
        Assumptions.assumeTrue(Lab.stub() != null, "no stub built for " + Lab.PLATFORM + ": run build-stub first");
    }

    /** A running {@code App mcp} with its pipes. */
    private static final class Client implements AutoCloseable {
        final Process process;
        final BufferedWriter in;
        final BufferedReader out;

        Client(Lab lab, Map<String, String> env) throws IOException {
            ProcessBuilder builder = lab.command(env, "mcp");
            builder.redirectErrorStream(false);
            builder.redirectOutput(ProcessBuilder.Redirect.PIPE);
            builder.redirectError(lab.dir.resolve("bridge-errors-" + System.nanoTime() + ".log").toFile());
            process = builder.start();
            in = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            out = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        }

        String ask(String text) throws Exception {
            in.write(text + "\n");
            in.flush();
            return line();
        }

        /** The next line of standard output, or null at its end. */
        String line() throws Exception {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return out.readLine();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }).get(60, TimeUnit.SECONDS);
        }

        @Override
        public void close() {
            process.destroyForcibly();
        }
    }

    private static void waitForLine(Lab lab, String wanted) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (lab.lines().stream().noneMatch(line -> line.contains(wanted))) {
            assertTrue(System.nanoTime() < deadline, "no line with " + wanted + " in " + lab.lines());
            Thread.sleep(50);
        }
    }

    @Test
    void theBridgeStartsTheAppOutsideItsOwnProcessTreeAndCopiesBothWays() throws Exception {
        try (Lab lab = new Lab("bridge-starts")) {
            lab.install(lab.build(new Lab.Recipe("1.0.0").behavior("serve").withBridge().withoutUpdates()));
            Path gate = lab.dir.resolve("gate");
            Map<String, String> env = Map.of("SAMPLE_GATE", gate.toString());

            try (Client client = new Client(lab, env)) {
                assertEquals("echo héllo ✓", client.ask("héllo ✓"));
                assertEquals("echo " + "x".repeat(200_000), client.ask("x".repeat(200_000)));
                String started = lab.lines().get(0);
                assertTrue(started.contains("args=--agent-start"), started);
                assertTrue(started.contains("serving bridge=mcp"), started);
                // a client may kill the bridge's whole tree: the app must not be in it
                assertTrue(client.process.toHandle().descendants().noneMatch(p -> p.info().command().orElse("").contains("java")),
                        client.process.toHandle().descendants().map(p -> p.info().command().orElse("?")).toList().toString());

                client.in.close();
                // the end of standard output arrives although the app is still running: it did not inherit the pipe
                assertEquals(null, client.line());
                assertTrue(client.process.waitFor(30, TimeUnit.SECONDS));
                assertEquals(0, client.process.exitValue());
            } finally {
                Files.writeString(gate, "");
            }
            waitForLine(lab, "served");
        }
    }

    @Test
    void theBridgeConnectsToAnAppThatIsAlreadyRunning() throws Exception {
        try (Lab lab = new Lab("bridge-running")) {
            lab.install(lab.build(new Lab.Recipe("1.0.0").behavior("serve").withBridge().withoutUpdates()));
            Path gate = lab.dir.resolve("gate");
            Map<String, String> env = Map.of("SAMPLE_GATE", gate.toString());
            ProcessBuilder builder = lab.command(env);
            Process app = builder.start();
            try {
                waitForLine(lab, "serving");
                try (Client client = new Client(lab, env)) {
                    assertEquals("echo one", client.ask("one"));
                    client.in.close();
                    assertTrue(client.process.waitFor(30, TimeUnit.SECONDS));
                }
            } finally {
                Files.writeString(gate, "");
            }
            lab.finish(app, builder);
            assertEquals(List.of(true), lab.lines().stream().filter(line -> line.startsWith("app ")).map(line -> line.contains("args= ")).limit(1).toList(),
                    "started once, by hand: " + lab.lines());
        }
    }

    private static final String INITIALIZE = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-11-25\"}}";
    private static final String INITIALIZED = "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}";

    private static String request(int id, String method) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\"}";
    }

    private static void tell(Client client, String text) throws IOException {
        client.in.write(text + "\n");
        client.in.flush();
    }

    private static void has(String answer, String part) {
        assertTrue(answer != null && answer.contains(part), "no " + part + " in " + answer);
    }

    private static long starts(Lab lab) throws IOException {
        return lab.lines().stream().filter(line -> line.contains(" mcp socket=")).count(); // written once per start
    }

    @Test
    void anMcpBridgeStartsTheAppForAToolCallOnlyAndStaysWhenItCloses() throws Exception {
        // a folder of its own each time: the description the app leaves follows the install folder and outlives a run
        try (Lab lab = new Lab("bridge-mcp-" + System.nanoTime())) {
            lab.install(lab.build(new Lab.Recipe("1.0.0").behavior("mcp").withMcpBridge().withoutUpdates()));
            Path gate = lab.dir.resolve("gate");
            Map<String, String> env = Map.of("SAMPLE_GATE", gate.toString());

            // never opened: there is nothing to answer with, and it is still not started
            try (Client client = new Client(lab, env)) {
                has(client.ask(INITIALIZE), "\"error\"");
                assertEquals(0, starts(lab), lab.lines().toString());
            }

            // the user opens it once (and closes it: the gate is there)
            Files.writeString(gate, "");
            ProcessBuilder builder = lab.command(env);
            lab.finish(builder.start(), builder);
            Files.delete(gate);
            String socket = lab.lines().stream().filter(line -> line.contains("socket=")).findFirst().orElseThrow();
            Path description = Path.of(socket.substring(socket.indexOf("socket=") + 7).split(" ")[0] + ".mcp");

            try (Client client = new Client(lab, env)) {
                has(client.ask(INITIALIZE), "\"described\"");
                tell(client, INITIALIZED);
                has(client.ask(request(2, "ping")), "\"id\":2");
                has(client.ask(request(3, "tools/list")), "\"described\"");
                assertEquals(1, starts(lab), "listing the tools opens nothing: " + lab.lines());

                has(client.ask(request(4, "tools/call")), "\"from\":\"app\"");
                assertEquals(2, starts(lab), lab.lines().toString());
                assertTrue(lab.lines().stream().anyMatch(line -> line.contains("args=--agent-start")), lab.lines().toString());
                assertEquals(List.of("got initialize", "got notifications/initialized", "got tools/call"),
                        lab.lines().stream().filter(line -> line.startsWith("got ")).toList(), "the handshake is repeated to it");

                // the app closes in the middle of a call: the call is answered, the bridge stays, the next call opens it again
                String lost = client.ask("{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"tools/call\",\"params\":{\"name\":\"quit\"}}");
                has(lost, "\"isError\":true");
                has(lost, "\"id\":5");
                waitForLine(lab, "got tools/call");
                has(client.ask(request(6, "tools/list")), "\"described\"");
                has(client.ask(request(7, "tools/call")), "\"from\":\"app\"");
                assertEquals(3, starts(lab), lab.lines().toString());

                client.in.close();
                assertEquals(null, client.line());
                assertTrue(client.process.waitFor(30, TimeUnit.SECONDS));
                assertEquals(0, client.process.exitValue());
            } finally {
                Files.writeString(gate, "");
                Files.deleteIfExists(description);
            }
        }
    }

    @Test
    void anAppThatTakesNoBridgesIsReportedAndNotStartedAgain() throws Exception {
        // a folder of its own each time: what the app leaves next to the socket outlives a run, and follows the install folder
        try (Lab lab = new Lab("bridge-off-" + System.nanoTime())) {
            lab.install(lab.build(new Lab.Recipe("1.0.0").behavior("refuse").withBridge().withoutUpdates()));

            try (Client client = new Client(lab, Map.of())) {
                assertEquals(null, client.line(), "nothing is written to standard output");
                assertTrue(client.process.waitFor(30, TimeUnit.SECONDS));
                assertEquals(1, client.process.exitValue());
            }
            waitForLine(lab, "refusing"); // written after the file the bridge saw
            assertEquals(1, lab.lines().size(), lab.lines().toString());

            try (Client client = new Client(lab, Map.of())) {
                assertTrue(client.process.waitFor(30, TimeUnit.SECONDS));
                assertEquals(1, client.process.exitValue());
            }
            assertEquals(1, lab.lines().size(), "the app was not started again: " + lab.lines());
            String line = lab.lines().get(0);
            Files.deleteIfExists(Path.of(line.substring(line.indexOf("off=") + 4)));
        }
    }
}
