package trevhaven.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Adds a version of the client to a release folder (what the release branch holds): latest.txt,
 * manifests/&lt;version&gt;.txt, objects/&lt;sha256&gt; and Solaris.zip for new players.
 * Older versions stay, because GitHub can serve a cached latest.txt for a few minutes.
 */
public final class Publish {
    static final int NOTHING_NEW = 3;
    // Built afresh for every release, so their times would differ even when nothing else does.
    private static final String[] BUILT_JARS = { "haven.jar", "game-res.jar", Updater.SELF };
    private static final long FIXED_TIME = new GregorianCalendar(2000, Calendar.JANUARY, 1).getTimeInMillis();

    public static void main(String[] a) {
        if (a.length < 3) { System.out.println("Use: Publish <payload> <release folder> <launch words...>"); System.exit(1); }
        try {
            System.exit(run(new File(a[0]), new File(a[1]), Arrays.asList(a).subList(2, a.length), null));
        } catch (IOException e) {
            System.out.println("Publish failed: " + e.getMessage());
            System.exit(1);
        }
    }

    public static int run(File payload, File release, List<String> launch, String version) throws IOException {
        if (!payload.isDirectory()) throw new IOException("no payload folder " + payload);
        List<String> paths = new ArrayList<String>();
        walk(payload, "", paths);
        Collections.sort(paths, String.CASE_INSENSITIVE_ORDER);
        Set<String> lower = new HashSet<String>();
        for (String p : paths) {
            String why = Manifest.badPath(p);
            if (why != null) throw new IOException("refused: " + why);
            if (!lower.add(p.toLowerCase(Locale.ROOT))) throw new IOException("two files differ only in capitals: " + p);
        }
        if (!paths.contains("haven.jar") || !paths.contains(Updater.SELF)) throw new IOException("the payload needs haven.jar and " + Updater.SELF);
        for (String jar : BUILT_JARS)
            if (paths.contains(jar)) steady(new File(payload, jar));

        List<Manifest.Entry> files = new ArrayList<Manifest.Entry>();
        long total = 0;
        for (String p : paths) {
            File f = new File(payload, p);
            files.add(new Manifest.Entry(p, f.length(), Hashes.sha256(f)));
            total += f.length();
        }
        Manifest before = latest(release);
        if (before != null && new Manifest(before.version, launch, files).write().equals(before.write())) {
            System.out.println("Nothing new since version " + before.version + ".");
            return NOTHING_NEW;
        }

        if (version == null) {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ROOT);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            version = f.format(new Date());
        }
        byte[] text = new Manifest(version, launch, files).write().getBytes(StandardCharsets.UTF_8);
        Manifest.read(text);

        File objects = new File(release, "objects");
        if (!objects.isDirectory() && !objects.mkdirs()) throw new IOException("could not make " + objects);
        int fresh = 0;
        long freshBytes = 0;
        for (Manifest.Entry e : files) {
            File object = new File(objects, e.sha256);
            if (object.isFile() && Hashes.sha256(object).equals(e.sha256)) continue;
            Files.copy(new File(payload, e.path).toPath(), object.toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (!Hashes.sha256(object).equals(e.sha256)) throw new IOException(e.path + " changed while it was being copied");
            fresh++;
            freshBytes += e.size;
        }
        zipLauncher(new File(payload, Updater.SELF), new File(release, "Solaris.zip"));
        Hashes.writeWhole(new File(release, ".gitattributes"), "* -text\n".getBytes(StandardCharsets.US_ASCII));
        Hashes.writeWhole(new File(release, "manifests/" + version + ".txt"), text);
        Hashes.writeWhole(new File(release, "latest.txt"), (version + "\n").getBytes(StandardCharsets.UTF_8));
        System.out.println("Version " + version + ": " + files.size() + " files (" + Updater.mb(total) + "), " + fresh + " new or changed (" + Updater.mb(freshBytes) + ").");
        return 0;
    }

    private static Manifest latest(File release) {
        try {
            String v = new String(Hashes.readAll(new File(release, "latest.txt")), StandardCharsets.UTF_8).trim();
            return Manifest.read(new File(release, "manifests/" + v + ".txt"));
        } catch (IOException e) { return null; }
    }

    /** Rewrites a jar with fixed times and order, so that the same content gives the same bytes. */
    private static void steady(File jar) throws IOException {
        File tmp = new File(jar.getPath() + ".tmp");
        try (ZipFile in = new ZipFile(jar); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(tmp))) {
            List<ZipEntry> entries = new ArrayList<ZipEntry>(Collections.list(in.entries()));
            Collections.sort(entries, new Comparator<ZipEntry>() {
                public int compare(ZipEntry a, ZipEntry b) {
                    int x = rank(a.getName()), y = rank(b.getName());
                    return x != y ? x - y : a.getName().compareTo(b.getName());
                }
            });
            for (ZipEntry e : entries)
                try (InputStream data = in.getInputStream(e)) { add(out, e.getName(), Hashes.readAll(data, Integer.MAX_VALUE)); }
        }
        Files.move(tmp.toPath(), jar.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    // Java only finds a jar's manifest when it is at the front.
    private static int rank(String name) { return name.equals("META-INF/") ? 0 : name.equals("META-INF/MANIFEST.MF") ? 1 : 2; }

    private static void add(ZipOutputStream out, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(FIXED_TIME);
        out.putNextEntry(e);
        out.write(data);
        out.closeEntry();
    }

    /** What a new player downloads: unzip it into an empty folder and run Launcher.bat. */
    private static void zipLauncher(File launcher, File zip) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            add(out, "Launcher.bat", Launcher.BAT.getBytes(StandardCharsets.US_ASCII));
            add(out, Updater.SELF, Hashes.readAll(launcher));
        }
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
}
