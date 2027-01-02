package haven;

import java.awt.Color;
import java.io.*;
import java.util.*;

import haven.INIFile.Pair;

/**
 * settings.ini: every setting a player might change, in one file, in sections, with a comment
 * for each (hnhserver, 2026-11-13). It replaces haven.conf and haven.ini; on the first start
 * those (if in the client folder) are merged into it and set aside in data/old. The Windows
 * registry, where the default client keeps its settings, is never read (the user, 2026-12-04).
 *
 * The client rewrites this file whenever a setting changes in the game, so edit it while the
 * client is closed. A line it does not know is kept, in [Other].
 */
public final class SettingsFile {
	private SettingsFile() {
	}

	/** A section heading: { "[Name]", what it holds }. A setting: { key, default, what it does }. */
	private static final String[][] LAYOUT = {
		{ "[General]", "Everyday options." },
		{ "toggleCA", "false", "Turn Criminal Acts on when you log in." },
		{ "toggleTR", "false", "Turn Tracking on when you log in." },
		{ "onlineNotifier", "true", "Tell you when kin come online or go offline." },
		{ "showDayTime", "false", "Show the time of day on screen." },
		{ "timestamp", "false", "Show the time in front of each chat line." },
		{ "use_smileys", "true", "Show smileys like :) as pictures in chat." },
		{ "chat_font_size", "12", "The chat's text size, 10 to 24 (Options > General, Chat Text Size)." },
		{ "new_chat", "false", "Use the new-style chat window (restart the client after changing)." },
		{ "editmode", "pc", "How text boxes treat keys: pc (normal) or emacs." },
		{ "buddysort", "", "How the kin list is sorted (the kin window sets this)." },
		{ "optwndtab", "", "The options window tab that was open last." },

		{ "[Display]", "What is drawn, and how." },
		{ "fps_limit", "60", "Most frames per second while the window is focused: 10 to 240, or none (the Video tab of the options window)." },
		{ "fps_limit_bg", "10", "The same while it is not focused or is minimised. Other logged-in accounts and bots are updated at this rate then." },
		{ "vsync", "true", "Wait for the monitor to show each frame. No limit then goes above the monitor's refresh rate." },
		{ "showNames", "true", "Show characters' names over their heads." },
		{ "showOtherNames", "true", "Always show your kin's names." },
		{ "show_gob_health", "false", "Show how damaged objects are, in %." },
		{ "showDamage", "true", "Show the total damage an animal or character has taken over its head." },
		{ "critterAuras", "true", "Draw circles around ladybugs, silkmoths and dragonflies." },
		{ "clickAuras", "true", "Right-click in the circle around a critter or a highlighted herb to use it." },
		{ "flaskMeters", "false", "Show how full waterskins, flasks and buckets are." },
		{ "showq", "true", "Always show item quality." },
		{ "studyHistory", "true", "In the study, show a faded picture of the curio that was last in each empty slot." },
		{ "show_direction", "true", "Show the direction when dowsing." },
		{ "showpath", "true", "Show where your character is walking to." },
		{ "showpathAll", "false", "Show where every creature and character is walking to." },
		{ "pathfinder", "false", "Pathfinder on (the Pathfinder menu button): clicks walk around obstacles. Ctrl+Shift-click uses it once while off." },
		{ "pathfinderLine", "false", "Draw the pathfinder's path as a line." },
		{ "pathfinderRectangles", "false", "Draw the boxes of the things the pathfinder walks around." },
		{ "enableSpaceHearth", "false", "Default keys: Space travels to your Hearth Fire, Shift+Space hides the chat. Off: the other way round." },
		{ "enableLiftClick", "false", "Ctrl+Right-click an object to lift it." },
		{ "landMemo", "false", "Disable land memorizing: Ctrl+Right-click on the map counts as a plain right-click." },
		{ "autoMenu", "false", "Right-click menus with only one option: take it right away (hold Shift to see the menu)." },
		{ "autoOptions", "", "Menu options to take right away when a right-click menu has them, for example: Pick, Harvest (hold Shift to see the menu)." },
		{ "ctrlFirstOption", "true", "Ctrl+Right-click an item or object to take the first option of its menu. Turning on Ctrl Lift or the pathfinder switches this off." },
		{ "repeatOption", "true", "Ctrl+Shift+Right-click an item and pick from its menu: the same is done to all of that kind in that window." },
		{ "altWalk", "true", "With an item on the cursor, Alt+Left-click in the world walks there instead of dropping the item." },
		{ "altDrop", "false", "The reverse: a left-click in the world walks there, and only Alt+Left-click drops the item on the cursor. Turning this on switches altWalk off." },
		{ "reverseShiftScroll", "false", "Reverse Shift + Scroll: with Shift held, scrolling over an inventory, stockpile or barter stand moves items the other way." },
		{ "autoDrink", "false", "Drink water from your inventory by itself when stamina falls below auto_drink_at." },
		{ "auto_drink_at", "30", "The stamina, in %, below which autoDrink drinks: 1 to 99." },
		{ "autoDropLeeches", "true", "Drop leeches on your character on the ground (the checkbox in the Equipment window)." },
		{ "autoStore", "true", "Put a carried object into the first empty slot of a window that opens, such as a Cart's. After a click on a slot, not again until you right-click in the world." },
		{ "autoStoreDelay", "100", "How long that (and autoFill) waits after the window's last part has arrived, in ms: 50 to 1000. Raise it if nothing gets stored on a slow connection." },
		{ "autoFill", "true", "Put materials from your inventory into a build sign as you open it, as many as it still needs, best quality first (any kind of bough, wax, metal, brick, clay or stone). A box you used is left alone until you close the window." },
		{ "objMouseHLight", "false", "Highlight the object under the mouse." },
		{ "objectBlink", "false", "Highlight objects while holding Alt." },
		{ "window_animations", "true", "Windows grow and fade in as they open, and shrink away as they close." },
		{ "newclaim", "true", "Faster claim highlighting." },
		{ "showFlavors", "false", "Show small decorative ground objects (restart the client after changing)." },
		{ "tileAA", "false", "Blend the edges between ground tiles." },
		{ "light_mood", "true", "Lighting Mood: each time of day its own colour, a moonlit blue night, warm flickering firelight, the screen's edges a little darker (Options > Video)." },
		{ "show_rain", "true", "Show the rain (and play its sound) when it rains (Options > Video)." },
		{ "tile_effects", "true", "A little dust where a tile is mined through (Options > Video)." },
		{ "fullscreen", "false", "Start the client in full screen (Options > Video; restart the client after changing)." },
		{ "simple_plants", "true", "Draw crops in a simpler way (the Simple Plants button)." },
		{ "showRadius", "true", "Show radius rings (the Radius button)." },
		{ "showHidden", "true", "Draw a box where hidden objects stand, to click them by (the Hidden button)." },
		{ "hide_objects_on", "false", "Ctrl + H: hide the objects listed under Hidden Objects (off until you turn it on)." },
		{ "hcolor", "0,0,0,128", "Colour of those boxes: red,green,blue,opacity (each 0-255; default black at 50%)." },
		{ "uicolor", "0,0,0,220", "Background colour of windows and right-click menus: red,green,blue,opacity (each 0-255). Used with the Custom Theme." },
		{ "panel_theme", "true", "Panel look: buttons and boxes inside windows, right-click menus, tooltips and inventory/toolbar slots flat, in the theme's colours (Options > Interface). false: the older look." },
		{ "customtheme", "true", "Use Custom Theme: windows and right-click menus in the colour above, and your custom equipment picture. false: the original game look, as in Ender." },
		{ "oldbars", "false", "The game's original health, stamina and speed bars instead of the new ones. They can't be moved or resized." },
		{ "crop_stages", "false", "Show each crop's growth stage over it, e.g. 2/4 (green when fully grown)." },
		{ "tree_stages", "true", "Show each growing tree's stage at its base, e.g. 3/6 (red to green; nothing when fully grown)." },
		{ "hideTressp", "false", "Hide trespass scents." },
		{ "hideTheft", "false", "Hide theft scents." },
		{ "hideAsslt", "false", "Hide assault scents." },
		{ "hideVand", "false", "Hide vandalism scents." },
		{ "hideBatt", "false", "Hide battery scents." },
		{ "hideMurd", "false", "Hide murder scents." },
		{ "zoom", "true", "Zoom with the mouse wheel." },
		{ "smoothZoom", "false", "Zoom glides to the new level. false: it jumps there at once." },
		{ "noborders", "false", "Let the camera move past the screen's edges (can cause trouble entering a house or cave)." },
		{ "camera_edge", "0", "How close to the screen's edge your character can get before the camera follows: 0 (as usual) to 100 (almost at the edge)." },
		{ "defcam", "fixed", "Camera type (the options window sets this)." },
		{ "camargs", "", "That camera's own settings (the options window sets this)." },
		{ "clicktgtarg1", "10", "Speed of the click-to-move camera, 0 (fast) to 20 (slow)." },
		{ "fixedcakearg1", "10", "Speed of the fixed camera, 0 (fast) to 20 (slow)." },
		{ "sshot_compress", "false", "Screenshots: save smaller (compressed) files." },
		{ "sshot_noui", "false", "Screenshots: leave out the interface." },
		{ "sshot_nonames", "false", "Screenshots: leave out names." },

		{ "[Sound]", "Sound and music." },
		{ "sound_on", "true", "Sound effects on." },
		{ "sfx_vol", "75", "Sound effects volume, 0 to 100." },
		{ "splash_vol", "100", "The splash of an item dropped in water, 0 to 100 percent of the sound effects volume." },
		{ "music_on", "true", "Music on." },
		{ "music_vol", "35", "Music volume, 0 to 100." },
		{ "login_music_vol", "20", "The login screen's music, 0 to 100 (the slider there)." },
		{ "house_music", "true", "Play the music inside houses." },
		{ "fishing_music", "true", "Play the music while fishing." },
		{ "cave_music", "true", "Play the music below ground (caves and mines)." },
		{ "alert_on", "true", "Alert sounds (the Alerts tab) on. They have their own volume, apart from the other sounds." },
		{ "alert_vol", "100", "Alert sounds volume, 0 to 100." },
		{ "bgmen", "true", "Background music on (the client's older music switch)." },
		{ "sfxvol", "1.0", "The client's older sound volume setting, 0.0 to 1.0." },

		{ "[Map]", "The minimap." },
		{ "mapWalk", "true", "Click the minimap to walk there. Off: only Ctrl+click does." },
		{ "drawIcons", "true", "Draw highlighted herbs as icons on the map." },
		{ "show_minimap_profits", "true", "Show highlighted herbs, animals and objects on the map (also circles herbs in the world)." },
		{ "hiddenMapIcons", "", "Those of them without an icon on the map (the list button above the minimap sets this)." },
		{ "show_minimap_radius", "false", "Show your vision radius on the map." },
		{ "minimap_fog", "false", "Fog of war: gray the parts of the map your characters have not had in sight since the client started." },
		{ "show_minimap_players", "true", "Show other characters on the map, as dots in their kin-list colour (white if unknown)." },
		{ "showBeast", "true", "Ring dangerous animals (the Animal button)." },
	};

