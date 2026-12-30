/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.awt.event.KeyEvent;
import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * The keyboard shortcuts the player may change (the user, 2026-12-29): Options > Controls. Each
 * has a name (what RootWidget does for it), a label and a default key. The player's own choices
 * are kept in data/keybinds.ini ("charsheet = Ctrl+T"), apart from settings.ini; a shortcut not
 * in that file has its default.
 *
 * A key is its key code and its modifiers (Ctrl, Alt, Shift), matched exactly.
 */
public final class KeyBinds {
	private KeyBinds() {
	}

	public static final int CTRL = 1, ALT = 2, SHIFT = 4;

	/** One shortcut: its name, label and default. */
	public static final class Bind {
		public final String name, label;
		final int defCode, defMods;
		int code, mods;

		Bind(String name, String label, int code, int mods) {
			this.name = name; this.label = label;
			this.defCode = this.code = code;
			this.defMods = this.mods = mods;
		}

		/** "Ctrl+T", "End", or "(none)". */
		public String keyText() { load(); return text(code, mods); }	// (the saved keys read in first: the Controls tab showed the defaults until a key had been pressed, the user 2026-12-30)
	}

	/** Every shortcut, in the order the Controls tab lists them. */
	public static final List<Bind> BINDS = Collections.unmodifiableList(Arrays.asList(
		new Bind("crawl", "Crawl", KeyEvent.VK_Q, ALT),
		new Bind("walk", "Walk", KeyEvent.VK_W, ALT),
		new Bind("run", "Run", KeyEvent.VK_E, ALT),
		new Bind("sprint", "Sprint", KeyEvent.VK_R, ALT),
		new Bind("drink", "Drink Water", KeyEvent.VK_UNDEFINED, 0),	// (none until the player sets one: the first water in the inventory, the user 2026-12-30)
		new Bind("charsheet", "Character Sheet", KeyEvent.VK_T, CTRL),
		new Bind("kin", "Kin List", KeyEvent.VK_B, CTRL),
		new Bind("search", "Search (Craft & Build)", KeyEvent.VK_S, CTRL),
		new Bind("minimap", "Fold The Minimap", KeyEvent.VK_M, CTRL),
		new Bind("recenter", "Recenter The Camera", KeyEvent.VK_F, CTRL),
		new Bind("screenshot", "Take A Screenshot", KeyEvent.VK_END, 0),
		new Bind("nearest", "Nearest Object's Menu", KeyEvent.VK_ENTER, 0),
		new Bind("nextenemy", "Next Enemy (Fight)", KeyEvent.VK_TAB, CTRL),
		new Bind("logout", "Log Out", KeyEvent.VK_L, ALT),
		new Bind("grid", "Ground Grid", KeyEvent.VK_G, CTRL),
		new Bind("xray", "X-Ray (Outlines Only)", KeyEvent.VK_X, CTRL),
		new Bind("hide", "Hide Objects", KeyEvent.VK_H, CTRL),
		new Bind("avatar", "Portrait, Meters, Buffs", KeyEvent.VK_A, CTRL),
		new Bind("render", "Stop Drawing The World", KeyEvent.VK_Y, CTRL),
		new Bind("tilecenter", "Click To Tile Centers", KeyEvent.VK_Z, CTRL),
		new Bind("debug", "Debug Text", KeyEvent.VK_D, CTRL),
		new Bind("servergrid", "Server Grid", KeyEvent.VK_G, SHIFT),
		new Bind("botignore", "Clear Bots' Ignore List", KeyEvent.VK_F9, SHIFT),
		new Bind("botdebug", "Bot Messages In Console", KeyEvent.VK_F11, SHIFT),
		new Bind("menudebug", "Menu Actions In Console", KeyEvent.VK_F12, SHIFT)));

	static final String FILE = "keybinds.ini";
	private static boolean loaded = false;

	/** The modifiers held for this key press. */
	public static int mods(KeyEvent ev) {
		return ((ev.isControlDown() ? CTRL : 0) | (ev.isAltDown() ? ALT : 0) | (ev.isShiftDown() ? SHIFT : 0));
	}

	/** The name of the shortcut this key press is, or null. */
	public static String match(KeyEvent ev) {
		load();
		int code = ev.getKeyCode(), mods = mods(ev);
		if (code == KeyEvent.VK_UNDEFINED) return (null);
		for (Bind b : BINDS)
			if (b.code == code && b.mods == mods) return (b.name);
		return (null);
	}

