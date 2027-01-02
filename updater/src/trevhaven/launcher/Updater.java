package trevhaven.launcher;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

public final class Updater {
    public interface Listener {
        void status(String text);
        void progress(long done, long total);
    }

    public interface Source {
        byte[] get(String path, int most) throws IOException;
        void download(String path, File to, Counter counter) throws IOException;
    }

    public interface Counter {
        void add(long bytes);
    }

    public static final class Failed extends Exception {
        private static final long serialVersionUID = 1L;
        public Failed(String message, Throwable cause) { super(message, cause); }
    }

    public static final class Result {
        public final Manifest manifest;
        public final int downloaded, removed;
        public final boolean launcherWaiting;
        Result(Manifest m, int downloaded, int removed, boolean launcherWaiting) {
            this.manifest = m; this.downloaded = downloaded; this.removed = removed; this.launcherWaiting = launcherWaiting;
        }
    }

    public static final String STATE = "launcher", SELF = "launcher.jar", SELF_NEW = "launcher-new.jar";
    static final long SPARE_BYTES = 64L << 20;
    static int DOWNLOAD_TRIES = 3;
    static int PARALLEL = 4;
    static int failAfterMoves = -1;
    // Held while files are swapped in, so that closing the launcher can wait for it.
    static final Object INSTALLING = new Object();
    /** Set once there is something to download or remove. */
    volatile boolean changing;

    private final File dir, state, staging, old;
    private final Source source;
    private final Listener listener;

    public Updater(File clientDir, Source source, Listener listener) {
        this.dir = clientDir.getAbsoluteFile();
        this.state = new File(dir, STATE);
        this.staging = new File(state, "staging");
        this.old = new File(state, "old");
        this.source = source;
        this.listener = listener;
    }

    public File installedFile() { return new File(state, "installed.txt"); }

    public Result update() throws Failed {
        if (!state.isDirectory() && !state.mkdirs()) throw new Failed("Could not make the folder " + state + ". Is the client folder read-only?", null);
        RandomAccessFile lockFile = null;
        FileLock lock = null;
        try {
            try {
                lockFile = new RandomAccessFile(new File(state, "lock"), "rw");
                FileChannel ch = lockFile.getChannel();
                lock = ch.tryLock();
            } catch (java.nio.channels.OverlappingFileLockException e) { lock = null; }
            catch (IOException e) { throw new Failed("Could not lock the client folder: " + e.getMessage(), e); }
            if (lock == null) throw new Failed("The launcher is already running.", null);
            try { return updateLocked(); }
            catch (IllegalArgumentException e) { throw new Failed("A client file has a path that cannot be used: " + e.getMessage(), e); }
        } finally {
            try { if (lock != null) lock.release(); } catch (IOException ignored) { }
            try { if (lockFile != null) lockFile.close(); } catch (IOException ignored) { }
        }
    }

