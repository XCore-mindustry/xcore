package org.xcore.crucible;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Spreads the cells over several processes, since one process can hold only one engine. */
final class Workers {
    private static final int MINUTES_PER_CELL = 10;

    private Workers() {
    }

    /** @return the result of every cell, in their order */
    static double[][] play(Setup setup, int cells, int jobs) {
        double[][] results = new double[cells][];
        AtomicInteger next = new AtomicInteger();
        // Closed in the reverse order: a watchdog that closed first would sit out the limits still running.
        try (ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor();
             ExecutorService threads = Executors.newFixedThreadPool(Math.max(1, Math.min(jobs, cells)))) {
            List<Future<?>> running = new ArrayList<>();
            for (int i = 0; i < Math.min(jobs, cells); i++) {
                running.add(threads.submit(() -> {
                    try {
                        work(setup, next, results, watchdog);
                    } catch (IOException | RuntimeException e) {
                        // The other processes stop after the cell they are at.
                        next.set(cells);
                        throw e;
                    }
                    return null;
                }));
            }
            for (Future<?> worker : running) {
                worker.get();
            }
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause().getMessage(), e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", e);
        }
        return results;
    }

    private static void work(Setup setup, AtomicInteger next, double[][] results, ScheduledExecutorService watchdog)
            throws IOException {
        Process process = start(setup);
        try (PrintWriter numbers = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
             BufferedReader answers = process.inputReader(StandardCharsets.UTF_8)) {
            for (int cell = next.getAndIncrement(); cell < results.length; cell = next.getAndIncrement()) {
                numbers.println(cell);
                // A patch can send the engine into an endless loop.
                AtomicBoolean late = new AtomicBoolean();
                Future<?> limit = watchdog.schedule(() -> {
                    late.set(true);
                    process.destroyForcibly();
                }, MINUTES_PER_CELL, TimeUnit.MINUTES);
                String answer = answers.readLine();
                limit.cancel(false);
                if (answer == null) {
                    throw new IOException(late.get()
                            ? "No result after " + MINUTES_PER_CELL + " minutes for " + setup.cells().get(cell)
                            : "A worker process stopped; its error is printed above");
                }
                results[cell] = Arrays.stream(answer.split(" ")).mapToDouble(Double::parseDouble).toArray();
            }
        } finally {
            process.destroy();
        }
    }

    private static Process start(Setup setup) throws IOException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-XX:+UseSerialGC",
                "-cp", System.getProperty("java.class.path"),
                Worker.class.getName()));
        command.addAll(setup.toArguments());
        return new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    }
}
