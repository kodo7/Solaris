package trevhaven.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * One published version of the client: every file it is made of (path, size, SHA-256), the
 * command that starts it, and the settings forced on every player's settings.ini.
 *
 * As text, one line each:
 *   trevhaven-client 1
 *   version 2026-12-13_201500
 *   launch -Xms1G -Xmx1G -jar haven.jar 187.4.209.18
 *   file 9f86d0...  1048576  haven.jar          (hash, size in bytes, path: always last, may hold spaces)
 *   setting [General] showq = true              ([section of settings.ini] key = value)
 *   end
 *
 * The last line is "end", so a manifest cut short in the middle is never taken for a whole one.
 */
public final class Manifest {
    public static final String HEADER = "trevhaven-client 1";

    /** One file: where it goes (relative, always with /), how big, its fingerprint (64 lower-case hex). */
    public static final class Entry {
        public final String path, sha256;
        public final long size;
        public Entry(String path, long size, String sha256) { this.path = path; this.size = size; this.sha256 = sha256; }
    }

    /** One forced setting: the section of settings.ini it goes in, its key and its value. */
    public static final class Setting {
        public final String section, key, value;
        public Setting(String section, String key, String value) { this.section = section; this.key = key; this.value = value; }
        /** Its fingerprint: a setting is applied to a player's file once (until its value changes). */
        public String id() { return Hashes.sha256(section.toLowerCase(Locale.ROOT) + "\n" + key + "\n" + value); }
    }

    public final String version;
    public final List<String> launch;
    public final List<Entry> files;
    public final List<Setting> settings;

    public Manifest(String version, List<String> launch, List<Entry> files, List<Setting> settings) {
        this.version = version; this.launch = Collections.unmodifiableList(new ArrayList<String>(launch));
        this.files = Collections.unmodifiableList(new ArrayList<Entry>(files));
        this.settings = Collections.unmodifiableList(new ArrayList<Setting>(settings));
    }

    /** The files by path, lower-cased (Windows does not tell case apart). */
    public Map<String, Entry> byPath() {
        Map<String, Entry> m = new LinkedHashMap<String, Entry>();
        for (Entry e : files) m.put(e.path.toLowerCase(Locale.ROOT), e);
        return m;
    }

    // ---------------------------------------------------------------- what may never be in it

    /**
     * Folders and files that are the player's own: the updater never writes, replaces or deletes
     * them, and a manifest that lists one is refused whole. (settings.ini is only ever edited by
     * the forced settings, one key at a time.) scripts/ too (the user, 2027-01-01): the players'
     * scripts are theirs alone; no update ever adds, replaces or deletes one.
     */
    static final String[] PLAYER_OWN = { "settings.ini", "data/", "map/", "chats/", "screenshots/", "cave/", "logs/", "custom_res/", "launcher/", "scripts/" };

    private static final String OWN = "the player's own file: ";