    private Result updateLocked() throws Failed {
        listener.status("Checking for updates...");
        String version;
        Manifest m;
        try {
            version = new String(source.get("latest.txt", 200), StandardCharsets.UTF_8).trim();
            if (!Manifest.goodVersion(version)) throw new IOException("the server's version name is not right (\"" + version + "\")");
            m = Manifest.read(source.get("manifests/" + version + ".txt", 32 << 20));
            if (!m.version.equals(version)) throw new IOException("the manifest is for another version");
        } catch (IOException e) {
            throw new Failed("Could not reach the update server: " + e.getMessage(), e);
        }
        Manifest before = null;
        try { if (installedFile().isFile()) before = Manifest.read(Hashes.readAll(installedFile()), true); } catch (IOException e) { before = null; }

        listener.status("Checking your client files...");
        List<Manifest.Entry> need = new ArrayList<Manifest.Entry>();
        boolean launcherWaiting = false;
        try {
            int n = 0;
            for (Manifest.Entry e : m.files) {
                listener.progress(n++, m.files.size());
                File t = target(e.path);
                if (e.path.equalsIgnoreCase(SELF)) {
                    File waiting = new File(state, SELF_NEW);
                    // A download still waiting from an older version must not replace a jar that is right.
                    if (matches(t, e)) { Files2.deleteAll(waiting); continue; }
                    if (matches(waiting, e)) { launcherWaiting = true; continue; }
                }
                if (t.isDirectory()) throw new Failed("A folder is in the way of a client file: " + e.path + ". Move or rename that folder, then try again.", null);
                if (Manifest.playerKeeps(e.path) && t.isFile()) continue;
                if (!matches(t, e)) need.add(e);
            }
        } catch (IOException e) {
            throw new Failed("Could not read your client files: " + e.getMessage(), e);
        }
        List<String> remove = new ArrayList<String>();
        if (before != null) {
            Map<String, Manifest.Entry> now = m.byPath();
            for (Manifest.Entry e : before.files) {
                if (now.containsKey(e.path.toLowerCase(Locale.ROOT)) || Manifest.badPath(e.path) != null || e.path.equalsIgnoreCase(SELF) || Manifest.playerKeeps(e.path)) continue;
                File t = target(e.path);
                try { if (t.isFile() && matches(t, e)) remove.add(e.path); }
                catch (IOException ignored) { }
            }
        }

        changing = !need.isEmpty() || !remove.isEmpty();

        long total = 0;
        Map<String, Manifest.Entry> objects = new LinkedHashMap<String, Manifest.Entry>();
        for (Manifest.Entry e : need) if (!objects.containsKey(e.sha256)) { objects.put(e.sha256, e); total += e.size; }
        if (!need.isEmpty()) {
            if (!staging.isDirectory() && !staging.mkdirs()) throw new Failed("Could not make the folder " + staging, null);
            long free = dir.getUsableSpace();
            if (free > 0 && free < total + SPARE_BYTES)
                throw new Failed("Not enough free disk space: the update needs " + mb(total + SPARE_BYTES) + " and there is " + mb(free) + ".", null);
            listener.status("Downloading the update (" + objects.size() + (objects.size() == 1 ? " file, " : " files, ") + mb(total) + ")...");
            downloadAll(new ArrayList<Manifest.Entry>(objects.values()), total);
        }

        synchronized (INSTALLING) {
            if (changing) {
                listener.status("Installing the update...");
                swap(need, remove);
            }
            launcherWaiting = launcherWaiting || new File(state, SELF_NEW).isFile();
            try { Hashes.writeWhole(installedFile(), m.write().getBytes(StandardCharsets.UTF_8)); }
            catch (IOException e) { throw new Failed("The update is installed, but its record could not be saved: " + e.getMessage(), e); }
        }
        Files2.deleteAll(staging);
        Files2.deleteAll(old);

        return new Result(m, need.size(), remove.size(), launcherWaiting);
    }

    private void downloadAll(List<Manifest.Entry> files, final long total) throws Failed {
        final java.util.concurrent.atomic.AtomicLong done = new java.util.concurrent.atomic.AtomicLong();
        final java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        final Counter counter = new Counter() { public void add(long bytes) { listener.progress(done.addAndGet(bytes), total); } };
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(Math.max(1, Math.min(PARALLEL, files.size())),
                new java.util.concurrent.ThreadFactory() {
                    public Thread newThread(Runnable r) { Thread t = new Thread(r, "download"); t.setDaemon(true); return t; }
                });
        List<java.util.concurrent.Future<Failed>> results = new ArrayList<java.util.concurrent.Future<Failed>>();
        try {
            for (final Manifest.Entry e : files) {
                results.add(pool.submit(new java.util.concurrent.Callable<Failed>() {
                    public Failed call() {
                        if (stop.get()) return null;
                        File got = new File(staging, e.sha256);
                        try {
                            if (got.isFile() && got.length() == e.size && Hashes.sha256(got).equals(e.sha256)) { counter.add(e.size); return null; }
                        } catch (IOException ignored) { }
                        Failed f = fetch(e, got, counter, stop);
                        if (f != null) stop.set(true);
                        return f;
                    }
                }));
            }
            Failed first = null;
            for (java.util.concurrent.Future<Failed> fu : results) {
                Failed f;
                try { f = fu.get(); }
                catch (Exception x) { f = new Failed("Could not download the update: " + x, x); stop.set(true); }
                if (f != null && first == null) first = f;
            }
            if (first != null) throw first;
        } finally {
            pool.shutdownNow();
        }
    }

