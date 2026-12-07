package dinesense;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

/** Appends finished SUS questionnaires to logs/sus.csv: time, session, q1..q10, score. */
public final class SusLog {
    private final Path file;
    private final String session;

    public SusLog(Path folder, String session) throws IOException {
        Files.createDirectories(folder);
        this.file = folder.resolve("sus.csv");
        this.session = session;
        if (!Files.exists(file)) {
            StringBuilder header = new StringBuilder("time,session");
            for (int i = 1; i <= Sus.ITEMS.length; i++) {
                header.append(",q").append(i);
            }
            Files.write(file, (header + ",score\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    public synchronized void save(int[] answers) {
        StringBuilder row = new StringBuilder(LocalDateTime.now() + "," + session);
        for (int a : answers) {
            row.append(',').append(a);
        }
        row.append(',').append(Sus.score(answers)).append('\n');
        try (BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.APPEND)) {
            out.write(row.toString());
        } catch (IOException e) {
            System.err.println("Could not save the SUS answers to " + file + ": " + e.getMessage() + " — answers: " + row);
        }
    }
}
