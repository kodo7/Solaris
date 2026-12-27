package trevhaven.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Manifest {
    public static final String HEADER = "trevhaven-client 1";

    public static final class Entry {
        public final String path, sha256;
        public final long size;
        public Entry(String path, long size, String sha256) { this.path = path; this.size = size; this.sha256 = sha256; }
    }

    public static final class Setting {
        public final String section, key, value;
        public Setting(String section, String key, String value) { this.section = section; this.key = key; this.value = value; }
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

    public Map<String, Entry> byPath() {
        Map<String, Entry> m = new LinkedHashMap<String, Entry>();
        for (Entry e : files) m.put(e.path.toLowerCase(Locale.ROOT), e);
        return m;
    }

    static final String[] PLAYER_OWN = { "settings.ini", "data/", "map/", "chats/", "screenshots/", "cave/", "logs/", "custom_res/", "launcher/" };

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
            if (own.endsWith("/") ? l.startsWith(own) : l.equals(own)) return "the player's own file: " + p;
        if (l.equals("launcher.bat")) return "Launcher.bat (it is never replaced while it runs)";
        return null;
    }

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

    public static Manifest read(byte[] data) throws IOException {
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
