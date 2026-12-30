package haven;

import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.util.*;

import union.CustomMenu;
import union.JSBotUtils;
import union.KerriUtils;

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
		/** The console's key, which goes by the character typed: it moves around between layouts. */
		static final Key COLON = new Key(':');

		public final int code, mods;
		private final char ch;

		public Key(int code, int mods) {
			this.code = code;
			this.mods = mods;
			this.ch = 0;
		}

		private Key(char ch) {
			this.code = KeyEvent.VK_UNDEFINED;
			this.mods = 0;
			this.ch = ch;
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
			if (s.trim().equals("':'"))
				return COLON;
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
			if (ch != 0)
				return "'" + ch + "'";
			if (code == KeyEvent.VK_UNDEFINED)
				return "none";
			String name = names.get(code);
			return prefix() + ((name != null) ? name : "#" + Integer.toHexString(code));
		}

		/** Short enough for the corner of a toolbar slot; empty for no key. */
		String shortName() {
			if (code == KeyEvent.VK_UNDEFINED)
				return "";
			String name;
			if (code >= KeyEvent.VK_NUMPAD0 && code <= KeyEvent.VK_NUMPAD9) {
				name = "N" + (code - KeyEvent.VK_NUMPAD0);
			} else {
				switch (code) {
				case KeyEvent.VK_ADD: name = "N+"; break;
				case KeyEvent.VK_SUBTRACT: name = "N-"; break;
				case KeyEvent.VK_MULTIPLY: name = "N*"; break;
				case KeyEvent.VK_DIVIDE: name = "N/"; break;
				case KeyEvent.VK_DECIMAL: name = "N."; break;
				case KeyEvent.VK_BACK_QUOTE: name = "`"; break;
				case KeyEvent.VK_MINUS: name = "-"; break;
				case KeyEvent.VK_EQUALS: name = "="; break;
				case KeyEvent.VK_OPEN_BRACKET: name = "["; break;
				case KeyEvent.VK_CLOSE_BRACKET: name = "]"; break;
				case KeyEvent.VK_SEMICOLON: name = ";"; break;
				case KeyEvent.VK_QUOTE: name = "'"; break;
				case KeyEvent.VK_COMMA: name = ","; break;
				case KeyEvent.VK_PERIOD: name = "."; break;
				case KeyEvent.VK_SLASH: name = "/"; break;
				case KeyEvent.VK_BACK_SLASH: name = "\\"; break;
				case KeyEvent.VK_SPACE: name = "Spc"; break;
				case KeyEvent.VK_PAGE_UP: name = "PgUp"; break;
				case KeyEvent.VK_PAGE_DOWN: name = "PgDn"; break;
				case KeyEvent.VK_INSERT: name = "Ins"; break;
				default:
					name = KeyEvent.getKeyText(code);
					if (name.length() > 4)
						name = name.substring(0, 4);
				}
			}
			return (((mods & CTRL) != 0) ? "c+" : "") + (((mods & ALT) != 0) ? "a+" : "")
					+ (((mods & SHIFT) != 0) ? "s+" : "") + name;
		}

		/** As shown to the player. */
		public String toString() {
			if (ch != 0)
				return String.valueOf(ch);
			return (code == KeyEvent.VK_UNDEFINED) ? "none" : prefix() + KeyEvent.getKeyText(code);
		}

		public boolean equals(Object o) {
			return (o instanceof Key) && ((Key) o).code == code && ((Key) o).mods == mods && ((Key) o).ch == ch;
		}

		public int hashCode() {
			return (ch << 16) ^ (code << 3) ^ mods;
		}
	}

	private static final Map<String, KeyBinding> all = new LinkedHashMap<String, KeyBinding>();
	/** By the name of the menu button's resource. */
	private static final Map<String, KeyBinding> menuKeys = new HashMap<String, KeyBinding>();
	/** The changes as settings.ini has them, including those for names this version does not know. */
	private static final Map<String, String> stored = new LinkedHashMap<String, String>();

	public final String id, group, name;
	private final Key def;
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

	/** False: the character that comes with the key still goes where it would. */
	boolean swallows() {
		return true;
	}

	/** True: it works while typing too, if the text field has no use for the key. */
	boolean whileTyping() {
		return false;
	}

	public Key def() {
		return def;
	}

	public static Collection<KeyBinding> all() {
		return Collections.unmodifiableCollection(all.values());
	}

	public static KeyBinding get(String id) {
		return all.get(id);
	}

	public Key key() {
		Key k = changed;
		return (k == null) ? def() : k;
	}

	public boolean isDefault() {
		return key().equals(def());
	}

	private boolean matches(Key press, boolean lenient) {
		Key k = key();
		if (k.code == KeyEvent.VK_UNDEFINED || press.code != k.code)
			return false;
		int differ = press.mods ^ k.mods;
		if (lenient && isDefault())
			differ &= ~ignore;
		return differ == 0;
	}

	/**
	 * A key-pressed before any widget has seen it, for the action search, which also works in a text field.
	 * Only chords and F keys: a plain letter or an AltGr character would be lost to typing.
	 */
	static KeyBinding first(UI ui, KeyEvent ev) {
		Key press = Key.of(ev);
		boolean chord = (press.mods & (CTRL | ALT)) != 0 && !ev.isAltGraphDown();
		boolean function = (press.code >= KeyEvent.VK_F1 && press.code <= KeyEvent.VK_F12)
				|| (press.code >= KeyEvent.VK_F13 && press.code <= KeyEvent.VK_F24);
		KeyBinding search = all.get("search");
		return ((chord || function) && search.matches(press, false) && search.act(ui)) ? search : null;
	}

	/** A key-pressed that no widget wanted: the binding that took it, or null. */
	public static KeyBinding press(UI ui, KeyEvent ev) {
		return press(ui, ev, false);
	}

	/** typing: a text field has the keyboard and did not use the character of this key-pressed. */
	static KeyBinding press(UI ui, KeyEvent ev, boolean typing) {
		Key press = Key.of(ev);
		for (boolean lenient : new boolean[] { false, true })	// only then those that ignore an extra modifier
			for (KeyBinding b : all.values())
				if ((!typing || b.whileTyping()) && b.matches(press, lenient) && b.act(ui))
					return b;
		return null;
	}

	private void change(Key key) {
		if (key != null && key.equals(def()))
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
				if (o != b && o.key().equals(b.key()) && b.clashes(o)) {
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
		if (key != null)
			key = b.normalize(key);
		if (key == null || b.refuses(key) != null) {
			System.out.println("[settings] not a key for this in [Keys]: " + id + " = " + value);
			key = null;
		}
		b.changed = key;	// even if it is the default now: that can depend on a setting not read yet
	}

	/** The lines of [Keys]: the changes, and the other bindings commented out so that they can be found. */
	static synchronized List<String> settings() {
		List<String> ret = new ArrayList<String>();
		for (KeyBinding b : all.values())
			ret.add(stored.containsKey(b.id) ? b.id + " = " + stored.get(b.id) : "; " + b.id + " = " + b.def().stored());
		for (Map.Entry<String, String> e : stored.entrySet())
			if (!all.containsKey(e.getKey()))
				ret.add(e.getKey() + " = " + e.getValue());
		return ret;
	}

	/** A key the server answers to by its character. Moved elsewhere, it sends that character from there. */
	private static final class ServerKey extends KeyBinding {
		private final int sends;

		ServerKey(String id, String name, int code, int mods, int sends) {
			super(id, VIEW, name, code, mods, SHIFT);
			this.sends = sends;
		}

		boolean act(UI ui) {
			if (isDefault() || ui.slenhud == null)
				return false;		// unchanged, the character does it by itself
			ui.root.wdgmsg("gk", sends);
			return true;
		}

		boolean whileTyping() {
			return true;
		}
	}

	/** Whether what the server does for this character has been moved to another key. */
	static boolean replaced(char c) {
		for (KeyBinding b : all.values())
			if (b instanceof ServerKey && ((ServerKey) b).sends == c && !b.isDefault())
				return true;
		return false;
	}

	/** The letter of a built in menu button. The menu goes by the character typed, after the toolbars had the key. */
	private static final class MenuKey extends KeyBinding {
		private final String page;		// that the button is on

		MenuKey(String id, String name, String button, String page, int code) {
			super(id, MENU, name, code, 0, 0);
			this.page = page;
			menuKeys.put(CustomMenu.menu_prefix + button, this);
		}

		boolean act(UI ui) {
			return false;
		}

		Key normalize(Key k) {
			return (k.mods == SHIFT) ? new Key(k.code, 0) : k;
		}

		String refuses(Key k) {
			boolean letter = (k.code >= KeyEvent.VK_A && k.code <= KeyEvent.VK_Z)
					|| (k.code >= KeyEvent.VK_0 && k.code <= KeyEvent.VK_9);
			return (k.equals(Key.NONE) || (letter && k.mods == 0)) ? null : "A menu key is a single letter or digit.";
		}
	}

	/** The binding that gives this menu button its letter; null if it has its own. */
	static KeyBinding menuKey(String button) {
		return menuKeys.get(button);
	}

	/** The character of a menu key, 0 for none. */
	char letter() {
		return (char) key().code;
	}

	/** What a captured key means for this binding. */
	Key normalize(Key k) {
		return k;
	}

	/** Why this binding cannot have that key, or null. */
	String refuses(Key k) {
		return null;
	}

	/** True: a menu button may have the same key, which gets it when this binding passes it on. */
	boolean sharesWithMenu() {
		return false;
	}

	private boolean clashes(KeyBinding o) {
		if (this instanceof MenuKey && o instanceof MenuKey) {
			String a = ((MenuKey) this).page, b = ((MenuKey) o).page;
			return a.equals(b);
		}
		if (this instanceof MenuKey)
			return !o.sharesWithMenu();
		if (o instanceof MenuKey)
			return !sharesWithMenu();
		return true;
	}

	/** Whether a key-pressed starts this held key: exactly, or with modifiers that nobody else asks for. */
	boolean pressed(Key press) {
		if (matches(press, false))
			return true;
		if (!matches(press, true))
			return false;
		for (KeyBinding o : all.values())
			if (o != this && o.matches(press, false))
				return false;
		return true;
	}

	/** Whether a key-released ends it: the modifiers may have changed meanwhile. */
	boolean released(Key release) {
		return release.code != KeyEvent.VK_UNDEFINED && release.code == key().code;
	}

	private static final String MOVEMENT = "Movement", ACTIONS = "Actions", VIEW = "Camera and windows",
			MENU = "Menu letters", TOGGLES = "Toggles", DEBUG = "Bots and debugging";
	private static final int ANY = SHIFT | CTRL | ALT;

	/** A key held to walk; MapView takes it. */
	private static void walking(String id, String name, int code) {
		new KeyBinding(id, MOVEMENT, name, code, 0, ANY) {
			boolean act(UI ui) {
				return false;
			}
		};
	}

	static KeyBinding slot(int bar, int slot) {
		return all.get("bar" + (bar + 1) + "slot" + (slot + 1));
	}

	/** A bar's widget while it is on the screen (folded counts). */
	private static ToolbarWnd shownBar(UI ui, int bar) {
		ToolbarWnd w = OptWnd.toolbar(ui.menugrid, "toolbar" + (bar + 1));
		return (w != null && w.visible) ? w : null;
	}

	/** Each bar's slot and page keys. Only the digit bar has keys of its own. */
	private static void toolbar(final int bar, String group, int slots, int pages) {
		for (int i = 0; i < slots; i++) {
			final int slot = i;
			int code = KeyEvent.VK_UNDEFINED;
			if (bar == 0)
				code = (i == 9) ? KeyEvent.VK_0 : KeyEvent.VK_1 + i;
			new KeyBinding("bar" + (bar + 1) + "slot" + (i + 1), group, "Slot " + (i + 1), code, 0, SHIFT) {
				boolean act(UI ui) {
					ToolbarWnd w = shownBar(ui, bar);
					// an item is used with the modifiers held, but not with those of the key itself
					return w != null && w.useSlot(slot, ui.modflags() & ~key().mods);
				}

				boolean sharesWithMenu() {
					return true;
				}
			};
		}
		for (int i = 1; i <= pages; i++) {
			final int page = i;
			new KeyBinding("bar" + (bar + 1) + "page" + i, group, "Show page " + i, KeyEvent.VK_UNDEFINED, 0, 0) {
				boolean act(UI ui) {
					ToolbarWnd w = shownBar(ui, bar);
					if (w == null)
						return false;
					w.showPage(page);
					return true;
				}
			};
		}
	}

	private static void recenter(String id, String name, int code, int mods, int ignore) {
		new KeyBinding(id, VIEW, name, code, mods, ignore) {
			boolean act(UI ui) {
				if (ui.mapview == null)
					return false;
				ui.mapview.resetcam();
				return true;
			}
		};
	}

	/** Puts the minimap back onto the character, with camera the view too. No key until the player gives it one. */
	private static void recenterMinimap(String id, String name, final boolean camera) {
		new KeyBinding(id, VIEW, name, KeyEvent.VK_UNDEFINED, 0, 0) {
			boolean act(UI ui) {
				if (ui.minimap == null)
					return false;
				ui.minimap.recenter(camera);
				return true;
			}
		};
	}

	/** Swaps what is on the mouse with what that hand holds. No key until the player gives it one. */
	private static void hand(String id, String name, final int square) {
		new KeyBinding(id, ACTIONS, name, KeyEvent.VK_UNDEFINED, 0, 0) {
			boolean act(UI ui) {
				if (ui.menugrid == null)
					return false;
				ui.hands.press(square, key().code);
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
	}

	private static boolean travel(UI ui, String where) {
		if (ui.menugrid == null)
			return false;
		ui.menugrid.wdgmsg("act", "theTrav", where);
		return true;
	}

	static {
		walking("walkUp", "Move up", KeyEvent.VK_UP);
		walking("walkDown", "Move down", KeyEvent.VK_DOWN);
		walking("walkLeft", "Move left", KeyEvent.VK_LEFT);
		walking("walkRight", "Move right", KeyEvent.VK_RIGHT);
		String[] speeds = { "Crawl", "Walk", "Run", "Sprint" };
		int[] speedKeys = { KeyEvent.VK_Q, KeyEvent.VK_W, KeyEvent.VK_E, KeyEvent.VK_R };
		for (int i = 0; i < speeds.length; i++) {
			final int speed = i;
			new KeyBinding(speeds[i].toLowerCase(Locale.ROOT), MOVEMENT, speeds[i], speedKeys[i], ALT, SHIFT | CTRL) {
				boolean act(UI ui) {
					if (ui.speedget == null)
						return false;
					ui.speedget.setspeed(speed, true);
					return true;
				}
			};
		}

		new KeyBinding("village", MOVEMENT, "Travel to your Village", KeyEvent.VK_SPACE, CTRL, 0) {
			boolean act(UI ui) {
				return travel(ui, "village");
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("hearth", MOVEMENT, "Travel to your Hearth Fire", KeyEvent.VK_SPACE, SHIFT, 0) {
			public Key def() {
				return Config.enableSpaceHearth ? new Key(KeyEvent.VK_SPACE, 0) : super.def();
			}

			boolean act(UI ui) {
				return travel(ui, "hearth");
			}

			boolean whileTyping() {
				return true;
			}
		};

		new KeyBinding("search", ACTIONS, "Search all actions", KeyEvent.VK_F, CTRL, 0) {
			boolean act(UI ui) {
				if (ui.menugrid == null)
					return false;
				ActionSearch.toggle(ui);
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("drink", ACTIONS, "Drink", KeyEvent.VK_BACK_QUOTE, 0, SHIFT) {
			boolean act(UI ui) {
				if (ui.menugrid == null || (Config.profile && isDefault()))		// profiling uses that key
					return false;
				Drink.drink(ui);
				return true;
			}
		};
		new KeyBinding("pick", ACTIONS, "Pick up closest herb/critter", KeyEvent.VK_F, 0, 0) {
			boolean act(UI ui) {
				if (ui.menugrid == null)
					return false;
				PickNearest.press(ui, key().code);
				return true;
			}
		};
		hand("leftHand", "Left hand", Hands.LEFT);
		hand("rightHand", "Right hand", Hands.RIGHT);

		new KeyBinding("nearestObject", ACTIONS, "Nearest object's menu", KeyEvent.VK_ENTER, 0, ANY) {
			boolean act(UI ui) {
				if (ui.mapview == null || (key().code == KeyEvent.VK_ENTER && ui.make_window != null))	// Enter crafts
					return false;
				JSBotUtils.doClick(JSBotUtils.findNearestMapObject(110), 3, 0);
				return true;
			}

			boolean swallows() {
				return key().code != KeyEvent.VK_ENTER;		// Enter also activates dialogs
			}
		};
		new KeyBinding("cycleTarget", ACTIONS, "Cycle combat target", KeyEvent.VK_TAB, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				if (ui.fight == null)
					return false;
				ui.fight.cycleTarget();
				return true;
			}
		};
		new KeyBinding("logout", ACTIONS, "Log out", KeyEvent.VK_L, ALT, SHIFT | CTRL) {
			boolean act(UI ui) {
				if (ui.sess == null)
					return false;
				JSBotUtils.logoutChar();
				return true;
			}
		};

		recenter("recenter", "Recenter the camera", KeyEvent.VK_HOME, 0, ANY);
		recenter("recenter2", "Recenter the camera (2nd key)", KeyEvent.VK_F, CTRL | SHIFT, ALT);
		recenterMinimap("recenterBoth", "Recenter the camera and minimap", true);
		recenterMinimap("recenterMinimap", "Recenter the minimap", false);
		new KeyBinding("resetFog", VIEW, "Reset the fog of war", KeyEvent.VK_UNDEFINED, 0, 0) {	// no key until the player gives it one
			boolean act(UI ui) {
				if (ui.minimap == null)
					return false;
				FogOfWar.reset();
				if (ui.slenhud != null)
					ui.slenhud.error("Fog of war reset.");	// (nothing else shows it while the option is off)
				return true;
			}
		};
		new KeyBinding("screenshot", VIEW, "Take a screenshot", KeyEvent.VK_END, 0, ANY) {
			boolean act(UI ui) {
				RootWidget.screenshot = true;
				return true;
			}
		};
		new KeyBinding("minimap", VIEW, "Fold the minimap", KeyEvent.VK_M, CTRL, SHIFT | ALT) {
			boolean act(UI ui) {
				if (ui.minimappanel == null)
					return false;
				ui.minimappanel.fbtn.click();
				return true;
			}
		};
		new KeyBinding("minimapSize", VIEW, "Switch the minimap size", KeyEvent.VK_M, ALT, SHIFT) {
			boolean act(UI ui) {
				if (ui.minimappanel == null)
					return false;
				ui.minimappanel.togglesize();
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("foldPanel", VIEW, "Hide or show the chat", KeyEvent.VK_SPACE, 0, ANY) {
			public Key def() {
				return Config.enableSpaceHearth ? new Key(KeyEvent.VK_SPACE, SHIFT) : super.def();
			}

			boolean act(UI ui) {
				if (ui.slenhud == null)
					return false;
				ui.slenhud.togglefold();
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
		new ServerKey("inventory", "Inventory", KeyEvent.VK_TAB, 0, 9);
		new ServerKey("equipment", "Equipment", KeyEvent.VK_E, CTRL, 5);
		new ServerKey("globalChat", "Global chat", KeyEvent.VK_C, CTRL, 3);
		new KeyBinding("kin", VIEW, "Kin list", KeyEvent.VK_B, CTRL, SHIFT) {
			boolean act(UI ui) {
				BuddyWnd w = BuddyWnd.getInstance();
				if (w == null)
					return false;
				w.toggleShown();
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("character", VIEW, "Character sheet", KeyEvent.VK_T, CTRL, SHIFT) {
			boolean act(UI ui) {
				if (ui.wnd_char == null)
					return false;
				ui.wnd_char.toggle();
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("options", VIEW, "Options window", KeyEvent.VK_O, CTRL, SHIFT) {
			boolean act(UI ui) {
				if (ui.slenhud == null)
					return false;
				ui.slenhud.toggleopts();
				return true;
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("crafting", VIEW, "Crafting window (last recipe)", KeyEvent.VK_C, ALT, SHIFT) {
			boolean act(UI ui) {
				return ui.craftwnd != null && ui.craftwnd.toggle();
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("areaCount", VIEW, "Count objects in an area", KeyEvent.VK_L, CTRL, SHIFT) {
			boolean act(UI ui) {
				return AreaCount.toggle(ui);
			}

			boolean whileTyping() {
				return true;
			}
		};
		new KeyBinding("console", VIEW, "Console command", KeyEvent.VK_UNDEFINED, 0, 0) {
			public Key def() {
				return Key.COLON;		// opened by the globtype of SlenHud and RootWidget while unchanged
			}

			boolean act(UI ui) {
				ConsoleHost host = (ui.slenhud != null) ? ui.slenhud : ui.root;
				host.entercmd();
				return true;
			}
		};

		new MenuKey("menuScripts", "Script menu button", "script_root", "main", KeyEvent.VK_S);
		new MenuKey("menuActivate", "Activate scripts (in that menu)", "script_start", "scripts", KeyEvent.VK_A);
		new MenuKey("menuRunning", "Running scripts (in that menu)", "script_stop", "scripts", KeyEvent.VK_M);
		new MenuKey("menuStopAll", "Stop all scripts (in that menu)", "stop_all_scripts", "scripts", KeyEvent.VK_S);
		new KeyBinding("nextPage", MENU, "Next menu page", KeyEvent.VK_N, SHIFT, ALT) {
			boolean act(UI ui) {
				return ui.menugrid != null && ui.menugrid.nextPage();
			}
		};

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
				Config.saveOptions();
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

		toolbar(0, "Digit toolbar", 10, 5);
		toolbar(1, "Function toolbar", 12, 5);
		toolbar(2, "Numpad toolbar", 10, 0);
		toolbar(3, "Qwerty toolbar", 10, 0);

		new KeyBinding("clearIgnored", DEBUG, "Clear the bots' ignore list", KeyEvent.VK_F9, SHIFT, CTRL | ALT) {
			boolean act(UI ui) {
				KerriUtils.clearOL();
				return true;
			}
		};
		new KeyBinding("botMessages", DEBUG, "Bot messages in the console", KeyEvent.VK_F11, SHIFT, CTRL | ALT) {
			boolean act(UI ui) {
				JSBotUtils.showDebugToConsole = !JSBotUtils.showDebugToConsole;
				System.out.println("Debugging: " + JSBotUtils.showDebugToConsole);
				return true;
			}
		};
		new KeyBinding("menuActions", DEBUG, "Menu actions in the console", KeyEvent.VK_F12, SHIFT, CTRL | ALT) {
			boolean act(UI ui) {
				Config.mgridDebug = !Config.mgridDebug;
				System.out.println("Action debugging: " + Config.mgridDebug);
				return true;
			}
		};
	}
}
