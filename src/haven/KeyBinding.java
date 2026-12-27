package haven;

import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.util.*;

/**
 * The keyboard shortcuts that can be changed (options window, Keys tab). Only changes are kept, under
 * [Keys] in settings.ini. UI offers a key-pressed here before it becomes a global key, and drops the
 * key-typed that follows a press taken here.
 */
public abstract class KeyBinding {
	public static final int SHIFT = 1, CTRL = 2, ALT = 4;		// as in UI.modflags()

	/** A key with its modifiers. */
	public static final class Key {
		private static final Map<String, Integer> codes = new HashMap<String, Integer>();
		private static final Map<Integer, String> names = new HashMap<Integer, String>();
		static {
			for (Field f : KeyEvent.class.getFields()) {
				if (!f.getName().startsWith("VK_"))
					continue;
				try {
					codes.put(f.getName().substring(3), f.getInt(null));
					names.put(f.getInt(null), f.getName().substring(3));
				} catch (IllegalAccessException e) {
				}
			}
		}
		public static final Key NONE = new Key(KeyEvent.VK_UNDEFINED, 0);

		public final int code, mods;

		public Key(int code, int mods) {
			this.code = code;
			this.mods = mods;
		}

		/** The key of a key-pressed event. */
		public static Key of(KeyEvent ev) {
			int code = ev.getKeyCode();
			if (code == KeyEvent.VK_UNDEFINED)
				code = ev.getExtendedKeyCode();		// letters such as \u0103 have no VK_ code
			int mods = (ev.isShiftDown() ? SHIFT : 0) | (ev.isControlDown() ? CTRL : 0)
					| ((ev.isAltDown() || ev.isAltGraphDown()) ? ALT : 0);
			return new Key(code, mods);
		}

		/** Reads what stored() writes; null if it is not a key. */
		static Key parse(String s) {
			String[] parts = s.trim().split("\\+");
			if (parts.length == 0)
				return null;
			int mods = 0;
			for (int i = 0; i < parts.length - 1; i++) {
				String m = parts[i].trim();
				if (m.equalsIgnoreCase("Shift"))
					mods |= SHIFT;
				else if (m.equalsIgnoreCase("Ctrl"))
					mods |= CTRL;
				else if (m.equalsIgnoreCase("Alt"))
					mods |= ALT;
				else
					return null;
			}
			String name = parts[parts.length - 1].trim().toUpperCase(Locale.ROOT).replace(' ', '_');
			if (name.equals("NONE"))
				return NONE;
			Integer code = codes.get(name);
			if (code == null && name.startsWith("#")) {
				try {
					code = Integer.parseInt(name.substring(1), 16);
				} catch (NumberFormatException e) {
				}
			}
			return (code == null || code == KeyEvent.VK_UNDEFINED) ? null : new Key(code, mods);
		}

		/** Shift, Ctrl and the like, which are no key of their own. */
		public boolean isModifier() {
			switch (code) {
			case KeyEvent.VK_UNDEFINED:
			case KeyEvent.VK_SHIFT:
			case KeyEvent.VK_CONTROL:
			case KeyEvent.VK_ALT:
			case KeyEvent.VK_ALT_GRAPH:
			case KeyEvent.VK_META:
			case KeyEvent.VK_WINDOWS:
				return true;
			}
			return false;
		}

		private String prefix() {
			return (((mods & CTRL) != 0) ? "Ctrl+" : "") + (((mods & ALT) != 0) ? "Alt+" : "")
					+ (((mods & SHIFT) != 0) ? "Shift+" : "");
		}

		/** As written in settings.ini, the same in every language. */
		String stored() {
			if (code == KeyEvent.VK_UNDEFINED)
				return "none";
			String name = names.get(code);
			return prefix() + ((name != null) ? name : "#" + Integer.toHexString(code));
		}

		/** As shown to the player. */
		public String toString() {
			return (code == KeyEvent.VK_UNDEFINED) ? "none" : prefix() + KeyEvent.getKeyText(code);
		}

		public boolean equals(Object o) {
			return (o instanceof Key) && ((Key) o).code == code && ((Key) o).mods == mods;
		}

		public int hashCode() {
			return (code << 3) | mods;
		}
	}

	private static final Map<String, KeyBinding> all = new LinkedHashMap<String, KeyBinding>();
	/** The changes as settings.ini has them, including those for names this version does not know. */
	private static final Map<String, String> stored = new LinkedHashMap<String, String>();

	public final String id, group, name;
	public final Key def;
	private final int ignore;		// modifiers that the default key does not care about
	private volatile Key changed;	// null: the default

	private KeyBinding(String id, String group, String name, int code, int mods, int ignore) {
		this.id = id;
		this.group = group;
		this.name = name;
		this.def = new Key(code, mods);
		this.ignore = ignore;
		all.put(id, this);
	}

