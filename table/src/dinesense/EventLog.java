package dinesense;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Session log for the evaluation: logs/session_<date_time>.csv, one row per event.
 *   time, elapsed_ms, event, customer, detail      (detail = key=value pairs separated by ';')
 * Python events (expressions, YOLO, raised hand) arrive over the socket and are logged here too, so one file
 * holds the whole session. Writing problems are reported once and never stop the table.
 */
public final class EventLog implements AutoCloseable {
    public interface Sink {
        void log(String event, String customer, String detail);
    }

    public static final Sink NONE = (event, customer, detail) -> { };
    private static final DateTimeFormatter FILE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");

    private final BufferedWriter out;
    private final long start = System.currentTimeMillis();
    private final Path file;
    private boolean failed;

    public EventLog(Path folder) throws IOException {
        Files.createDirectories(folder);
        file = folder.resolve("session_" + LocalDateTime.now().format(FILE) + ".csv");
        out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
        out.write("time,elapsed_ms,event,customer,detail\n");
        out.flush();
    }

    public Path file() {
        return file;
    }

    public synchronized void log(String event, String customer, String detail) {
        if (failed) {
            return;
        }
        try {
            out.write(LocalDateTime.now() + "," + (System.currentTimeMillis() - start) + "," + clean(event) + ","
                    + clean(customer) + "," + clean(detail) + "\n");
            out.flush(); // a crash or Ctrl-C must not lose the study data
        } catch (IOException e) {
            failed = true;
            System.err.println("Could not write the session log " + file + ": " + e.getMessage());
        }
    }

    /** Commas and line breaks would break the CSV columns. */
    static String clean(String text) {
        return text == null ? "" : text.replace(',', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    @Override
    public synchronized void close() throws IOException {
        out.close();
    }
}
