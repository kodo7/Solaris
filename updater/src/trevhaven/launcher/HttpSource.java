package trevhaven.launcher;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/** The update files over HTTPS from the VPS (https://trevhaven.com/client/). */
final class HttpSource implements Updater.Source {
    static final int CONNECT_MS = 15_000, READ_MS = 30_000;
    private final String base;

    HttpSource(String base) { this.base = base.endsWith("/") ? base : base + "/"; }

    /**
     * One request. The connection is never closed by hand: once its answer is read to the end,
     * Java keeps it open for the next request (one secure connection for the whole update, not
     * one per file: the user, 2026-12-13, "the download takes quite some time").
     */
    private HttpURLConnection open(String path, boolean fresh) throws IOException {
        URL u = new URL(base + path + (fresh ? "?t=" + System.currentTimeMillis() : ""));   // (latest.txt: never an old copy from a cache on the way)
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setConnectTimeout(CONNECT_MS);
        c.setReadTimeout(READ_MS);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "TrevHaven-Launcher/" + Launcher.VERSION);
        if (fresh) c.setRequestProperty("Cache-Control", "no-cache");
        int code = c.getResponseCode();
        if (code != 200) {
            InputStream err = c.getErrorStream();                    // (read and closed, so the connection can be used again)
            if (err != null) try { Hashes.readAll(err, 1 << 20); } catch (IOException ignored) { } finally { err.close(); }
            throw new IOException("the server answered " + code + " for " + path);
        }
        return c;
    }

    public byte[] get(String path, int most) throws IOException {
        InputStream in = open(path, path.equals("latest.txt")).getInputStream();
        try { return Hashes.readAll(in, most); } finally { in.close(); }
    }

    public void download(String path, File to, Updater.Counter counter) throws IOException {
        InputStream in = open(path, false).getInputStream();
        try {
            OutputStream out = new FileOutputStream(to);
            try {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    counter.add(n);
                }
                out.flush();
            } finally { out.close(); }
        } finally { in.close(); }
    }
}