	/** Does what the key is for. False: not now, so the press goes on to whatever else uses it. */
	abstract boolean act(UI ui);

	public static Collection<KeyBinding> all() {
		return Collections.unmodifiableCollection(all.values());
	}

	public static KeyBinding get(String id) {
		return all.get(id);
	}

	public Key key() {
		Key k = changed;
		return (k == null) ? def : k;
	}

	private boolean matches(Key press, boolean lenient) {
		Key k = key();
		if (k.code == KeyEvent.VK_UNDEFINED || press.code != k.code)
			return false;
		int differ = press.mods ^ k.mods;
		if (lenient && changed == null)
			differ &= ~ignore;
		return differ == 0;
	}

	/** A key-pressed that no widget wanted: true if a binding took it. */
	public static boolean press(UI ui, KeyEvent ev) {
		Key press = Key.of(ev);
		for (KeyBinding b : all.values())
			if (b.matches(press, false) && b.act(ui))
				return true;
		for (KeyBinding b : all.values())		// only then those that ignore an extra modifier
			if (b.matches(press, true) && b.act(ui))
				return true;
		return false;
	}

	private void change(Key key) {
		if (key != null && key.equals(def))
			key = null;
		changed = key;
		if (key == null)
			stored.remove(id);
		else
			stored.put(id, key.stored());
	}

	/** Gives a binding a key (null: its default) and takes it from any other that had it; returns those. */
	public static synchronized List<KeyBinding> set(KeyBinding b, Key key) {
		b.change(key);
		List<KeyBinding> lost = new ArrayList<KeyBinding>();
		if (!b.key().equals(Key.NONE)) {
			for (KeyBinding o : all.values()) {
				if (o != b && o.key().equals(b.key())) {
					o.change(Key.NONE);
					lost.add(o);
				}
			}
		}
		return lost;
	}

	public static synchronized void reset() {
		for (KeyBinding b : all.values())
			b.change(null);
	}

	/** SettingsFile is about to read settings.ini. */
	static synchronized void forget() {
		stored.clear();
		for (KeyBinding b : all.values())
			b.changed = null;
	}

	/** A line of [Keys]. */
	static synchronized void restore(String id, String value) {
		stored.put(id, value);
		KeyBinding b = all.get(id);
		if (b == null)
			return;
		Key key = Key.parse(value);
		if (key == null)
			System.out.println("[settings] not a key in [Keys]: " + id + " = " + value);
		b.changed = (key == null || key.equals(b.def)) ? null : key;
	}

	/** The lines of [Keys]: the changes, and the other bindings commented out so that they can be found. */
	static synchronized List<String> settings() {
		List<String> ret = new ArrayList<String>();
		for (KeyBinding b : all.values())
			ret.add(stored.containsKey(b.id) ? b.id + " = " + stored.get(b.id) : "; " + b.id + " = " + b.def.stored());
		for (Map.Entry<String, String> e : stored.entrySet())
			if (!all.containsKey(e.getKey()))
				ret.add(e.getKey() + " = " + e.getValue());
		return ret;
	}

	private static final String TOGGLES = "Toggles";

	static {
		new KeyBinding("nightvision", TOGGLES, "Night vision", KeyEvent.VK_N, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.nightvision = !Config.nightvision;
				return true;
			}
		};
		new KeyBinding("grid", TOGGLES, "Ground grid", KeyEvent.VK_G, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.grid = !Config.grid;
				return true;
			}
		};
		new KeyBinding("serverGrid", TOGGLES, "Server grid", KeyEvent.VK_G, SHIFT, ALT) {
			boolean act(UI ui) {
				Config.serverGrid = !Config.serverGrid;
				return true;
			}
		};
		new KeyBinding("xray", TOGGLES, "X-ray (outlines only)", KeyEvent.VK_X, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.xray = !Config.xray;
				return true;
			}
		};
		new KeyBinding("hideObjects", TOGGLES, "Hide objects (Hide tab)", KeyEvent.VK_H, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.hide = !Config.hide;
				return true;
			}
		};
		new KeyBinding("portrait", TOGGLES, "Portrait, meters, buffs", KeyEvent.VK_A, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.showMyAvatar = !Config.showMyAvatar;
				return true;
			}
		};
		new KeyBinding("drawWorld", TOGGLES, "Stop drawing the world", KeyEvent.VK_Y, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				ui.account.render = !ui.account.render;
				return true;
			}
		};
		new KeyBinding("tileClicks", TOGGLES, "Click to tile centers", KeyEvent.VK_Z, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.assign_to_tile = !Config.assign_to_tile;
				return true;
			}
		};
		new KeyBinding("debugText", TOGGLES, "Debug text", KeyEvent.VK_D, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				Config.showDebug = !Config.showDebug;
				return true;
			}
		};
	}
}