	static final String HIGHLIGHTS = "Highlights", HIDDEN = "Hidden Objects", ALERTS = "Alerts", KEYS = "Keys",
			OTHER = "Other";

	/** Settings from old clients that nothing reads any more: dropped when merging. */
	private static final Set<String> OBSOLETE = new HashSet<String>(Arrays.asList(
		"GoogleAPIKey", "autohearth", "dontScaleMMIcons", "fastFlowerAnim", "hearthred", "hearthunknown",
		"highlightObjects", "highlightSkills", "radar", "showViewDistance", "showgobpath", "showothergobpath",
		"version", "showDebug", "mgridDebug", "hideObjects",
		"toggleCL",			// (the claim buttons on the map are remembered now: MinimapPanel.ClaimButton)
		"autoSaveMinimaps", "new_minimap"));	// (the minimap is always kept now, by world: MiniMap.keepDir)

	private static final Set<String> KNOWN = new HashSet<String>();
	static {
		for (String[] row : LAYOUT)
			if (!row[0].startsWith("["))
				KNOWN.add(row[0]);
	}

	/**
	 * Highlights added to the default list after players already had their own: each is given once
	 * to a player's list (a line they delete afterwards stays deleted). The wolf, the user 2026-12-12.
	 */
	private static final String[][] ADDED_HIGHLIGHTS = {
		{ "kritter/wolf", "0xDD0000" },
		{ "herbs/amberinsect", "0x8E8E8E" },	// Insect in Amber, grey as Edelweiss (the user, 2026-12-14)
		{ "herbs/bottle-message", "0x8E8E8E" },	// Message in a Bottle, grey as Insect in Amber (the user, 2026-12-15)
		{ "herbs/seaoyster", "0x8E8E8E" },	// Sea Oyster, grey as the River Pearl Mussel (the user, 2026-12-27)
		{ "terobjs/anthill", "0x8E8E8E" },	// Ant hills and the small creatures, with minimap icons (MapView.extraIcon; the user, 2026-12-28)
		{ "kritter/ladybug", "0x8E8E8E" },
		{ "kritter/dragonfly", "0x8E8E8E" },
		{ "kritter/moth", "0x8E8E8E" },
		{ "herbs/inkweed", "0x8E8E8E" },	// Inkweed, grey as the other herbs, its picture on the minimap (the user, 2026-12-28)
		{ "herbs/bloodstern", "0x8E8E8E" },	// Blood Stern, the same (the user, 2026-12-28)
		{ "kritter/hen", "0x8E8E8E" },
		{ "kritter/frog", "0x8E8E8E" },
		{ "kritter/rat", "0x8E8E8E" },
		{ "kritter/boat", "0x4F86C6" },
		{ "kritter/aurochs", "0x8E8E8E" },	// Aurochs and mouflon (mufflon to the game), grey as the deer (the user, 2026-12-31)
		{ "kritter/mufflon", "0x8E8E8E" },
	};
	/** The setting that remembers which of ADDED_HIGHLIGHTS a player has been given (comma-separated). */
	static final String HIGHLIGHTS_ADDED = "highlightsAdded";

