package trevhaven.launcher;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Launcher {
    public static final String VERSION = "1";
    public static final String DEFAULT_SOURCE = "https://raw.githubusercontent.com/kodo7/Solaris/release/";

    static final String BAT = "@echo off\r\n"
            + "rem Solaris launcher: updates the client, then starts it.\r\n"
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
        if (System.getProperty("http.maxConnections") == null) System.setProperty("http.maxConnections", "8");
        writeBatIfMissing(dir);
        // However the launcher is closed, an install that is under way finishes first.
        Runtime.getRuntime().addShutdownHook(new Thread() {
            public void run() { synchronized (Updater.INSTALLING) { } }
        });
        if (console) System.exit(runConsole(dir, source, launch));
        else runWindow(dir, source, launch);
    }

    static void writeBatIfMissing(File dir) {
        File bat = new File(dir, "Launcher.bat");
        if (bat.exists()) return;
        try { Hashes.writeWhole(bat, BAT.getBytes(StandardCharsets.US_ASCII)); } catch (IOException ignored) { }
    }

    static int runConsole(File dir, String source, boolean launch) {
        Updater u = new Updater(dir, new HttpSource(source), new Updater.Listener() {
            public void status(String text) { System.out.println("[launcher] " + text); }
            public void progress(long done, long total) { }
        });
        try {
            Updater.Result r = u.update();
            System.out.println("[launcher] Up to date: version " + r.manifest.version + " (" + r.downloaded + " files updated, " + r.removed + " removed).");
            return launch ? play(dir, r.manifest.launch) : 0;
        } catch (Updater.Failed f) {
            System.out.println("[launcher] " + f.getMessage());
            return 2;
        }
    }

    static void runWindow(final File dir, final String source, final boolean launch) {
        final JFrame frame = new JFrame("Solaris");
        final JLabel status = new JLabel("Starting...");
        final JProgressBar bar = new JProgressBar(0, 1000);
        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        final JButton retry = new JButton("Try again"), playAnyway = new JButton("Play without updating"), quit = new JButton("Quit");
        JPanel body = new JPanel(new BorderLayout(8, 8));
        body.setBorder(BorderFactory.createEmptyBorder(14, 14, 10, 14));
        JLabel title = new JLabel("Solaris");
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
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        try { frame.setIconImage(javax.imageio.ImageIO.read(Launcher.class.getResource("icon.png"))); } catch (Exception ignored) { }
        frame.setVisible(true);

        final Updater[] updating = new Updater[1];
        final boolean[] asking = new boolean[1];
        final Runnable[] afterAsking = new Runnable[1];
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent e) {
                if (updating[0] != null && updating[0].changing) {
                    Object[] choices = { "Keep updating", "Close" };
                    asking[0] = true;
                    int choice = JOptionPane.showOptionDialog(frame, "The update is not finished. Close anyway?\nThe next start finishes it.", "Solaris",
                            JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, choices, choices[0]);
                    asking[0] = false;
                    if (choice != 1) {
                        if (afterAsking[0] != null) afterAsking[0].run();
                        return;
                    }
                }
                frame.dispose();
                System.exit(0);
            }
        });

        final Runnable[] start = new Runnable[1];
        start[0] = new Runnable() {
            public void run() {
                buttons.setVisible(false);
                bar.setValue(0);
                final Updater u = new Updater(dir, new HttpSource(source), new Updater.Listener() {
                    public void status(final String text) { SwingUtilities.invokeLater(new Runnable() { public void run() { status.setText(text); } }); }
                    public void progress(final long done, final long total) {
                        SwingUtilities.invokeLater(new Runnable() { public void run() { bar.setValue(total <= 0 ? 0 : (int) Math.min(1000, done * 1000 / total)); } });
                    }
                });
                updating[0] = u;
                afterAsking[0] = null;
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            final Updater.Result r = u.update();
                            SwingUtilities.invokeLater(new Runnable() {
                                public void run() {
                                    // Going on now would close the question and start the game unasked.
                                    if (asking[0]) { afterAsking[0] = this; return; }
                                    status.setText("Up to date. Starting the game...");
                                    bar.setValue(1000);
                                    frame.dispose();
                                    if (launch) startGame(dir, r.manifest.launch); else System.exit(0);
                                }
                            });
                        } catch (final Updater.Failed f) {
                            SwingUtilities.invokeLater(new Runnable() {
                                public void run() {
                                    updating[0] = null;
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
        SwingUtilities.invokeLater(start[0]);
    }

    static void startGame(final File dir, final List<String> launch) {
        new Thread(new Runnable() { public void run() { System.exit(play(dir, launch)); } }, "game").start();
    }

    static boolean canPlayAsIs(File dir) { return new File(dir, "haven.jar").isFile() && lastLaunch(dir) != null; }

    static List<String> lastLaunch(File dir) {
        try { return Manifest.read(new File(new File(dir, Updater.STATE), "installed.txt")).launch; } catch (IOException e) { return null; }
    }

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