    private Failed fetch(Manifest.Entry e, File got, final Counter counter, java.util.concurrent.atomic.AtomicBoolean stop) {
        File part = new File(staging, e.sha256 + ".part");
        IOException last = null;
        for (int i = 0; i < DOWNLOAD_TRIES && !stop.get(); i++) {
            final long[] mine = { 0 };
            Files2.deleteAll(part);
            try {
                source.download("objects/" + e.sha256, part, new Counter() { public void add(long bytes) { mine[0] += bytes; counter.add(bytes); } });
                if (part.length() != e.size) throw new IOException("it arrived the wrong size (" + part.length() + " of " + e.size + " bytes)");
                String h = Hashes.sha256(part);
                if (!h.equals(e.sha256)) throw new IOException("it arrived damaged (its fingerprint does not match)");
                Files2.replace(part, got);
                return null;
            } catch (IOException x) {
                last = x;
                counter.add(-mine[0]);
                if (i + 1 < DOWNLOAD_TRIES) try { Thread.sleep(500L * (i + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
            }
        }
        Files2.deleteAll(part);
        return new Failed("Could not download " + e.path + ": " + (last == null ? "stopped" : last.getMessage()), last);
    }

    private void swap(List<Manifest.Entry> need, List<String> remove) throws Failed {
        Files2.deleteAll(old);
        List<File[]> setAside = new ArrayList<File[]>();
        List<File> placed = new ArrayList<File>(), temps = new ArrayList<File>();
        try {
            for (Manifest.Entry e : need) {
                File t = e.path.equalsIgnoreCase(SELF) ? new File(state, SELF_NEW) : target(e.path);
                File src = new File(staging, e.sha256);
                File tmp = new File(t.getParentFile(), t.getName() + ".new");
                File dirOf = t.getParentFile();
                if (dirOf != null && !dirOf.isDirectory() && !dirOf.mkdirs()) throw new IOException("could not make the folder " + dirOf);
                temps.add(tmp);
                Files.copy(src.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                if (failAfterMoves >= 0 && placed.size() + setAside.size() >= failAfterMoves) throw new IOException("(test) a file could not be moved");
                if (t.exists()) {
                    File aside = new File(old, String.valueOf(setAside.size()));
                    Files2.move(t, aside);
                    setAside.add(new File[] { t, aside });
                }
                Files2.move(tmp, t);
                placed.add(t);
            }
            for (String p : remove) {
                File t = target(p);
                File aside = new File(old, String.valueOf(setAside.size()));
                Files2.move(t, aside);
                setAside.add(new File[] { t, aside });
            }
        } catch (IOException e) {
            String undo = undo(placed, setAside, temps);
            throw new Failed("Could not install the update: " + e.getMessage() + (undo == null ? " Your client was left as it was." : " " + undo), e);
        }
    }

    private String undo(List<File> placed, List<File[]> setAside, List<File> temps) {
        StringBuilder problems = new StringBuilder();
        for (int i = placed.size() - 1; i >= 0; i--) Files2.deleteAll(placed.get(i));
        for (int i = setAside.size() - 1; i >= 0; i--) {
            File[] f = setAside.get(i);
            try { Files2.move(f[1], f[0]); }
            catch (IOException e) { problems.append(f[0].getName()).append(' '); }
        }
        for (File t : temps) Files2.deleteAll(t);
        return problems.length() == 0 ? null : "Some files could not be put back (" + problems.toString().trim() + "): start the launcher again and it will repair them.";
    }

    File target(String path) {
        File f = new File(dir, path.replace('/', File.separatorChar));
        try {
            String d = dir.getCanonicalPath(), c = f.getCanonicalPath();
            if (!c.startsWith(d + File.separator)) throw new IllegalArgumentException("outside the client folder: " + path);
        } catch (IOException e) { throw new IllegalArgumentException("not a usable path: " + path, e); }
        return f;
    }

    static boolean matches(File f, Manifest.Entry e) throws IOException {
        return f.isFile() && f.length() == e.size && Hashes.sha256(f).equals(e.sha256);
    }

    static String mb(long bytes) { return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0); }
}
