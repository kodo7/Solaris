package trevhaven.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * The settings a published version forces on every player's settings.ini (the user, 2026-12-13):
 * each one is applied ONCE (remembered by its fingerprint in launcher/settings-applied.txt), so a
 * player may change it again afterwards; a new value for it is applied once more. Nothing else in
 * the file changes: every other line, comment and setting stays as the player has it.
 *
 * Settings the client added since (with their defaults) need nothing here: the client fills in
 * any setting missing from the file with its default.
 */
final class SettingsForce {
    private SettingsForce() { }

    /** The sections of settings.ini whose lines are lists of their own (not options): a key is only looked for in its own one there. */
    static final Set<String> LISTS = new HashSet<String>(Arrays.asList("highlights", "hidden objects", "alerts"));

    /** Applies the settings not applied yet. Returns how many were. */
    static int apply(File clientDir, List<Manifest.Setting> settings, File appliedFile) throws IOException {
        Set<String> applied = new LinkedHashSet<String>();
        if (appliedFile.isFile())
            for (String l : new String(Hashes.readAll(appliedFile), StandardCharsets.UTF_8).split("\r?\n")) if (!l.trim().isEmpty()) applied.add(l.trim());
        List<Manifest.Setting> todo = new ArrayList<Manifest.Setting>();
        for (Manifest.Setting s : settings) if (!applied.contains(s.id())) todo.add(s);
        if (todo.isEmpty()) return 0;
        File ini = new File(clientDir, "settings.ini");
        String text = ini.isFile() ? new String(Hashes.readAll(ini), StandardCharsets.UTF_8) : "";
        boolean bom = text.startsWith("﻿");
        if (bom) text = text.substring(1);
        String nl = text.contains("\r\n") || text.isEmpty() ? "\r\n" : "\n";
        List<String> lines = new ArrayList<String>(Arrays.asList(text.replace("\r\n", "\n").split("\n", -1)));
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);   // (the last line break)
        for (Manifest.Setting s : todo) set(lines, s.section, s.key, s.value);
        StringBuilder b = new StringBuilder(bom ? "﻿" : "");
        for (String l : lines) b.append(l).append(nl);
        Hashes.writeWhole(ini, b.toString().getBytes(StandardCharsets.UTF_8));
        for (Manifest.Setting s : todo) applied.add(s.id());
        StringBuilder a = new StringBuilder();
        for (String id : applied) a.append(id).append('\n');
        Hashes.writeWhole(appliedFile, a.toString().getBytes(StandardCharsets.UTF_8));
        return todo.size();
    }

    /** Sets one key in the lines: where it already is, else at the end of its section (made if missing). */
    static void set(List<String> lines, String section, String key, String value) {
        String want = section.trim().toLowerCase(Locale.ROOT);
        boolean list = LISTS.contains(want);
        String current = "";
        int found = -1, sectionEnd = -1;
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i).trim();
            if (t.startsWith("[") && t.endsWith("]")) { current = t.substring(1, t.length() - 1).trim().toLowerCase(Locale.ROOT); continue; }
            if (current.equals(want) && !t.isEmpty()) sectionEnd = i;
            if (t.isEmpty() || t.startsWith(";") || t.startsWith("#")) continue;
            int eq = t.indexOf('=');
            if (eq <= 0 || !t.substring(0, eq).trim().equals(key)) continue;
            boolean here = list ? current.equals(want) : !LISTS.contains(current);   // (an option is read from whichever options section it is in)
            if (here) found = i;
        }
        String line = key + " = " + value;
        if (found >= 0) { lines.set(found, line); return; }
        if (sectionEnd < 0) {
            for (int i = 0; i < lines.size(); i++) {
                String t = lines.get(i).trim();
                if (t.equalsIgnoreCase("[" + section.trim() + "]")) { sectionEnd = i; break; }
            }
        }
        if (sectionEnd >= 0) { lines.add(sectionEnd + 1, line); return; }
        if (!lines.isEmpty() && !lines.get(lines.size() - 1).trim().isEmpty()) lines.add("");
        lines.add("[" + section.trim() + "]");
        lines.add(line);
    }
}
