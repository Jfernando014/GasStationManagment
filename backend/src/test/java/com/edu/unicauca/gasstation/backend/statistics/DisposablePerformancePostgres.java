package com.edu.unicauca.gasstation.backend.statistics;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.testcontainers.containers.PostgreSQLContainer;

/** Testcontainers by default; explicit local binaries create a separate, loopback-only test cluster. */
public final class DisposablePerformancePostgres implements AutoCloseable {
    private final String database;
    private PostgreSQLContainer<?> container;
    private Path binaries, directory;
    private int port;

    public DisposablePerformancePostgres(String database) {
        if (!database.matches("scrum_priority3_[a-z]+")) throw new IllegalArgumentException("Test database name required");
        this.database = database;
    }

    public void start() throws Exception {
        String local = System.getProperty("priority3.postgres.bin");
        if (local == null) {
            container = new com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer("postgres:16-alpine").withDatabaseName(database).withReuse(false);
            container.start();
            return;
        }
        binaries = Path.of(local).toAbsolutePath().normalize();
        for (String executable : List.of("initdb.exe", "pg_ctl.exe", "createdb.exe")) {
            if (!Files.isRegularFile(binaries.resolve(executable))) throw new IllegalArgumentException("Missing PostgreSQL test binary: " + executable);
        }
        // Never accept a supplied data directory, JDBC URL, port, credentials or existing server.
        directory = Files.createTempDirectory(Path.of("target").toAbsolutePath(), "priority3-disposable-pg-");
        Files.writeString(directory.resolve("disposable-test.marker"), database);
        try (var socket = new ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))) {
            port = socket.getLocalPort();
        }
        if (port == 5432 || port == 8080) throw new IllegalStateException("Reserved test port");
        try {
            run("initdb.exe", "-D", data().toString(), "-U", "priority3_test", "--auth-local=trust", "--auth-host=trust", "--encoding=UTF8", "--locale=C");
            run("pg_ctl.exe", "-D", data().toString(), "-l", directory.resolve("server.log").toString(), "-o", "-h 127.0.0.1 -p " + port, "-w", "-t", "30", "start");
            run("createdb.exe", "-h", "127.0.0.1", "-p", Integer.toString(port), "-U", "priority3_test", database);
            System.out.println("Disposable local PostgreSQL: " + directory + "; database=" + database + "; port=" + port);
        } catch (Exception failure) {
            try { close(); } catch (Exception cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    public String getJdbcUrl() { return container != null ? container.getJdbcUrl() : "jdbc:postgresql://127.0.0.1:" + port + "/" + database; }
    public String getUsername() { return container != null ? container.getUsername() : "priority3_test"; }
    public String getPassword() { return container != null ? container.getPassword() : ""; }
    private Path data() { return directory.resolve("data"); }

    private void run(String executable, String... arguments) throws Exception {
        var command = new ArrayList<String>();
        command.add(binaries.resolve(executable).toString());
        command.addAll(List.of(arguments));
        var log = directory.resolve(executable + ".log");
        var builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        // Prevent inherited libpq settings from redirecting these commands to another server.
        builder.environment().keySet().removeIf(key -> key.startsWith("PG"));
        var process = builder.start();
        if (!process.waitFor(Duration.ofSeconds(45).toMillis(), TimeUnit.MILLISECONDS)) {
            process.destroyForcibly();
            throw new IOException("Disposable PostgreSQL command timed out: " + executable);
        }
        if (process.exitValue() != 0) throw new IOException(executable + ": " + Files.readString(log));
    }

    @Override public void close() throws Exception {
        if (container != null) { container.stop(); return; }
        if (directory != null && Files.exists(data().resolve("postmaster.pid"))) {
            if (!Files.readString(directory.resolve("disposable-test.marker")).equals(database)) throw new IllegalStateException("Invalid disposable cluster marker");
            run("pg_ctl.exe", "-D", data().toString(), "-w", "-t", "30", "-m", "fast", "stop");
        }
    }
}
