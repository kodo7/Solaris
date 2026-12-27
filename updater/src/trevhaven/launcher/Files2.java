package trevhaven.launcher;

import java.io.*;
import java.nio.file.*;

final class Files2 {
    private Files2() { }

    static int TRIES = 8;
    static long WAIT_MS = 250;

    static void replace(File from, File to) throws IOException {
        IOException last = null;
        for (int i = 0; i < TRIES; i++) {
            try {
                try {
                    Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (IOException e) { last = e; pause(); }
        }
        throw new IOException("could not put " + to.getName() + " in place: " + last, last);
    }

    static void move(File from, File to) throws IOException {
        File dir = to.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("could not make the folder " + dir);
        IOException last = null;
        for (int i = 0; i < TRIES; i++) {
            try { Files.move(from.toPath(), to.toPath()); return; }
            catch (IOException e) { last = e; pause(); }
        }
        throw new IOException("could not move " + from.getName() + " (is the client still running?): " + last, last);
    }

    static boolean deleteAll(File f) {
        if (!f.exists()) return true;
        if (f.isDirectory() && !Files.isSymbolicLink(f.toPath())) {
            File[] in = f.listFiles();
            if (in != null) for (File c : in) deleteAll(c);
        }
        for (int i = 0; i < 3; i++) { if (f.delete() || !f.exists()) return true; pause(); }
        return !f.exists();
    }

    private static void pause() { try { Thread.sleep(WAIT_MS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
