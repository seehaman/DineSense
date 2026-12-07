package dinesense;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/** Synthesised sounds: a short click per quantity step, a two-tone alert for the waiter. No sound files needed. */
final class Sound {
    private static final float RATE = 44100f;
    private static final byte[] CLICK = tone(1800, 25, 90);
    private static final byte[] ALERT = concat(tone(880, 180, 110), tone(1320, 260, 110)); // "ding-dong"

    private Sound() {
    }

    static void click() {
        play(CLICK);
    }

    static void alert() {
        play(ALERT);
    }

    /** Plays on its own thread so the caller never blocks. */
    private static void play(byte[] data) {
        Thread player = new Thread(() -> {
            AudioFormat format = new AudioFormat(RATE, 8, 1, true, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();
                line.write(data, 0, data.length);
                line.drain();
            } catch (LineUnavailableException | IllegalArgumentException e) {
                // no audio device: the visual cues are still there
            }
        }, "sound");
        player.setDaemon(true);
        player.start();
    }

    private static byte[] tone(double hz, int millis, int volume) {
        int n = Math.round(RATE * millis / 1000f);
        byte[] data = new byte[n];
        for (int i = 0; i < n; i++) {
            double fade = 1.0 - (double) i / n;
            data[i] = (byte) (Math.sin(2 * Math.PI * hz * i / RATE) * volume * fade * fade);
        }
        return data;
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
