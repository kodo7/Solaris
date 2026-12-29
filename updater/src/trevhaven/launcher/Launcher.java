package trevhaven.launcher;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The TrevHaven launcher (the user, 2026-12-13): players start it (Launcher.bat) instead of
 * run.bat. It brings the client up to date from the VPS (Updater), then starts it.
 *
 * Always updates before play. If the update cannot be done, the client is left exactly as it
 * was and the player is told why: Try again, Play without updating, or Quit.
 *
 * Options (for testing): --console (no window), --no-launch, --dir <folder>, --source <url>.
 */
public final class Launcher {
    public static final String VERSION = "1";
    public static final String DEFAULT_SOURCE = "https://trevhaven.com/client/";

    /** Launcher.bat, written next to launcher.jar if it is missing. It puts a new launcher in place before starting it. */
    static final String BAT = "@echo off\r\n"
            + "rem TrevHaven launcher: updates the client, then starts it.\r\n"
            + "cd /d \"%~dp0\"\r\n"
            + "if exist \"launcher\\launcher-new.jar\" move /y \"launcher\\launcher-new.jar\" \"launcher.jar\" >nul\r\n"
            + "java -jar launcher.jar %*\r\n"
            + "pause\r\n";

    public static void main(String[] args) {
        File dir = new File(".");
        String source = DEFAULT_SOURCE;
        boolean console = GraphicsEnvironment.isHeadless(), launch = true;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--console")) console = true;
            else if (args[i].equals("--no-launch")) launch = false;
            else if (args[i].equals("--dir") && i + 1 < args.length) dir = new File(args[++i]);
            else if (args[i].equals("--source") && i + 1 < args.length) source = args[++i];
        }
        dir = dir.getAbsoluteFile();
        if (System.getProperty("http.maxConnections") == null) System.setProperty("http.maxConnections", "8");   // (kept open for re-use: one per download at once)
        writeBatIfMissing(dir);
        if (console) System.exit(runConsole(dir, source, launch));
        else runWindow(dir, source, launch);
    }

    static void writeBatIfMissing(File dir) {
        File bat = new File(dir, "Launcher.bat");
        if (bat.exists()) return;
        try { Hashes.writeWhole(bat, BAT.getBytes(StandardCharsets.US_ASCII)); } catch (IOException ignored) { }
    }

    // ---------------------------------------------------------------- without a window

    static int runConsole(File dir, String source, boolean launch) {
        Updater u = new Updater(dir, new HttpSource(source), new Updater.Listener() {
            public void status(String text) { System.out.println("[launcher] " + text); }
            public void progress(long done, long total) { }
        });
        try {
            Updater.Result r = u.update();
            System.out.println("[launcher] Up to date: version " + r.manifest.version + " (" + r.downloaded + " files updated, " + r.removed + " removed, " + r.settings + " settings).");
            return launch ? play(dir, r.manifest.launch) : 0;
        } catch (Updater.Failed f) {
            System.out.println("[launcher] " + f.getMessage());
            return 2;
        }
    }

    // ---------------------------------------------------------------- the window

    static void runWindow(final File dir, final String source, final boolean launch) {
        final JFrame frame = new JFrame("TrevHaven");
        final JLabel status = new JLabel("Starting...");
        final JProgressBar bar = new JProgressBar(0, 1000);
        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        final JButton retry = new JButton("Try again"), playAnyway = new JButton("Play without updating"), quit = new JButton("Quit");
        JPanel body = new JPanel(new BorderLayout(8, 8));
        body.setBorder(BorderFactory.createEmptyBorder(14, 14, 10, 14));
        JLabel title = new JLabel("TrevHaven");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        body.add(title, BorderLayout.NORTH);
        JPanel mid = new JPanel(new BorderLayout(4, 6));
        mid.add(status, BorderLayout.NORTH);
        mid.add(bar, BorderLayout.CENTER);
        body.add(mid, BorderLayout.CENTER);
        buttons.add(retry); buttons.add(playAnyway); buttons.add(quit);
        buttons.setVisible(false);
        body.add(buttons, BorderLayout.SOUTH);
        frame.setContentPane(body);
        frame.setSize(520, 170);
        frame.setResizable(false);
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        try { frame.setIconImage(javax.imageio.ImageIO.read(Launcher.class.getResource("icon.png"))); } catch (Exception ignored) { }
        frame.setVisible(true);

        final Runnable[] start = new Runnable[1];
        start[0] = new Runnable() {
            public void run() {
                buttons.setVisible(false);
                bar.setValue(0);
                new Thread(new Runnable() {
                    public void run() {
                        Updater u = new Updater(dir, new HttpSource(source), new Updater.Listener() {
                            public void status(final String text) { SwingUtilities.invokeLater(new Runnable() { public void run() { status.setText(text); } }); }
                            public void progress(final long done, final long total) {
                                SwingUtilities.invokeLater(new Runnable() { public void run() { bar.setValue(total <= 0 ? 0 : (int) Math.min(1000, done * 1000 / total)); } });
                            }
                        });
                        try {
                            final Updater.Result r = u.update();
                            SwingUtilities.invokeLater(new Runnable() {
                                public void run() {
                                    status.setText("Up to date. Starting the game...");
                                    bar.setValue(1000);
                                    frame.dispose();
                                    if (launch) startGame(dir, r.manifest.launch); else System.exit(0);
                                }
                            });
                        } catch (final Updater.Failed f) {
                            SwingUtilities.invokeLater(new Runnable() {
                                public void run() {
                                    status.setText("<html>" + esc(f.getMessage()) + "</html>");
                                    frame.setSize(520, 220);
                                    playAnyway.setEnabled(canPlayAsIs(dir));
                                    buttons.setVisible(true);
                                }
                            });
                        }
                    }
                }, "update").start();
            }
        };
        retry.addActionListener(new java.awt.event.ActionListener() { public void actionPerformed(java.awt.event.ActionEvent e) { start[0].run(); } });
        quit.addActionListener(new java.awt.event.ActionListener() { public void actionPerformed(java.awt.event.ActionEvent e) { System.exit(1); } });
        playAnyway.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                frame.dispose();
                startGame(dir, lastLaunch(dir));
            }
        });
        start[0].run();
    }

    /** Starts the game on its own thread (the window is gone) and ends the launcher when it ends. */
    static void startGame(final File dir, final List<String> launch) {
        new Thread(new Runnable() { public void run() { System.exit(play(dir, launch)); } }, "game").start();
    }

    /** True if the client as it is can be started (it was installed before). */
    static boolean canPlayAsIs(File dir) { return new File(dir, "haven.jar").isFile() && lastLaunch(dir) != null; }

    /** The launch command of the version last installed, or null. */
    static List<String> lastLaunch(File dir) {
        try { return Manifest.read(new File(new File(dir, Updater.STATE), "installed.txt")).launch; } catch (IOException e) { return null; }
    }

    /** Runs the game with this Java (as run.bat did), its output in this window; returns its exit code. */
    static int play(File dir, List<String> launch) {
        if (launch == null || launch.isEmpty()) { System.out.println("[launcher] No launch command: the client was never installed."); return 3; }
        List<String> cmd = new ArrayList<String>();
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        cmd.add(new File(new File(System.getProperty("java.home"), "bin"), win ? "java.exe" : "java").getPath());
        cmd.addAll(launch);
        try {
            Process p = new ProcessBuilder(cmd).directory(dir).inheritIO().start();
            return p.waitFor();
        } catch (Exception e) {
            System.out.println("[launcher] Could not start the game: " + e);
            return 4;
        }
    }

    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