	private static final String GATES = "gfx/arch/gates";
	/** The setting that remembers that gates were taken off the hidden objects (showGates). */
	static final String GATES_SHOWN = "gatesShown";

	/** The highlight colours as written (picture = colour), in order, for writing back. */
	private static final LinkedHashMap<String, String> highlights = new LinkedHashMap<String, String>();

	/**
	 * Reads settings.ini into Config (its options, highlights and hidden objects). Without one (the
	 * first start of this client), merges haven.conf and haven.ini from its own folder, writes
	 * settings.ini, and sets the old files aside.
	 */
	public static synchronized void load() {
		Properties opts = Config.options;
		highlights.clear();
		Config.hideObjectList.clear();
		KeyBinding.forget();
		Alerts.forget();
		if (ClientFiles.SETTINGS.isFile()) {
			read(ClientFiles.SETTINGS, opts);
			if (oldDefaults()) {	// (the untouched yellow list of the first releases: the new defaults instead, the user 2026-12-03)
				highlights.clear();
				readDefaultHighlights();
				save();
			}
			if (addNewHighlights(opts) | Alerts.giveDefaults(opts) | showGates(opts))
				save();
		} else {
			merge(opts);
			addNewHighlights(opts);
			Alerts.giveDefaults(opts);
			showGates(opts);
			save();
			for (String n : new String[] { "haven.conf", "haven.ini" }) // (merged into settings.ini: set aside)
				if (new File(n).isFile())
					ClientFiles.move(new File(n), ClientFiles.old(n));
		}
		applyHighlights();
	}