    /** Why a path cannot be in a manifest, or null if it can. */
    public static String badPath(String p) {
        if (p == null || p.isEmpty()) return "an empty path";
        if (p.length() > 400) return "a path too long";
        if (p.startsWith("/") || p.contains("\\") || p.contains(":") || p.contains("//")) return "not a plain relative path: " + p;
        for (String part : p.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return "not a plain relative path: " + p;
            if (part.endsWith(".") || part.endsWith(" ") || part.startsWith(" ")) return "a name Windows cannot keep: " + p;
        }
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c < 32 || c == 127 || "<>\"|?*".indexOf(c) >= 0) return "a character Windows cannot keep: " + p;
        }
        String l = p.toLowerCase(Locale.ROOT);
        for (String own : PLAYER_OWN)
            if (own.endsWith("/") ? l.startsWith(own) : l.equals(own)) return OWN + p;
        if (l.equals("launcher.bat")) return "Launcher.bat (it is never replaced while it runs)";
        return null;
    }

    // ---------------------------------------------------------------- reading and writing

    public String write() {
        StringBuilder b = new StringBuilder();
        b.append(HEADER).append('\n');
        b.append("version ").append(version).append('\n');
        b.append("launch");
        for (String a : launch) b.append(' ').append(a);
        b.append('\n');
        for (Entry e : files) b.append("file ").append(e.sha256).append(' ').append(e.size).append(' ').append(e.path).append('\n');
        for (Setting s : settings) b.append("setting [").append(s.section).append("] ").append(s.key).append(" = ").append(s.value).append('\n');
        b.append("end\n");
        return b.toString();
    }

    public static boolean goodVersion(String v) { return v != null && v.matches("[0-9A-Za-z_.-]{1,64}"); }
    static boolean goodHash(String h) { return h != null && h.matches("[0-9a-f]{64}"); }

    /** Reads a manifest, checking every line. Throws IOException naming what is wrong. */
    public static Manifest read(byte[] data) throws IOException { return read(data, false); }

    /**
     * The same; with 'installed', the record of what was installed last: a file now counted as the
     * player's own (an old version's scripts/) is left out of it, not a reason to refuse it, so it is
     * never taken for a dropped file and removed.
     */
    public static Manifest read(byte[] data, boolean installed) throws IOException {
        String text = new String(data, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) text = text.substring(1);
        String[] lines = text.replace("\r\n", "\n").split("\n", -1);
        if (lines.length < 4 || !lines[0].equals(HEADER)) throw new IOException("not a client manifest");
        String version = null;
        List<String> launch = null;
        List<Entry> files = new ArrayList<Entry>();
        List<Setting> settings = new ArrayList<Setting>();
        Set<String> seen = new HashSet<String>();
        boolean ended = false;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (ended) { if (!line.isEmpty()) throw new IOException("text after the end"); continue; }
            if (line.equals("end")) { ended = true; continue; }
            if (line.startsWith("version ")) {
                version = line.substring(8);
                if (!goodVersion(version)) throw new IOException("a bad version name");
            } else if (line.startsWith("launch")) {
                String rest = line.length() > 6 ? line.substring(7).trim() : "";
                launch = rest.isEmpty() ? new ArrayList<String>() : Arrays.asList(rest.split(" +"));
            } else if (line.startsWith("file ")) {
                String[] f = line.substring(5).split(" ", 3);
                if (f.length < 3 || !goodHash(f[0])) throw new IOException("a bad file line: " + line);
                long size;
                try { size = Long.parseLong(f[1]); } catch (NumberFormatException e) { throw new IOException("a bad file size: " + line); }
                if (size < 0) throw new IOException("a bad file size: " + line);
                String why = badPath(f[2]);
                if (why != null && installed && why.startsWith(OWN)) continue;
                if (why != null) throw new IOException("refused: " + why);
                if (!seen.add(f[2].toLowerCase(Locale.ROOT))) throw new IOException("a file listed twice: " + f[2]);
                files.add(new Entry(f[2], size, f[0]));
            } else if (line.startsWith("setting ")) {
                String rest = line.substring(8);
                int close = rest.indexOf("] "), eq = rest.indexOf(" = ");
                if (!rest.startsWith("[") || close <= 1 || eq <= close) throw new IOException("a bad setting line: " + line);
                String section = rest.substring(1, close), key = rest.substring(close + 2, eq).trim(), value = rest.substring(eq + 3);
                if (key.isEmpty() || key.contains("=") || key.startsWith(";") || key.startsWith("#") || key.startsWith("[") || !section.matches("[A-Za-z0-9_ -]{1,40}") || value.contains("\r"))
                    throw new IOException("a bad setting line: " + line);
                settings.add(new Setting(section, key, value));
            } else if (!line.isEmpty()) {
                throw new IOException("an unknown line: " + line);
            }
        }
        if (!ended) throw new IOException("the manifest is cut short (no end line)");
        if (version == null) throw new IOException("no version");
        if (launch == null || launch.isEmpty()) throw new IOException("no launch command");
        if (files.isEmpty()) throw new IOException("no files");
        return new Manifest(version, launch, files, settings);
    }

    public static Manifest read(File f) throws IOException { return read(Hashes.readAll(f)); }
}
