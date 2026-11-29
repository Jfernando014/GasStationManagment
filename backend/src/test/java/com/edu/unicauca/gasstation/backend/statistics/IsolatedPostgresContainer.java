package com.edu.unicauca.gasstation.backend.statistics;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.testcontainers.containers.PostgreSQLContainer;

/** Testcontainers normally; explicit local binaries always create a NEW owned loopback cluster. */
public final class IsolatedPostgresContainer extends PostgreSQLContainer<IsolatedPostgresContainer> {
    private final String image;
    private final String local = System.getProperty("priority3.postgres.bin");
    private Path directory;
    private int port;
    private boolean running;

    public IsolatedPostgresContainer(String image) { super(image); this.image = image; }
    @Override public synchronized void start() {
        if (local == null) { super.start(); return; }
        if (running) return;
        try {
            if (directory == null) {
                if (!getDatabaseName().matches("[A-Za-z_][A-Za-z_0-9]{0,62}")) throw new IllegalArgumentException("Invalid isolated test database name");
                directory = Files.createTempDirectory(Path.of("target").toAbsolutePath(), "sr17-isolated-pg-");
                Files.writeString(directory.resolve("owned-test-cluster.marker"), getDatabaseName());
                try (var socket = new ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))) { port = socket.getLocalPort(); }
                if (port == 5432 || port == 8080) throw new IllegalStateException("Reserved test port");
                run("initdb.exe", "-D", data().toString(), "-U", getUsername(), "--auth-local=trust", "--auth-host=trust", "--encoding=UTF8", "--locale=C");
            }
            verifyOwnership();
            run("pg_ctl.exe", "-D", data().toString(), "-l", directory.resolve("server.log").toString(), "-o", "-h 127.0.0.1 -p " + port, "-w", "-t", "30", "start");
            running = true;
            // A restart preserves the same cluster and database; an initial start creates it exactly once.
            if (!Files.exists(directory.resolve("database-created.marker"))) {
                run("createdb.exe", "-h", "127.0.0.1", "-p", String.valueOf(port), "-U", getUsername(), getDatabaseName());
                Files.writeString(directory.resolve("database-created.marker"), getDatabaseName());
            }
            System.out.println("Isolated local PostgreSQL: " + directory + "; port=" + port);
        } catch (Exception failure) {
            try { stop(); } catch (Exception cleanup) { failure.addSuppressed(cleanup); }
            throw new IllegalStateException("Cannot start isolated PostgreSQL", failure);
        }
    }
    @Override public synchronized void stop() {
        if (local == null) { super.stop(); return; }
        if (directory == null || !Files.exists(data().resolve("postmaster.pid"))) { running = false; return; }
        try { verifyOwnership(); run("pg_ctl.exe", "-D", data().toString(), "-w", "-t", "30", "-m", "fast", "stop"); running = false; }
        catch (Exception failure) { throw new IllegalStateException("Cannot stop owned test PostgreSQL", failure); }
    }
    @Override public String getJdbcUrl() { return local == null ? super.getJdbcUrl() : "jdbc:postgresql://127.0.0.1:" + port + "/" + getDatabaseName(); }
    @Override public String getHost() { return local == null ? super.getHost() : "127.0.0.1"; }
    @Override public Integer getMappedPort(int originalPort) { return local == null ? super.getMappedPort(originalPort) : port; }
    @Override public boolean isRunning() { return local == null ? super.isRunning() : running; }
    @Override public String getDockerImageName() { return local == null ? super.getDockerImageName() : image; }
    private Path data() { return directory.resolve("data"); }
    private void verifyOwnership() throws Exception {
        if (!directory.startsWith(Path.of("target").toAbsolutePath()) || !Files.readString(directory.resolve("owned-test-cluster.marker")).equals(getDatabaseName())) throw new IllegalStateException("Not an owned test cluster");
    }
    private void run(String executable, String... args) throws Exception {
        var binary = Path.of(local).resolve(executable);
        if (!Files.isRegularFile(binary)) throw new IllegalArgumentException("Missing test binary " + executable);
        var command = new ArrayList<String>(); command.add(binary.toString()); command.addAll(List.of(args));
        var log = directory.resolve(executable + ".log");
        var builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        builder.environment().keySet().removeIf(key -> key.startsWith("PG"));
        var process = builder.start();
        if (!process.waitFor(Duration.ofSeconds(45).toMillis(), TimeUnit.MILLISECONDS)) { process.destroyForcibly(); throw new IllegalStateException("Test PostgreSQL command timed out: " + executable); }
        if (process.exitValue() != 0) throw new IllegalStateException(Files.readString(log));
    }
}
