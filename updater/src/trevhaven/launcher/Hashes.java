package trevhaven.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class Hashes {
    private Hashes() { }

    public static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("this Java has no SHA-256", e); }
    }

    public static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) { s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16)); }
        return s.toString();
    }

    public static String sha256(String text) { return hex(digest().digest(text.getBytes(StandardCharsets.UTF_8))); }
    public static String sha256Bytes(byte[] b) { return hex(digest().digest(b)); }

    public static String sha256(File f) throws IOException {
        MessageDigest d = digest();
        InputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) d.update(buf, 0, n);
        } finally { in.close(); }
        return hex(d.digest());
    }

    public static byte[] readAll(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try { return readAll(in, Integer.MAX_VALUE); } finally { in.close(); }
    }

    public static byte[] readAll(InputStream in, int most) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 14];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > most) throw new IOException("far too big");
        }
        return out.toByteArray();
    }

    public static void writeWhole(File f, byte[] data) throws IOException {
        File dir = f.getAbsoluteFile().getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("could not make the folder " + dir);
        File tmp = new File(dir, f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(data);
            out.getFD().sync();
        } finally { out.close(); }
        Files2.replace(tmp, f);
    }
}
