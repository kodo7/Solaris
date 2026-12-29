package trevhaven.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * The publishing half (deploy-client.bat runs it on the PC): makes the manifest of a client
 * folder, and gathers the files the VPS does not have yet.
 *
 *   java -cp launcher.jar trevhaven.launcher.Publish <payload folder> <have list> <out folder> <launch file> <forced settings file>
 *
 * <have list>: the fingerprints the VPS already holds, one a line (from its objects folder).
 * Writes <out>/manifest.txt, <out>/version.txt and <out>/objects/<fingerprint> for each new file.
 * Refuses (exit 1, nothing written) a payload with a player's own file in it, or an empty one.
 */
public final class Publish {
    public static void main(String[] a) {
        if (a.length != 5) { System.out.println("Use: Publish <payload> <have list> <out> <launch file> <forced settings file>"); System.exit(1); }
        try {
            System.exit(run(new File(a[0]), new File(a[1]), new File(a[2]), new File(a[3]), new File(a[4]), null));
        } catch (IOException e) {
            System.out.println("Publish failed: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Returns 0 when done; the version made is in out/version.txt. 'version': null for one made from the time now (UTC). */
    public static int run(File payload, File haveList, File out, File launchFile, File forceFile, String version) throws IOException {
        if (!payload.isDirectory()) throw new IOException("no payload folder " + payload);
        List<String> paths = new ArrayList<String>();
        walk(payload, "", paths);
        Collections.sort(paths, String.CASE_INSENSITIVE_ORDER);
        if (paths.isEmpty()) throw new IOException("the payload is empty");
        Set<String> lower = new HashSet<String>();
        for (String p : paths) {
            String why = Manifest.badPath(p);
            if (why != null) throw new IOException("refused: " + why);
            if (!lower.add(p.toLowerCase(Locale.ROOT))) throw new IOException("two files differ only in capitals: " + p);
        }
        boolean hasJar = false;
        for (String p : paths) if (p.equals("haven.jar")) hasJar = true;
        if (!hasJar) throw new IOException("the payload has no haven.jar");

        List<String> launch = new ArrayList<String>();
        for (String l : lines(launchFile)) for (String w : l.trim().split(" +")) if (!w.isEmpty()) launch.add(w);
        if (launch.isEmpty()) throw new IOException("the launch file " + launchFile + " is empty");

        List<Manifest.Setting> settings = new ArrayList<Manifest.Setting>();
        if (forceFile.isFile())
            for (String l : lines(forceFile)) {
                String t = l.trim();
                if (t.isEmpty() || t.startsWith(";") || t.startsWith("#")) continue;
                int close = t.indexOf(']'), eq = t.indexOf('=');
                if (!t.startsWith("[") || close < 2 || eq < close) throw new IOException("a forced setting must look like \"[Section] key = value\": " + t);
                String key = t.substring(close + 1, eq).trim();
                if (key.isEmpty()) throw new IOException("a forced setting with no key: " + t);
                settings.add(new Manifest.Setting(t.substring(1, close).trim(), key, t.substring(eq + 1).trim()));
            }

        Set<String> have = new HashSet<String>();
        if (haveList.isFile()) for (String l : lines(haveList)) { String h = l.trim(); if (Manifest.goodHash(h)) have.add(h); }

        if (version == null) {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ROOT);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            version = f.format(new Date());
        }
        List<Manifest.Entry> files = new ArrayList<Manifest.Entry>();
        long total = 0;
        for (String p : paths) {
            File f = new File(payload, p.replace('/', File.separatorChar));
            files.add(new Manifest.Entry(p, f.length(), Hashes.sha256(f)));
            total += f.length();
        }
        Manifest m = new Manifest(version, launch, files, settings);
        Manifest.read(m.write().getBytes(StandardCharsets.UTF_8));   // (checked the way players will read it)

        Files2.deleteAll(out);
        File objects = new File(out, "objects");
        if (!objects.mkdirs()) throw new IOException("could not make " + objects);
        int fresh = 0;
        long freshBytes = 0;
        Set<String> copied = new HashSet<String>();
        for (Manifest.Entry e : files) {
            if (have.contains(e.sha256) || !copied.add(e.sha256)) continue;
            File src = new File(payload, e.path.replace('/', File.separatorChar));
            Files.copy(src.toPath(), new File(objects, e.sha256).toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (!Hashes.sha256(new File(objects, e.sha256)).equals(e.sha256)) throw new IOException(e.path + " changed while it was being copied");
            fresh++;
            freshBytes += e.size;
        }
        Hashes.writeWhole(new File(out, "manifest.txt"), m.write().getBytes(StandardCharsets.UTF_8));
        Hashes.writeWhole(new File(out, "version.txt"), (version + "\n").getBytes(StandardCharsets.UTF_8));
        System.out.println("Version " + version + ": " + files.size() + " files (" + Updater.mb(total) + "), " + fresh + " new or changed to send (" + Updater.mb(freshBytes) + "), "
                + settings.size() + " forced settings.");
        return 0;
    }

    private static void walk(File dir, String prefix, List<String> out) throws IOException {
        File[] in = dir.listFiles();
        if (in == null) throw new IOException("could not read " + dir);
        for (File f : in) {
            String p = prefix + f.getName();
            if (f.isDirectory()) walk(f, p + "/", out);
            else if (f.isFile()) out.add(p);
        }
    }

    private static List<String> lines(File f) throws IOException {
        String t = new String(Hashes.readAll(f), StandardCharsets.UTF_8);
        if (t.startsWith("﻿")) t = t.substring(1);
        return Arrays.asList(t.split("\r?\n"));
    }
}
