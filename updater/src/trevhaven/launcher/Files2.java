package trevhaven.launcher;

import java.io.*;
import java.nio.file.*;

/** Moving and deleting files, retried a little (on Windows a virus scanner may hold a new file for a moment). */
final class Files2 {
    private Files2() { }

    /** How many times, and how far apart, a move or delete is tried before it counts as failed. */
    static int TRIES = 8;
    static long WAIT_MS = 250;

    /** Puts 'from' in place of 'to' (replacing it if there): atomically where the disk allows. */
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

    /** Moves 'from' to 'to', which must not exist yet (its folder is made). */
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

    /** Deletes a file or a whole folder; true if nothing is left. */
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