	private static void read(File f, Properties opts) {
		try {
			BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
			try {
				String section = "", line;
				while ((line = br.readLine()) != null) {
					line = line.trim();
					if (line.length() == 0 || line.startsWith(";") || line.startsWith("#"))
						continue;
					if (line.startsWith("[") && line.endsWith("]")) {
						section = line.substring(1, line.length() - 1).trim();
						continue;
					}
					int eq = line.indexOf('=');
					if (eq <= 0)
						continue;
					String key = line.substring(0, eq).trim(), val = line.substring(eq + 1).trim();
					if (section.equalsIgnoreCase(HIGHLIGHTS))
						highlights.put(key, val);
					else if (section.equalsIgnoreCase(ALERTS)) {
						if (val.length() > 0)
							Alerts.restore(key, val);
					} else if (section.equalsIgnoreCase(HIDDEN)) {
						if (yes(val))
							Config.hideObjectList.add(key);
					} else if (section.equalsIgnoreCase(KEYS))
						KeyBinding.restore(key, val);
					else
						opts.setProperty(key, val);
				}
			} finally {
				br.close();
			}
		} catch (IOException e) {
			System.out.println("[settings] could not read " + f + ": " + e);
		}
	}

	/** Gives the player any of ADDED_HIGHLIGHTS not given before; true if the list of those given changed. */
	private static boolean addNewHighlights(Properties opts) {
		TreeSet<String> given = new TreeSet<String>();
		for (String k : opts.getProperty(HIGHLIGHTS_ADDED, "").split(","))
			if (k.trim().length() > 0)
				given.add(k.trim());
		boolean changed = false;
		for (String[] h : ADDED_HIGHLIGHTS) {
			if (given.contains(h[0]))
				continue;
			if (!highlights.containsKey(h[0]))
				highlights.put(h[0], h[1]);
			given.add(h[0]);
			changed = true;
		}
		if (changed) {
			StringBuilder b = new StringBuilder();
			for (String k : given)
				b.append(b.length() > 0 ? "," : "").append(k);
			opts.setProperty(HIGHLIGHTS_ADDED, b.toString());
		}
		return changed;
	}

