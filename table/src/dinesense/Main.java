package dinesense;

import TUIO.TuioClient;
import com.formdev.flatlaf.FlatDarkLaf;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.util.List;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * DineSense table screen. Run from the project folder (table/run.sh).
 * reacTIVision -> TUIO (UDP 3333) -> this window; Python brain -> socket 65434 -> this window.
 */
public final class Main {
    public static final int TABLE_NUMBER = 4;
    public static final int TUIO_PORT = 3333;
    private static final int REPAINT_MILLIS = 33; // ~30 fps keeps the 200 ms animations smooth

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        FlatDarkLaf.setup(); // third-party look and feel (FlatLaf, Apache-2.0)
        boolean sim = java.util.Arrays.asList(args).contains("--sim");
        Path root = Paths.get(args.length > 0 && !args[0].startsWith("--") ? args[0] : ".").toAbsolutePath()
                .normalize();
        Menu menu = Menu.load(root.resolve("menu.csv"));
        List<Profile> profiles = Profile.load(root.resolve("profiles.csv"));
        Settings settings = Settings.load(root.resolve("table").resolve("config.properties"));
        WaiterWindow waiter = new WaiterWindow(TABLE_NUMBER);
        TableState state = new TableState(menu, profiles, Mode.forHour(LocalTime.now().getHour()),
                System::currentTimeMillis, waiter::show, settings, settings.clickSound ? Sound::click : () -> { });
        state.setSimulated(sim);
        EventLog log = new EventLog(root.resolve("logs"));
        System.out.println("Session log: " + log.file());
        state.connect(waiter, log::log);
        waiter.setOnMyWay(state::helpAcknowledged);
        SusLog susLog = new SusLog(root.resolve("logs"), log.file().getFileName().toString());
        state.connectSus(susLog::save);
        Path profilesFile = root.resolve("profiles.csv");
        state.connectProfiles(list -> {
            try {
                ProfileBook.save(list, profilesFile);
            } catch (IOException e) {
                System.err.println("Could not save " + profilesFile + ": " + e.getMessage());
            }
        });
        waiter.connectProfiles(state);

        SwingUtilities.invokeLater(() -> {
            TablePanel panel = new TablePanel(state);
            JFrame frame = new JFrame("DineSense: table " + TABLE_NUMBER);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.getContentPane().setBackground(Theme.BG);
            frame.add(panel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            GazeController gaze = new GazeController(state, System::currentTimeMillis);
            frame.addKeyListener(new Keys(state, panel::repaint, sim ? new Simulator(state) : null, gaze));
            frame.setVisible(true);
            waiter.setLocation(frame.getX() + frame.getWidth() - 200, frame.getY() + 40);

            Runnable repaint = panel::repaint;
            TuioClient tuio = new TuioClient(TUIO_PORT);
            tuio.addTuioListener(new TuioBridge(state, repaint));
            tuio.connect();
            if (!tuio.isConnected()) {
                System.err.println("TUIO port " + TUIO_PORT + " is busy. Is another table screen running?");
            }
            BrainLink brain = new BrainLink(state, repaint, BrainLink.PORT);
            state.connectSensing(brain::send, waiter::status);
            waiter.setOnServed(state::served);
            GazeLog gazeLog = new GazeLog(root.resolve("logs"), log.file().getFileName().toString()
                    .replace("session_", "").replace(".csv", ""));
            gaze.connect(brain::send, log::log, gazeLog::add,
                    () -> SwingUtilities.invokeLater(() -> gazeLog.saveScreenshot(panel)),
                    new GazeController.Screen() {
                        public int width() {
                            return panel.getWidth();
                        }

                        public int height() {
                            return panel.getHeight();
                        }
                    });
            brain.setGaze(gaze);
            panel.setGaze(gaze);
            brain.start();
            new Timer(REPAINT_MILLIS, e -> { // dwell selection, banners timing out, animations
                state.tick();
                gaze.tick();
                panel.repaint();
            }).start();
        });
    }

    /** Backup keys for the demo. */
    public static final class Keys extends KeyAdapter {
        private final TableState state;
        private final Runnable repaint;
        private final Simulator simulator; // null unless --sim
        private final GazeController gaze;  // null in tests that do not need it

