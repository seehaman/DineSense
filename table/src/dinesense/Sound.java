package dinesense;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/** A short synthesised click for each quantity step; no sound file needed. Never blocks the caller. */
final class Sound {
    private static final float RATE = 44100f;
    private static final int CLICK_MILLIS = 25;
    private static final double PITCH_HZ = 1800;
    private static final byte[] CLICK = makeClick();

    private Sound() {
    }

    static void click() {
        Thread player = new Thread(() -> {
            AudioFormat format = new AudioFormat(RATE, 8, 1, true, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();
                line.write(CLICK, 0, CLICK.length);
                line.drain();
            } catch (LineUnavailableException | IllegalArgumentException e) {
                // no audio device: the visual pulse is still there
            }
        }, "click");
        player.setDaemon(true);
        player.start();
    }

    private static byte[] makeClick() {
        int n = Math.round(RATE * CLICK_MILLIS / 1000f);
        byte[] data = new byte[n];
        for (int i = 0; i < n; i++) {
            double fade = 1.0 - (double) i / n;
            data[i] = (byte) (Math.sin(2 * Math.PI * PITCH_HZ * i / RATE) * 90 * fade * fade);
        }
        return data;
    }
}
