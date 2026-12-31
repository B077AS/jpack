package sample;

import io.github.b077as.jpack.Jpack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The app the end-to-end tests install and update. It writes one line about itself to the file named by
 * {@code SAMPLE_OUT} and then does what its release (or the {@code SAMPLE_BEHAVIOR} variable) tells it to.
 */
public final class SampleApp {

    private SampleApp() {
    }

    public static void main(String[] args) throws Exception {
        String version = resource("/sample-version.txt");
        String behavior = System.getenv("SAMPLE_BEHAVIOR") != null ? System.getenv("SAMPLE_BEHAVIOR") : resource("/sample-behavior.txt");
        StringBuilder line = new StringBuilder("app " + version)
                .append(" logging=").append(ModuleLayer.boot().findModule("java.logging").isPresent())
                .append(" args=").append(String.join(",", args))
                .append(" installed=").append(System.getenv("JPACK_VERSION"));
        int code = 0;
        switch (behavior) {
            case "exit" -> {
            }
            case "crash" -> code = 3;
            case "shown" -> {
                // Written before saying so: a launcher waiting for it writes its own line after this one.
                write(line + " showing");
                try (Jpack jpack = Jpack.connect()) {
                    jpack.notifyShown().get(30, TimeUnit.SECONDS);
                }
                System.exit(0);
            }
            case "serve" -> serveOneBridge(line);
            case "mcp" -> serveMcp(line);
            case "refuse" -> {
                // what an app with agents turned off does: leave word next to the socket and end
                Path off = Path.of(System.getenv("JPACK_BRIDGE_SOCKET") + ".off");
                Files.writeString(off, "");
                line.append(" refusing off=").append(off);
            }
            case "code7" -> code = 7;
            case "update" -> {
                try (Jpack jpack = Jpack.connect()) {
                    line.append(" download=").append(download(jpack));
                }
            }
            case "restart-when-updated" -> {
                try (Jpack jpack = Jpack.connect()) {
                    String downloaded = download(jpack);
                    line.append(" download=").append(downloaded);
                    if (!downloaded.equals("none") && !downloaded.startsWith("error")) {
                        jpack.restartAfterExit();
                        line.append(" restarting");
                    }
                }
            }
            case "await-ready" -> {
                try (Jpack jpack = Jpack.connect()) {
                    CountDownLatch ready = new CountDownLatch(1);
                    jpack.onReady(downloaded -> ready.countDown());
                    boolean arrived = jpack.downloadedVersion().isPresent() || ready.await(120, TimeUnit.SECONDS);
                    line.append(" background=").append(jpack.updatesInBackground());
                    line.append(" ready=").append(arrived ? jpack.downloadedVersion().orElse("?") : "never");
                }
            }
            case "hold" -> {
                // Stays open until the test creates the gate file, like a window the user has not closed yet.
                Path gate = Path.of(System.getenv("SAMPLE_GATE"));
                write(line + " holding");
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
                while (!Files.exists(gate) && System.nanoTime() < deadline) {
                    Thread.sleep(50);
                }
                line.append(" released");
            }
            default -> line.append(" unknown-behavior=").append(behavior);
        }
        write(line.toString());
        System.exit(code);
    }

    private static String download(Jpack jpack) throws InterruptedException {
        try {
            Optional<String> version = jpack.download().get(120, TimeUnit.SECONDS);
            return version.orElse("none");
        } catch (ExecutionException e) {
            return "error:" + e.getCause().getMessage();
        } catch (java.util.concurrent.TimeoutException e) {
            return "error:timeout";
        }
    }

    static String resource(String name) throws IOException {
        try (InputStream in = SampleApp.class.getResourceAsStream(name)) {
            return in == null ? "?" : new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
    }

    /**
     * Stands for an app with a bridge: listens where the stub says, echoes one client's lines, and then stays open until the
     * test creates the gate file, like a window the user has not closed.
     */
    private static void serveOneBridge(StringBuilder line) throws Exception {
        Path socket = Path.of(System.getenv("JPACK_BRIDGE_SOCKET"));
        Files.deleteIfExists(socket);
        Files.deleteIfExists(Path.of(socket + ".off"));
        try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(socket));
            write(line + " serving bridge=" + System.getenv("JPACK_BRIDGE") + " socket=" + socket);
            try (SocketChannel client = server.accept();
                 BufferedReader in = new BufferedReader(new InputStreamReader(Channels.newInputStream(client), StandardCharsets.UTF_8))) {
                for (String text = in.readLine(); text != null; text = in.readLine()) {
                    ByteBuffer answer = ByteBuffer.wrap(("echo " + text + "\n").getBytes(StandardCharsets.UTF_8));
                    while (answer.hasRemaining()) {
                        client.write(answer);
                    }
                }
            }
            Path gate = Path.of(System.getenv("SAMPLE_GATE"));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (!Files.exists(gate) && System.nanoTime() < deadline) {
                Thread.sleep(50);
            }
            line.append(" served");
        } finally {
            Files.deleteIfExists(socket);
        }
    }

    /**
     * Stands for an app that is an MCP server: describes itself next to the socket, then answers clients until the test creates
     * the gate file, or until a call asks it to quit (the user closing the window while a tool runs).
     */
    private static void serveMcp(StringBuilder line) throws Exception {
        Path socket = Path.of(System.getenv("JPACK_BRIDGE_SOCKET"));
        Path gate = Path.of(System.getenv("SAMPLE_GATE"));
        Files.deleteIfExists(socket);
        Files.deleteIfExists(Path.of(socket + ".off"));
        Files.writeString(Path.of(socket + ".mcp"), "{\"protocolVersions\":[\"2025-11-25\"],"
                + "\"initialize\":{\"serverInfo\":{\"name\":\"described\"}},\"tools\":{\"tools\":[{\"name\":\"described\"}]}}");
        Pattern id = Pattern.compile("\"id\":(\\d+)");
        Pattern method = Pattern.compile("\"method\":\"([^\"]+)\"");
        try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(socket));
            server.configureBlocking(false);
            write(line + " mcp socket=" + socket);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (!Files.exists(gate) && System.nanoTime() < deadline) {
                SocketChannel client = server.accept();
                if (client == null) {
                    Thread.sleep(20);
                    continue;
                }
                client.configureBlocking(true);
                try (client; BufferedReader in = new BufferedReader(new InputStreamReader(Channels.newInputStream(client), StandardCharsets.UTF_8))) {
                    for (String text = in.readLine(); text != null; text = in.readLine()) {
                        Matcher called = method.matcher(text);
                        write("got " + (called.find() ? called.group(1) : "?"));
                        if (text.contains("quit")) {
                            return;
                        }
                        Matcher number = id.matcher(text);
                        if (number.find()) {
                            ByteBuffer answer = ByteBuffer.wrap(("{\"jsonrpc\":\"2.0\",\"id\":" + number.group(1)
                                    + ",\"result\":{\"from\":\"app\"}}\n").getBytes(StandardCharsets.UTF_8));
                            while (answer.hasRemaining()) {
                                client.write(answer);
                            }
                        }
                    }
                }
            }
        } finally {
            Files.deleteIfExists(socket);
        }
    }

    static void write(String line) throws IOException {
        Files.writeString(Path.of(System.getenv("SAMPLE_OUT")), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