	/**
	 * Gates were hidden by default before: takes them off the hidden objects, once (a player who hides
	 * them afterwards keeps them hidden). True if it was done now. The user, 2027-01-02.
	 */
	private static boolean showGates(Properties opts) {
		if (opts.getProperty(GATES_SHOWN, "").equals("true"))
			return false;
		Config.hideObjectList.remove(GATES);
		opts.setProperty(GATES_SHOWN, "true");
		return true;
	}

	private static boolean yes(String v) {
		return v.equalsIgnoreCase("yes") || v.equalsIgnoreCase("true") || v.equals("1") || v.equalsIgnoreCase("on");
	}

	/** The first start: haven.conf and haven.ini in the client folder (or the default colours). */
	private static void merge(Properties opts) {
		File conf = new File("haven.conf");
		if (conf.isFile()) {
			try {
				InputStream in = new FileInputStream(conf);
				try {
					opts.load(in);
				} finally {
					in.close();
				}
			} catch (IOException e) {
				System.out.println("[settings] could not read haven.conf: " + e);
			}
		}
		String hidden = opts.getProperty("hideObjects", "gfx/arch/walls,gfx/arch/cabin,gfx/arch/inn,gfx/terobjs/plants,gfx/terobjs/trees,gfx/terobjs/bumlings,gfx/tiles/wald,gfx/tiles/dwald");
		for (String name : hidden.split(","))
			if (name.trim().length() > 0)
				Config.hideObjectList.add(name.trim());
		for (String k : OBSOLETE)
			opts.remove(k);
		File ini = new File("haven.ini");
		if (ini.isFile())
			readHighlights(ini);
		else
			readDefaultHighlights();
		// (no Windows registry: the default client keeps its settings there; Solaris keeps everything in its own folder, the user 2026-12-04)
	}

	/** The [HIGHLIGHT] section of an old haven.ini. */
	private static void readHighlights(File ini) {
		try {
			readHighlights(new FileInputStream(ini));
		} catch (IOException e) {
			System.out.println("[settings] could not read haven.ini: " + e);
		}
	}

	/** The default colours, from inside game-res.jar (a new install with no old files). */
	/** True if the colours read are exactly the old default list (highlights-old.ini): never changed by the player. */
	private static boolean oldDefaults() {
		InputStream in = ClientFiles.gameData("highlights-old.ini");
		if (in == null || highlights.isEmpty())
			return false;
		LinkedHashMap<String, String> mine = new LinkedHashMap<String, String>(highlights);
		try {
			highlights.clear();
			readHighlights(in);
			if (highlights.size() != mine.size())
				return false;
			for (Map.Entry<String, String> e : highlights.entrySet()) {
				String v = mine.get(e.getKey());
				if (v == null || !Color.decode(v).equals(Color.decode(e.getValue())))
					return false;
			}
			return true;
		} catch (Exception e) {
			return false;
		} finally {
			highlights.clear();
			highlights.putAll(mine);
		}
	}

	private static void readDefaultHighlights() {
		InputStream in = ClientFiles.gameData("highlights.ini");
		if (in == null)
			return;
		try {
			readHighlights(in);
		} catch (IOException e) {
			System.out.println("[settings] could not read the default highlights: " + e);
		}
	}