        public Keys(TableState state, Runnable repaint, Simulator simulator) {
            this(state, repaint, simulator, null);
        }

        public Keys(TableState state, Runnable repaint, Simulator simulator, GazeController gaze) {
            this.gaze = gaze;
            this.state = state;
            this.repaint = repaint;
            this.simulator = simulator;
        }

        @Override
        public void keyPressed(KeyEvent e) {
            if (state.susActive()) {
                susKey(e.getKeyCode());
                repaint.run();
                return;
            }
            if (state.editorOpen()) {
                editorKey(e.getKeyCode());
                repaint.run();
                return;
            }
            if (state.view().askFaceConsent && (e.getKeyCode() == KeyEvent.VK_ENTER
                    || e.getKeyCode() == KeyEvent.VK_ESCAPE)) {
                state.faceConsent(e.getKeyCode() == KeyEvent.VK_ENTER);
                repaint.run();
                return;
            }
            if (simulator != null && simulator.handle(e)) {
                repaint.run();
                return;
            }
            switch (e.getKeyCode()) {
                case KeyEvent.VK_1:
                case KeyEvent.VK_2:
                case KeyEvent.VK_3:
                    state.pickProfile(e.getKeyCode() - KeyEvent.VK_1);
                    break;
                case KeyEvent.VK_0:
                    state.autoProfile();
                    break;
                case KeyEvent.VK_T:
                    state.toggleMode();
                    break;
                case KeyEvent.VK_ENTER:
                    state.confirm();
                    break;
                case KeyEvent.VK_ESCAPE:
                    state.cancel();
                    break;
                case KeyEvent.VK_BACK_SPACE:
                    state.back();
                    break;
                case KeyEvent.VK_H:
                    state.requestHelp(HelpDesk.Trigger.KEY);
                    break;
                case KeyEvent.VK_G:
                    if (gaze != null) {
                        gaze.startCalibration();
                    }
                    break;
                case KeyEvent.VK_J:
                    if (gaze != null) {
                        gaze.toggleDot();
                    }
                    break;
                case KeyEvent.VK_K:
                    state.toggleHelp();
                    break;
                case KeyEvent.VK_Q:
                    state.startSus();
                    break;
                case KeyEvent.VK_M:
                    state.openProfileEditor();
                    break;
                case KeyEvent.VK_V:
                    state.toggleFavourite();
                    break;
                case KeyEvent.VK_OPEN_BRACKET:
                    state.startTask();
                    break;
                case KeyEvent.VK_CLOSE_BRACKET:
                    state.endTask();
                    break;
                case KeyEvent.VK_LEFT:
                    state.moveCategory(-1);
                    break;
                case KeyEvent.VK_RIGHT:
                    state.moveCategory(1);
                    break;
                default:
                    return;
            }
            repaint.run();
        }

        /** While the allergies & favourites panel is open: 1-5 toggle, Enter saves (Guest: this visit), Esc cancels. */
        private void editorKey(int code) {
            List<String> allergens = state.view().editor.allergens;
            if (code >= KeyEvent.VK_1 && code < KeyEvent.VK_1 + allergens.size()) {
                state.editorToggle(allergens.get(code - KeyEvent.VK_1));
            } else if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT) {
                state.editorStep(code == KeyEvent.VK_RIGHT ? 1 : -1);
            } else if (code == KeyEvent.VK_ENTER) {
                state.editorFinish(true);
            } else if (code == KeyEvent.VK_ESCAPE) {
                state.editorCancel();
            }
        }

        /** While the questionnaire is open: 1-5 answer, arrows change, Enter confirms, Backspace goes back. */
        private void susKey(int code) {
            if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_5) {
                state.susChoose(code - KeyEvent.VK_0);
            } else if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT) {
                state.susStep(code == KeyEvent.VK_RIGHT ? 1 : -1);
            } else if (code == KeyEvent.VK_ENTER) {
                state.susNext();
            } else if (code == KeyEvent.VK_BACK_SPACE) {
                state.susPrevious();
            }
        }
    }
}