	/**
	 * This shortcut now on this key. Another one on that key takes this one's old key instead (the
	 * two swap), so no key does two things. Saved at once.
	 */
	public static void set(Bind b, int code, int mods) {
		load();
		for (Bind o : BINDS) {
			if (o != b && o.code == code && o.mods == mods) { o.code = b.code; o.mods = b.mods; }
		}
		b.code = code; b.mods = mods;
		save();
	}

	/** Every shortcut back to its default. Saved at once. */
	public static void reset() {
		load();
		for (Bind b : BINDS) { b.code = b.defCode; b.mods = b.defMods; }
		save();
	}

	// ------------------------------------------------------------ key names

	private static Map<Integer, String> names;
	private static Map<String, Integer> codes;

	private static synchronized void names() {
		if (names != null) return;
		Map<Integer, String> n = new HashMap<Integer, String>();
		Map<String, Integer> c = new HashMap<String, Integer>();
		for (Field f : KeyEvent.class.getFields()) {
			if (!f.getName().startsWith("VK_") || !Modifier.isStatic(f.getModifiers()) || f.getType() != int.class) continue;
			try {
				int v = f.getInt(null);
				String word = nice(f.getName().substring(3));
				if (!n.containsKey(v)) n.put(v, word);
				c.put(squash(word), v);
			} catch (IllegalAccessException e) {
			}
		}
		names = n; codes = c;
	}

	/** "PAGE_UP" as "Page Up", "F9" as it is. */
	private static String nice(String vk) {
		StringBuilder b = new StringBuilder();
		for (String w : vk.split("_")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
		}
		return (b.toString());
	}

	private static String squash(String s) { return (s.replace(" ", "").replace("_", "").toLowerCase(Locale.ROOT)); }

	/** A key as written: "Ctrl+Shift+F9". */
	public static String text(int code, int mods) {
		names();
		if (code == KeyEvent.VK_UNDEFINED) return ("(none)");
		String k = names.get(code);
		if (k == null) k = "Key " + code;
		return (((mods & CTRL) != 0 ? "Ctrl+" : "") + ((mods & ALT) != 0 ? "Alt+" : "") + ((mods & SHIFT) != 0 ? "Shift+" : "") + k);
	}

	/** A key as written back into { code, mods }, or null if it is not one. */
	static int[] parse(String s) {
		names();
		int mods = 0;
		String[] parts = s.trim().split("\\+");
		for (int i = 0; i < parts.length - 1; i++) {
			String p = parts[i].trim().toLowerCase(Locale.ROOT);
			if (p.equals("ctrl")) mods |= CTRL;
			else if (p.equals("alt")) mods |= ALT;
			else if (p.equals("shift")) mods |= SHIFT;
			else return (null);
		}
		Integer code = codes.get(squash(parts[parts.length - 1]));
		return (code == null ? null : new int[] { code, mods });
	}

	// ------------------------------------------------------------ the file

	private static synchronized void load() {
		if (loaded) return;
		loaded = true;
		File f = ClientFiles.data(FILE);
		if (!f.isFile()) return;
		try {
			BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
			try {
				String line;
				while ((line = r.readLine()) != null) {
					line = line.trim();
					if (line.isEmpty() || line.startsWith(";") || line.startsWith("#")) continue;
					int eq = line.indexOf('=');
					if (eq < 0) continue;
					String name = line.substring(0, eq).trim(), key = line.substring(eq + 1);
					int semi = key.indexOf(';');
					if (semi >= 0) key = key.substring(0, semi);		// (the label after it)
					key = key.trim();
					int[] k = parse(key);
					if (k == null) continue;
					for (Bind b : BINDS) if (b.name.equals(name)) { b.code = k[0]; b.mods = k[1]; }
				}
			} finally {
				r.close();
			}
		} catch (IOException e) {
			System.out.println("[keys] could not read " + FILE + ": " + e);
		}
	}

	private static synchronized void save() {
		String nl = System.getProperty("line.separator");
		StringBuilder b = new StringBuilder();
		b.append("; Keyboard shortcuts (Options > Controls sets these). Delete a line for its default.").append(nl);
		for (Bind k : BINDS)
			b.append(k.name).append(" = ").append(k.keyText()).append("    ; ").append(k.label).append(nl);
		try {
			Writer w = new OutputStreamWriter(new FileOutputStream(ClientFiles.data(FILE)), "UTF-8");
			try {
				w.write(b.toString());
			} finally {
				w.close();
			}
		} catch (IOException e) {
			System.out.println("[keys] could not write " + FILE + ": " + e);
		}
	}
}