	private static void readHighlights(InputStream in) throws IOException {
		BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
		try {
			String line;
			boolean on = false;
			while ((line = br.readLine()) != null) {
				line = line.trim();
				if (line.startsWith("[")) {
					on = line.equalsIgnoreCase("[HIGHLIGHT]");
					continue;
				}
				int eq = line.indexOf('=');
				if (!on || eq <= 0 || line.startsWith(";") || line.startsWith("#"))
					continue;
				highlights.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
			}
		} finally {
			br.close();
		}
	}

	/** Config.minimap_highlights from the colours read (a line that is not a colour is skipped). */
	private static void applyHighlights() {
		ArrayList<Pair<String, Color>> list = new ArrayList<Pair<String, Color>>();
		for (Map.Entry<String, String> e : highlights.entrySet()) {
			try {
				list.add(new Pair<String, Color>(e.getKey(), Color.decode(e.getValue())));
			} catch (NumberFormatException ex) {
				System.out.println("[settings] not a colour in [" + HIGHLIGHTS + "]: " + e.getKey() + " = " + e.getValue());
			}
		}
		Config.minimap_highlights = list;
	}

	/** Writes settings.ini from Config: every section, each setting with its comment. */
	public static synchronized void save() {
		Properties opts = Config.options;
		StringBuilder b = new StringBuilder();
		String nl = System.getProperty("line.separator", "\n");
		b.append("; Client settings").append(nl);
		b.append("; Lines starting with ; are comments. Change a value after the = sign.").append(nl);
		b.append("; true/false switch a setting on or off. The client rewrites this file when a setting").append(nl);
		b.append("; changes in the game, so edit it while the client is closed.").append(nl);
		for (String[] row : LAYOUT) {
			if (row[0].startsWith("[")) {
				b.append(nl).append(row[0]).append(nl).append("; ").append(row[1]).append(nl);
				continue;
			}
			b.append(nl).append("; ").append(row[2]).append(nl);
			b.append(row[0]).append(" = ").append(opts.getProperty(row[0], row[1])).append(nl);
		}
		b.append(nl).append('[').append(HIGHLIGHTS).append(']').append(nl);
		b.append("; Herbs, animals and objects shown on the map: picture name = colour (0xRRGGBB).").append(nl);
		b.append("; Delete a line to stop highlighting that one.").append(nl);
		for (Map.Entry<String, String> e : highlights.entrySet())
			b.append(e.getKey()).append(" = ").append(e.getValue()).append(nl);
		b.append(nl).append('[').append(HIDDEN).append(']').append(nl);
		b.append("; Objects not drawn in the world (the Hide buttons and the options window set these).").append(nl);
		b.append("; Delete a line, or change yes to no, to show them again.").append(nl);
		List<String> hidden;
		synchronized (Config.hideObjectList) {
			hidden = new ArrayList<String>(Config.hideObjectList);
		}
		Collections.sort(hidden);
		for (String name : hidden)
			b.append(name).append(" = yes").append(nl);
		b.append(nl).append('[').append(ALERTS).append(']').append(nl);
		b.append("; Alarms (the options window's Alerts tab): part of the picture name = .wav file | on or off | volume in %").append(nl);
		b.append("; and, if wanted, | dead (rings for dead animals too) | name:what the list calls it.").append(nl);
		b.append("; player/unknown is white dots, player/red is red kin, and so on.").append(nl);
		for (String line : Alerts.settings())
			b.append(line).append(nl);
		b.append(nl).append('[').append(KEYS).append(']').append(nl);
		b.append("; Shortcuts (the options window's Keys tab). A line without the ; is a changed key; none = no key.").append(nl);
		for (String line : KeyBinding.settings())
			b.append(line).append(nl);
		List<String> other = new ArrayList<String>();
		for (Object k : opts.keySet())
			if (!KNOWN.contains(k.toString()) && !OBSOLETE.contains(k.toString()))
				other.add(k.toString());
		if (!other.isEmpty()) {
			Collections.sort(other);
			b.append(nl).append('[').append(OTHER).append(']').append(nl);
			b.append("; Settings the client keeps but has no place for above.").append(nl);
			for (String k : other)
				b.append(k).append(" = ").append(opts.getProperty(k)).append(nl);
		}
		try {
			Writer w = new OutputStreamWriter(new FileOutputStream(ClientFiles.SETTINGS), "UTF-8");
			try {
				w.write(b.toString());
			} finally {
				w.close();
			}
		} catch (IOException e) {
			System.out.println("[settings] could not write settings.ini: " + e);
		}
	}
}
