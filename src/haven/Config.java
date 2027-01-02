/*
 *  This file is part of the Haven & Hearth game client.
 *  Copyright (C) 2009 Fredrik Tolf <fredrik@dolda2000.com>, and
 *                     Björn Johannessen <johannessen.bjorn@gmail.com>
 *
 *  Redistribution and/or modification of this file is subject to the
 *  terms of the GNU Lesser General Public License, version 3, as
 *  published by the Free Software Foundation.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  Other parts of this source tree adhere to other copying
 *  rights. Please see the file `COPYING' in the root directory of the
 *  source tree for details.
 *
 *  A copy the GNU Lesser General Public License is distributed along
 *  with the source tree of which this file is a part in the file
 *  `doc/LPGL-3'. If it is missing for any reason, please see the Free
 *  Software Foundation's website at <http://www.fsf.org/>, or write
 *  to the Free Software Foundation, Inc., 59 Temple Place, Suite 330,
 *  Boston, MA 02111-1307 USA
 */

package haven;

import static haven.Utils.getprop;

import haven.INIFile.Pair;

import java.awt.Color;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.URL;
import java.util.*;
import java.util.regex.Pattern;



public class Config {
	public static byte[] authck;
	public static String authuser;
	/**
	 * The server this client plays on, the game and its logins: the address after the options on the
	 * command line (run.bat: java ... -jar haven.jar ADDRESS), or this computer if none is given.
	 */
	public static String SERVER = "127.0.0.1";
	/**
	 * This client's version, sent to the server when connecting. Raise it by one when a new client
	 * is needed to play (then raise min_client_version in the server's settings.properties to match):
	 * older clients are turned away with "This client is out of date".
	 */
	public static final int CLIENT_VERSION = 1;
	/**
	 * The port of the game server's map web server, where the minimap pictures come from
	 * (map_port in the server's settings.properties). They are only ever fetched from SERVER.
	 */
	public static final int MAP_PORT = 1872;
	public static String authserv = SERVER;
	public static String defserv = SERVER;
	public static boolean fullscreen;
	public static boolean dbtext;
	public static boolean bounddb;
	public static boolean profile;
	public static boolean nolocalres;
	public static String resdir;
	public static boolean nopreload;
	public static String loadwaited, allused;
	public static boolean xray;
	public static boolean hide;
	public static boolean grid;
	public static boolean timestamp;
	public static boolean new_chat;
	public static boolean use_smileys;
	/** The chat panel's text size, in points: every text in it scales with it (ChatPanel; the user, 2026-12-28). */
	public static int chatFontSize = 12;
	public static final int CHAT_FONT_MIN = 10, CHAT_FONT_MAX = 24;
	public static boolean zoom;
	public static boolean smoothZoom;
	public static boolean noborders;
	/** How much closer to the screen's edges the character may get before the camera follows, in % (MapView.Camera.borderize). */
	public static int cameraEdge = 0;
	public static boolean simple_plants = true;
	public static boolean aimacrazyman = false;
	public static Set<String> hideObjectList;
	public static HashMap<Pattern, String> smileys;
	public static final boolean nightvision = true;	// the old darkness is gone: night is only Lighting Mood's colours (LightMood), which players can turn off (the user, 2026-12-30)
	public static Properties options, window_props;
	public static int sfxVol;
	public static int splashVol = 100;	// something thrown into water, in % of sfxVol
	public static int musicVol;
	public static boolean isMusicOn = false;
	public static boolean isSoundOn = true;
	/** The Alerts tab's sounds: their own volume (0-100) and on/off, apart from the other sounds (the user, 2026-11-29). */
	public static int alertVol;
	public static boolean isAlertOn = true;
	/** Which of the server's tunes are played (Options > Audio): the cabin, fishing and cave music. */
	public static boolean houseMusic = true, fishingMusic = true, caveMusic = true;
	/** Outdoors (Ambience): the wind and birds, and its songs; the ambience's volume (the songs go by the music's). */
	public static boolean outdoorAmbience = true, outdoorMusic = true;
	/** Trees lean a little in the wind (MapView.sway). */
	public static boolean swayTrees = true;
	/** Options > Video: start in full screen (settings.ini "fullscreen"; the -f switch works too). */
	public static boolean fullscreenOpt = false;
	/** Options > Interface: the panel look for windows' insides, right-click menus, tooltips and slots (settings.ini "panel_theme", on by default; the user, 2026-12-29). */
	public static boolean panelTheme = true;
	/** Water ripples and glints (Water). */
	public static boolean waterShimmer = true;
	/** Rain when the server's weather says so (Rain; Options > Video). */
	public static boolean showRain = true;
	/** Effects on a tile as it changes, such as the dust when a tile is mined through (MineDust; settings.ini "tile_effects", on by default; Options > Video; the user, 2026-12-31). */
	public static boolean tileEffects = true;
	/** The world's light: the time of day's colour, a blue night, warm flickering firelight, darker edges (LightMood; Options > Video). */
	public static boolean lightMood = true;
	/** The login screen's song (its slider there, 0-100), apart from the Music volume (the user, 2027-01-02). */
	public static volatile int loginMusicVol = 20;
	public static int ambVol = 20;	// (the user's defaults, 2026-12-29: Music 10, Sound 10, Alerts 50, Ambience 20)
	/** Loontick's pathfinder (from his Union client): on/off (the Pathfinder menu button), and whether to draw its path and the boxes it walks around (Options > General). */
	public static boolean pathfinder = false, pathfinderLine = false, pathfinderRectangles = false;
	/** Loontick's key options (Options > Controls): Space travels to the Hearth Fire, Ctrl+Right-click lifts, Ctrl+Right-click on land is a plain click. */
	public static boolean enableSpaceHearth = false, enableLiftClick = false, landMemo = false;
	public static boolean ctrlFirstOption = true;	// Ctrl + right click takes the first menu option (see FirstOption)
	public static boolean repeatOption = true;	// Ctrl + Shift + right click on an item (see RepeatOption)
	/** Loontick's debug keys (not saved): Ctrl+D debug text, Shift+G server grid, Shift+F12 menu actions in the console. */
	public static boolean showDebug = false, serverGrid = false, mgridDebug = false;
	public static boolean showRadius = true;
	public static boolean showHidden = true;
	public static boolean showBeast = true;
	public static boolean mapWalk = true;
	public static boolean autoDropLeeches = true;
	public static boolean autoStore = true;	// a carried object goes into a window that opens (see AutoStore)
	public static int autoStoreDelay = 100;	// ms after the last slot of that window has arrived
	public static final int STORE_DELAY_STEP = 50, MAX_STORE_DELAY = 1000;
	public static boolean autoFill = true;	// materials go into a build sign that opens (see AutoFill)
	public static boolean autoMenu = false;
	public static boolean showDamage = true;
	public static boolean critterAuras = true;
	public static boolean clickAuras = true;
	public static String autoOptions = "";	// menu options to take right away, with commas between them
	public static boolean showDirection;
	public static boolean showNames;
	public static boolean showOtherNames;
	public static boolean objectHighlighting;
	public static boolean onlineNotifier;
	public static boolean fastFlowerAnim = true;
	public static boolean objectBlink;
	public static boolean windowAnims;	// windows grow in and shrink away (Window; the user, 2026-11-27)
	public static boolean autoDrink;	// drink by itself when stamina falls below autoDrinkAt (SlenHud; the user, 2026-12-30)
	public static int autoDrinkAt = 30;	// (%, 1 to 99)
	public static boolean useSimpleMap;
	public static boolean showMyAvatar = true;
	public static boolean toggleCA;
	public static boolean toggleTR;
	public static boolean toggleCL;
	public static boolean tileAA;
	public static boolean showDayTime;
	public static boolean sshot_compress;
	public static boolean sshot_noui;
	public static boolean sshot_nonames;
	public static boolean newclaim;
	public static boolean showq;
	public static boolean studyHistory;
	public static boolean showpath;
	public static boolean showpathAll;
	public static boolean showFlavors = false;
	public static boolean drawIcons;
	// Framerate limits, while the window is focused and while it is not; 0 is none.
	public static int fps = 60;	// (as most screens: 50 on a 60 Hz screen judders)
	public static int bgfps = 10;
	public static final int MIN_FPS = 10, MAX_FPS = 240;
	public static boolean vsync = true;
	// Keep walking toward the cursor while the left button is held, sending the walk this often (ms).
	public static boolean holdToWalk = false;
	public static int holdWalkInterval = 250;
	public static final int HOLD_WALK_STEP = 50, MAX_HOLD_WALK = 1000;
	// Alt + left click with an item on the cursor walks instead of dropping it.
	public static boolean altWalk = true;
	// The reverse: a left click walks, and only Alt + left click drops the item. Only one of the two can be on.
	public static boolean altDrop = false;
	// Shift + scroll over an inventory, stockpile or barter stand moves items the other way.
	public static boolean reverseShiftScroll = false;
	public static Color hideColor = new Color(0, 0, 0, 128);	// (default: black at 50%)
	public static Color uiColor = new Color(0, 0, 0, 200);
	public static int hideAlpha;
	public static boolean hideTressp;
	public static boolean hideTheft;
	public static boolean hideAsslt;
	public static boolean hideBatt;
	public static boolean hideVand;
	public static boolean hideMurd;
	/** Use Custom Theme (Options > Custom): windows and right-click menus in uiColor, and the custom
	 *  equipment picture. Off: the original game's look, as in Ender (the dark green texture, gfx/hud/default/*). */
	public static boolean customTheme = true;
	public static boolean oldBars = false;
	/** Show Crop Stages (Options > General > World): each crop's stage over it, e.g. 2/4; green when fully grown. */
	public static boolean showCropStages = false;
	/** Show Tree Growth (Options > General > World): each growing tree's stage at its base, e.g. 3/6, red to green. */
	public static boolean showTreeStages = true;
	public static boolean flaskMeters = true;

	public static boolean assign_to_tile = false;

	public static boolean show_minimap_profits = true;
	public static boolean show_minimap_players = true;
	public static volatile Set<String> hiddenMapIcons = new LinkedHashSet<String>();	// highlights without an icon on the map
	public static boolean show_minimap_radius = true;
	/** Gray the parts of the minimap not had in sight since the client started (FogOfWar; Options > General). */
	public static boolean minimap_fog = false;
	public static boolean show_gob_health = true;
	public static boolean no_scent_smoke = true;
	public static boolean use_wasd = true;
	public static ArrayList<Pair<String, Color>> minimap_highlights = new ArrayList<Pair<String, Color>>();
	public static HashMap<String, HashMap<String, Float>> FEPMap = new HashMap<String, HashMap<String, Float>>();
	public static HashMap<String, CuriosityStat> CurioMap = new HashMap<String, CuriosityStat>();
	public static HashMap<String, Color> FEPColorMap = new HashMap<String, Color>();

	public static boolean map_show_curiosities = true;

	static {
		FEPColorMap.put("STR", new Color(100, 100, 100));
		FEPColorMap.put("AGI", new Color(100, 100, 100));
		FEPColorMap.put("INT", new Color(100, 100, 100));
		FEPColorMap.put("CON", new Color(100, 100, 100));
		FEPColorMap.put("PER", new Color(100, 100, 100));
		FEPColorMap.put("CHA", new Color(100, 100, 100));
		FEPColorMap.put("DEX", new Color(100, 100, 100));
		FEPColorMap.put("PSY", new Color(100, 100, 100));
	}

	static {
		{
			String p;
			if ((p = getprop("haven.authck", null)) != null)
				authck = Utils.hex2byte(p);
			authuser = getprop("haven.authuser", null);
			/* Solaris talks only to our own server (SERVER): no other login server, and nothing is ever
			 * fetched from anywhere else (pictures, error reports). Everything the game shows is bundled
			 * with the client; a missing picture shows as missing. The one thing downloaded is the
			 * minimap pictures, from our own server's map web server (MAP_PORT; MiniMap.Loader). */
			fullscreen = getprop("haven.fullscreen", "off").equals("on");
			loadwaited = getprop("haven.loadwaited", null);
			allused = getprop("haven.allused", null);
			dbtext = getprop("haven.dbtext", "off").equals("on");
			bounddb = getprop("haven.bounddb", "off").equals("on");
			profile = getprop("haven.profile", "off").equals("on");
			nolocalres = getprop("haven.nolocalres", "").equals("yesimsure");
			resdir = getprop("haven.resdir", null);
			nopreload = getprop("haven.nopreload", "no").equals("yes");
			xray = false;
			hide = false;			// (Ctrl + H: off until the player turns it on; then remembered: hide_objects_on, the user 2026-12-28)
			grid = false;
			timestamp = false;
			zoom = false;
			options = new Properties();
			window_props = new Properties();
			hideObjectList = Collections.synchronizedSet(new HashSet<String>());
			ClientFiles.moveOld();                     // old loose files into data/ (first start of this client)
			loadOptions();
			loadWindowOptions();
			loadSmileys();
			loadFEP();
			loadCurio();
		}
	}

	public static class CuriosityStat {
		public double baseLP;
		public int studyTime;
		public int attention;

		public CuriosityStat(double blp, float stime, int att) {
			baseLP = blp;
			studyTime = Math.round(stime * 60);
			attention = att;
		}
	}

	private static void loadCurio() {
		try {
			InputStream fstream = ClientFiles.gameData("curio.conf");   // (inside game-res.jar)
			if (fstream == null)
				return;
			InputStreamReader in = new InputStreamReader(fstream, "UTF-8");
			BufferedReader br = new BufferedReader(in);
			String strLine;
			while ((strLine = br.readLine()) != null) {
				strLine = strLine.trim();
				if (strLine.startsWith("\uFEFF"))
					strLine = strLine.substring(1);
				if (strLine.isEmpty() || strLine.startsWith("#"))
					continue;
				try {
					/* Loontick's lines: Name:LP:minutes:weight (an LP of 0 is not a curio,
					 * just how long the thing takes to make, as cheese or tea). */
					String[] p = strLine.split(":");
					if (p.length >= 4 && !strLine.contains("=")) {
						int n = p.length;
						String name = strLine.substring(0, strLine.length() - (p[n - 3].length() + p[n - 2].length() + p[n - 1].length() + 3));
						CurioMap.put(name, new CuriosityStat(Double.parseDouble(p[n - 3].trim()),
								Float.parseFloat(p[n - 2].trim()) / 60.0f, Integer.parseInt(p[n - 1].trim())));
						continue;
					}
					/* the old lines: Name=LP:n AT:n TIME:hours */
					String[] info = strLine.split("=");
					double blp = 0;
					int att = 0;
					float stime = 0.0f;
					for (String stat : info[1].split(" ")) {
						String[] tmp = stat.split(":");
						if (tmp[0].equals("LP"))
							blp = (double) Float.valueOf(tmp[1]);
						else if (tmp[0].equals("AT"))
							att = Integer.valueOf(tmp[1]);
						else if (tmp[0].equals("TIME"))
							stime = Float.valueOf(tmp[1]);
					}
					CurioMap.put(info[0], new CuriosityStat(blp, stime, att));
				} catch (RuntimeException e) {
					/* a line it cannot read is skipped */
				}
			}
			br.close();
			in.close();
			fstream.close();
		} catch (FileNotFoundException e) {
		} catch (IOException e) {
		}

	}

	private static void loadFEP() {
		try {
			InputStream fstream = ClientFiles.gameData("fep.conf");   // (inside game-res.jar)
			if (fstream == null)
				return;
			DataInputStream in = new DataInputStream(fstream);
			BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
			String strLine;
			while ((strLine = br.readLine()) != null) {
				if (strLine.indexOf('=') < 0)
					continue;
				HashMap<String, Float> fep = new HashMap<String, Float>();
				String[] tmp = strLine.split("=");
				String name;
				name = tmp[0].toLowerCase();
				if (name.charAt(0) == '@') {	// "@Plate Armor=AGI:-10": what a worn item gives (as the Ender client reads it)
					name = name.substring(1);
					fep.put("isItem", (float) 1.0);
				}
				tmp = tmp[1].trim().split(" ");
				for (String itm : tmp) {
					String tmp2[] = itm.split(":");
					fep.put(tmp2[0], Float.valueOf(tmp2[1]).floatValue());
				}
				FEPMap.put(name, fep);
			}
			br.close();
			in.close();
			fstream.close();
		} catch (FileNotFoundException e) {
		} catch (IOException e) {
		}

	}

	public static String mksmiley(String str) {
		synchronized (smileys) {
			for (Pattern p : Config.smileys.keySet()) {
				String res = Config.smileys.get(p);
				str = p.matcher(str).replaceAll(res);
			}
		}
		return str;
	}

	private static void usage(PrintStream out) {
		out.println("usage: haven.jar [-hdPf] [-u USER] [-C HEXCOOKIE] [-r RESDIR] [SERVER]");
	}

	public static void cmdline(String[] args) {
		PosixArgs opt = PosixArgs.getopt(args, "hdPU:fr:A:u:C:");
		if (opt == null) {
			usage(System.err);
			System.exit(1);
		}
		for (char c : opt.parsed()) {
			switch (c) {
			case 'h':
				usage(System.out);
				System.exit(0);
				break;
			case 'd':
				dbtext = true;
				break;
			case 'P':
				profile = true;
				break;
			case 'f':
				fullscreen = true;
				break;
			case 'r':
				resdir = opt.arg;
				break;
			case 'A':
				break;                                  // (another login server: ignored, logins go to SERVER)
			case 'U':
				break;                                  // (an address to download pictures from: ignored, nothing is downloaded)
			case 'u':
				authuser = opt.arg;
				break;
			case 'C':
				authck = Utils.hex2byte(opt.arg);
				break;
			}
		}
		if (opt.rest.length > 0 && opt.rest[0].trim().length() > 0) {   // the server's address (run.bat)
			SERVER = opt.rest[0].trim();
			authserv = SERVER;
			defserv = SERVER;
		}
	}

	public static double getSFXVolume() {
		return (double) sfxVol / 100;
	}

	/** The volume of the sound effect with this name. */
	static double getSFXVolume(String resnm) {
		return resnm.equals("sfx/plums") ? getSFXVolume() * splashVol / 100 : getSFXVolume();
	}

	public static double getAlertVolume() {
		return isAlertOn ? (double) alertVol / 100 : 0;
	}

	/** Whether this tune from the server is to be played (the House, Fishing and Cave Music boxes); any other: yes. */
	public static boolean musicWanted(String resnm) {
		if (resnm.equals("sfx/music/cabin")) return houseMusic;
		if (resnm.equals("sfx/music/sandhouse")) return houseMusic;   // (the Sandstone House's own song: TrevHaven 2026-12-14)
		if (resnm.equals("sfx/music/fishing")) return fishingMusic;
		if (resnm.equals("sfx/music/cave")) return caveMusic;
		return true;
	}

	public static int getMusicVolume() {
		return isMusicOn ? musicVol : 0;
	}

	private static void loadSmileys() {
		smileys = new HashMap<Pattern, String>();
		try {
			InputStream fstream = ClientFiles.gameData("smileys.conf");   // (inside game-res.jar)
			if (fstream == null)
				return;
			DataInputStream in = new DataInputStream(fstream);
			BufferedReader br = new BufferedReader(new InputStreamReader(in));
			String strLine;
			while ((strLine = br.readLine()) != null) {
				String[] tmp = strLine.split("\t");
				String smile, res;
				smile = tmp[0];
				res = "\\$img\\[smiley\\/" + tmp[1] + "\\]";
				smileys.put(
						Pattern.compile(smile, Pattern.CASE_INSENSITIVE
								| Pattern.LITERAL), res);
			}
			br.close();
			in.close();
			fstream.close();
		} catch (FileNotFoundException e) {
		} catch (IOException e) {
		}

	}

	private static void loadWindowOptions() {
		File inputFile = ClientFiles.data("windows.conf");
		if (!inputFile.exists()) {
			return;
		}
		try {
			window_props.load(new FileInputStream(inputFile));
		} catch (IOException e) {
			System.out.println(e);
		}
	}

	private static void loadOptions() {
		SettingsFile.load();                           // settings.ini: options, highlight colours, hidden objects
		String hideHighlight = options.getProperty("hcolor", "0,0,0,128");
		String uiHighlight = options.getProperty("uicolor", "0,0,0,220");

		String clist[] = hideHighlight.split(",");
		if(clist.length != 4) {
			clist[0] = "255"; clist[1] = "0"; clist[2] = "0"; clist[0] = "128";
		}
		String rlist[] = uiHighlight.split(",");
		if(rlist.length != 4) {
			rlist[0] = "255"; rlist[1] = "0"; rlist[2] = "0"; rlist[0] = "128";
		}

		hideColor = new Color(Integer.valueOf(clist[0]), Integer.valueOf(clist[1]), Integer.valueOf(clist[2]), Integer.valueOf(clist[3]));
		uiColor = new Color(Integer.valueOf(rlist[0]), Integer.valueOf(rlist[1]), Integer.valueOf(rlist[2]), Integer.valueOf(rlist[3]));


		zoom = options.getProperty("zoom", "true").equals("true");
		smoothZoom = options.getProperty("smoothZoom", "false").equals("true");
		noborders = options.getProperty("noborders", "false").equals("true");
		try { cameraEdge = Utils.clip(Integer.parseInt(options.getProperty("camera_edge", "0").trim()), 0, 100); }
		catch (NumberFormatException e) { cameraEdge = 0; }
		new_chat = options.getProperty("new_chat", "false").equals("true");
		use_smileys = options.getProperty("use_smileys", "true").equals("true");
		try { chatFontSize = Math.max(CHAT_FONT_MIN, Math.min(CHAT_FONT_MAX, Integer.parseInt(options.getProperty("chat_font_size", "12").trim()))); } catch (NumberFormatException e) { chatFontSize = 12; }
		isMusicOn = options.getProperty("music_on", "true").equals("true");
		isSoundOn = options.getProperty("sound_on", "true").equals("true");
		isAlertOn = options.getProperty("alert_on", "true").equals("true");
		houseMusic = !options.getProperty("house_music", "true").equals("false");
		fishingMusic = !options.getProperty("fishing_music", "true").equals("false");
		caveMusic = !options.getProperty("cave_music", "true").equals("false");
		outdoorAmbience = !options.getProperty("outdoor_ambience", "true").equals("false");
		swayTrees = !options.getProperty("sway_trees", "true").equals("false");
		fullscreenOpt = options.getProperty("fullscreen", "false").equals("true");
		panelTheme = !options.getProperty("panel_theme", "true").equals("false");
		if (fullscreenOpt) fullscreen = true;
		waterShimmer = !options.getProperty("water_shimmer", "true").equals("false");
		showRain = !options.getProperty("show_rain", "true").equals("false");
		tileEffects = !options.getProperty("tile_effects", "true").equals("false");
		lightMood = !options.getProperty("light_mood", "true").equals("false");
		outdoorMusic = !options.getProperty("outdoor_music", "true").equals("false");
		try { ambVol = Math.max(0, Math.min(100, Integer.parseInt(options.getProperty("ambience_vol", "20").trim()))); }
		catch (NumberFormatException e) { ambVol = 20; }
		try { loginMusicVol = Math.max(0, Math.min(100, Integer.parseInt(options.getProperty("login_music_vol", "20").trim()))); }
		catch (NumberFormatException e) { loginMusicVol = 20; }
		showDirection = options.getProperty("show_direction", "true").equals("true");
		showNames = options.getProperty("showNames", "true").equals("true");
		showOtherNames = options.getProperty("showOtherNames", "true").equals("true");
		showBeast = options.getProperty("showBeast", "true").equals("true");
		showRadius = options.getProperty("showRadius", "true").equals("true");
		showHidden = options.getProperty("showHidden", "true").equals("true");
		hide = options.getProperty("hide_objects_on", "false").equals("true");
		simple_plants = options.getProperty("simple_plants", "true").equals("true");
		objectHighlighting = options.getProperty("objMouseHLight", "false").equals("true");
		onlineNotifier = options.getProperty("onlineNotifier", "true").equals("true");
		showDayTime = options.getProperty("showDayTime", "false").equals("true");
		objectBlink = options.getProperty("objectBlink", "false").equals("true");
		windowAnims = options.getProperty("window_animations", "true").equals("true");
		autoDrink = options.getProperty("autoDrink", "false").equals("true");	// (our key: players who had it on keep it on)
		try { autoDrinkAt = Math.max(1, Math.min(99, Integer.parseInt(options.getProperty("auto_drink_at", "30").trim()))); }
		catch (NumberFormatException e) { autoDrinkAt = 30; }
		sshot_compress = options.getProperty("sshot_compress", "false").equals("true");
		sshot_noui = options.getProperty("sshot_noui", "false").equals("true");
		sshot_nonames = options.getProperty("sshot_nonames", "false").equals("true");
		newclaim = options.getProperty("newclaim", "true").equals("true");
		showq = options.getProperty("showq", "true").equals("true");
		studyHistory = options.getProperty("studyHistory", "true").equals("true");
		showpath = options.getProperty("showpath", "true").equals("true");
		showFlavors = options.getProperty("showFlavors", "false").equals("true");
		showpathAll = options.getProperty("showpathAll", "false").equals("true");
		pathfinder = options.getProperty("pathfinder", "false").equals("true");
		pathfinderLine = options.getProperty("pathfinderLine", "false").equals("true");
		pathfinderRectangles = options.getProperty("pathfinderRectangles", "false").equals("true");
		enableSpaceHearth = options.getProperty("enableSpaceHearth", "false").equals("true");
		enableLiftClick = options.getProperty("enableLiftClick", "false").equals("true");
		// Ctrl Lift and the pathfinder use the same click, whoever has one of them on keeps it
		ctrlFirstOption = options.getProperty("ctrlFirstOption", "true").equals("true") && !enableLiftClick && !pathfinder;
		repeatOption = options.getProperty("repeatOption", "true").equals("true");
		landMemo = options.getProperty("landMemo", "false").equals("true");
		mapWalk = options.getProperty("mapWalk", "true").equals("true");
		Set<String> hiddenIcons = new LinkedHashSet<String>();
		for (String k : options.getProperty("hiddenMapIcons", "").split(","))
			if (k.trim().length() > 0)
				hiddenIcons.add(k.trim());
		hiddenMapIcons = hiddenIcons;
		autoDropLeeches = options.getProperty("autoDropLeeches", "true").equals("true");
		autoStore = options.getProperty("autoStore", "true").equals("true");
		autoFill = options.getProperty("autoFill", "true").equals("true");
		autoMenu = options.getProperty("autoMenu", "false").equals("true");
		autoOptions = options.getProperty("autoOptions", "");
		showDamage = options.getProperty("showDamage", "true").equals("true");
		critterAuras = options.getProperty("critterAuras", "true").equals("true");
		clickAuras = options.getProperty("clickAuras", "true").equals("true");
		tileAA = options.getProperty("tileAA", "false").equals("true");
		drawIcons = options.getProperty("drawIcons", "true").equals("true");
		flaskMeters = options.getProperty("flaskMeters", "false").equals("true");
		hideTressp = options.getProperty("hideTressp", "false").equals("true");
		hideTheft = options.getProperty("hideTheft", "false").equals("true");
		hideAsslt = options.getProperty("hideAsslt", "false").equals("true");
		hideBatt = options.getProperty("hideBatt", "false").equals("true");
		hideVand = options.getProperty("hideVand", "false").equals("true");
		hideMurd = options.getProperty("hideMurd", "false").equals("true");
		customTheme = !options.getProperty("customtheme", options.getProperty("solaristheme", "true")).equals("false");
		oldBars = options.getProperty("oldbars", "false").equals("true");
		show_minimap_profits = options.getProperty("show_minimap_profits",
				"true").equals("true");
		toggleCA = options.getProperty("toggleCA", "false").equals("true");
		toggleTR = options.getProperty("toggleTR", "false").equals("true");
		toggleCL = options.getProperty("toggleCL", "false").equals("true");
		show_gob_health = options.getProperty("show_gob_health", "false")
				.equals("true");
		show_minimap_players = options.getProperty("show_minimap_players",
				"true").equals("true");
		show_minimap_radius = options.getProperty("show_minimap_radius",
				"false").equals("true");
		minimap_fog = options.getProperty("minimap_fog", "false").equals("true");
		sfxVol = Integer.parseInt(options.getProperty("sfx_vol", "10"));
		musicVol = Integer.parseInt(options.getProperty("music_vol", "10"));
		try { alertVol = Integer.parseInt(options.getProperty("alert_vol", "50").trim()); }   // (the user's default, 2026-12-29)
		catch (NumberFormatException e) { alertVol = 50; }
		alertVol = Math.max(0, Math.min(100, alertVol));
		try { splashVol = Utils.clip(Integer.parseInt(options.getProperty("splash_vol", "100").trim()), 0, 100); }
		catch (NumberFormatException e) { splashVol = 100; }
		showCropStages = options.getProperty("crop_stages", "false").equals("true");
		showTreeStages = options.getProperty("tree_stages", "true").equals("true");
		Resource.checkhide();
		timestamp = options.getProperty("timestamp", "false").equals("true");
		fps = fpsLimit("fps_limit", fps);
		bgfps = fpsLimit("fps_limit_bg", bgfps);
		vsync = !options.getProperty("vsync", "true").equals("false");
		holdToWalk = options.getProperty("holdToWalk", "false").equals("true");
		altDrop = options.getProperty("altDrop", "false").equals("true");
		altWalk = options.getProperty("altWalk", "true").equals("true") && !altDrop;
		reverseShiftScroll = options.getProperty("reverseShiftScroll", "false").equals("true");
		try {
			holdWalkInterval = Utils.clip(Integer.parseInt(options.getProperty("holdWalkInterval", "").trim()), HOLD_WALK_STEP, MAX_HOLD_WALK);
		} catch (NumberFormatException e) {
			// the default
		}
		try {
			autoStoreDelay = Utils.clip(Integer.parseInt(options.getProperty("autoStoreDelay", "").trim()), STORE_DELAY_STEP, MAX_STORE_DELAY);
		} catch (NumberFormatException e) {
			// the default
		}
	}

	private static int fpsLimit(String key, int def) {
		String v = options.getProperty(key, "").trim();
		if (v.equalsIgnoreCase("none"))
			return 0;
		try {
			return Utils.clip(Integer.parseInt(v), MIN_FPS, MAX_FPS);
		} catch (NumberFormatException e) {
			return def;
		}
	}

	public static synchronized void setWindowOpt(String key, String value) {
		synchronized (window_props) {
			String prev_val = window_props.getProperty(key);
			if ((prev_val != null) && prev_val.equals(value))
				return;
			window_props.setProperty(key, value);
		}
		saveWindowOpt();
	}

	public static synchronized void setWindowOpt(String key, Boolean value) {
		setWindowOpt(key, value ? "true" : "false");
	}

	public static void saveWindowOpt() {
		synchronized (window_props) {
			try {
				window_props.store(new FileOutputStream(ClientFiles.data("windows.conf")),
						"Window config options");
			} catch (IOException e) {
				System.out.println(e);
			}
		}
	}

	public static void addhide(String str) {
		hideObjectList.add(str);
		Resource.checkhide();
	}

	public static void remhide(String str) {
		hideObjectList.remove(str);
		Resource.checkhide();
	}

	public static void saveOptions() {
		String scolor = hideColor.getRed()+","+hideColor.getGreen()+","+hideColor.getBlue()+","+hideColor.getAlpha();
		String ucolor = uiColor.getRed()+","+uiColor.getGreen()+","+uiColor.getBlue()+","+uiColor.getAlpha();

		options.setProperty("hcolor", scolor);
		options.setProperty("uicolor", ucolor);
		options.setProperty("timestamp", (timestamp) ? "true" : "false");
		options.setProperty("zoom", zoom ? "true" : "false");
		options.setProperty("smoothZoom", smoothZoom ? "true" : "false");
		options.setProperty("noborders", noborders ? "true" : "false");
		options.setProperty("camera_edge", String.valueOf(cameraEdge));
		options.setProperty("new_chat", new_chat ? "true" : "false");
		options.setProperty("use_smileys", use_smileys ? "true" : "false");
		options.setProperty("chat_font_size", String.valueOf(chatFontSize));
		options.setProperty("sfx_vol", String.valueOf(sfxVol));
		options.setProperty("splash_vol", String.valueOf(splashVol));
		options.setProperty("music_vol", String.valueOf(musicVol));
		options.setProperty("music_on", isMusicOn ? "true" : "false");
		options.setProperty("sound_on", isSoundOn ? "true" : "false");
		options.setProperty("alert_vol", String.valueOf(alertVol));
		options.setProperty("alert_on", isAlertOn ? "true" : "false");
		options.setProperty("house_music", houseMusic ? "true" : "false");
		options.setProperty("fishing_music", fishingMusic ? "true" : "false");
		options.setProperty("cave_music", caveMusic ? "true" : "false");
		options.setProperty("outdoor_ambience", outdoorAmbience ? "true" : "false");
		options.setProperty("sway_trees", swayTrees ? "true" : "false");
		options.setProperty("fullscreen", fullscreenOpt ? "true" : "false");
		options.setProperty("panel_theme", panelTheme ? "true" : "false");
		options.setProperty("water_shimmer", waterShimmer ? "true" : "false");
		options.setProperty("show_rain", showRain ? "true" : "false");
		options.setProperty("tile_effects", tileEffects ? "true" : "false");
		options.setProperty("light_mood", lightMood ? "true" : "false");
		options.setProperty("outdoor_music", outdoorMusic ? "true" : "false");
		options.setProperty("ambience_vol", String.valueOf(ambVol));
		options.setProperty("login_music_vol", String.valueOf(loginMusicVol));
		options.setProperty("show_direction", showDirection ? "true" : "false");
		options.setProperty("showNames", showNames ? "true" : "false");
		options.setProperty("showOtherNames", showOtherNames ? "true" : "false");
		options.setProperty("showBeast", showBeast ? "true" : "false");
		options.setProperty("showRadius", showRadius ? "true" : "false");
		options.setProperty("showHidden", showHidden ? "true" : "false");
		options.setProperty("hide_objects_on", hide ? "true" : "false");
		options.setProperty("simple_plants", simple_plants ? "true" : "false");
		options.setProperty("objMouseHLight", objectHighlighting ? "true" : "false");
		options.setProperty("onlineNotifier", onlineNotifier ? "true" : "false");
		options.setProperty("showDayTime", showDayTime ? "true" : "false");
		options.setProperty("objectBlink", objectBlink ? "true" : "false");
		options.setProperty("window_animations", windowAnims ? "true" : "false");
		options.setProperty("auto_drink_at", String.valueOf(autoDrinkAt));
		options.setProperty("toggleCA", toggleCA ? "true" : "false");
		options.setProperty("toggleTR", toggleTR ? "true" : "false");
		options.setProperty("toggleCL", toggleCL ? "true" : "false");
		options.setProperty("tileAA", tileAA ? "true" : "false");
		options.setProperty("drawIcons", drawIcons ? "true" : "false");
		options.remove("fpsCap");   // (the old frame rate choice: gone, the user 2026-11-29)
		options.setProperty("sshot_compress", sshot_compress ? "true" : "false");
		options.setProperty("sshot_noui", sshot_noui ? "true" : "false");
		options.setProperty("sshot_nonames", sshot_nonames ? "true" : "false");
		options.setProperty("newclaim", newclaim ? "true" : "false");
		options.setProperty("showq", showq ? "true" : "false");
		options.setProperty("studyHistory", studyHistory ? "true" : "false");
		options.setProperty("showpath", showpath ? "true" : "false");
		options.setProperty("showFlavors", showFlavors ? "true" : "false");
		options.setProperty("showpathAll", showpathAll ? "true" : "false");
		options.setProperty("pathfinder", pathfinder ? "true" : "false");
		options.setProperty("pathfinderLine", pathfinderLine ? "true" : "false");
		options.setProperty("pathfinderRectangles", pathfinderRectangles ? "true" : "false");
		options.setProperty("enableSpaceHearth", enableSpaceHearth ? "true" : "false");
		options.setProperty("enableLiftClick", enableLiftClick ? "true" : "false");
		options.setProperty("ctrlFirstOption", ctrlFirstOption ? "true" : "false");
		options.setProperty("repeatOption", repeatOption ? "true" : "false");
		options.setProperty("landMemo", landMemo ? "true" : "false");
		options.setProperty("mapWalk", mapWalk ? "true" : "false");
		StringBuilder hiddenIcons = new StringBuilder();
		for (String k : hiddenMapIcons)
			hiddenIcons.append(hiddenIcons.length() > 0 ? "," : "").append(k);
		options.setProperty("hiddenMapIcons", hiddenIcons.toString());
		options.setProperty("autoDrink", autoDrink ? "true" : "false");
		options.setProperty("autoDropLeeches", autoDropLeeches ? "true" : "false");
		options.setProperty("autoStore", autoStore ? "true" : "false");
		options.setProperty("autoStoreDelay", String.valueOf(autoStoreDelay));
		options.setProperty("autoFill", autoFill ? "true" : "false");
		options.setProperty("autoMenu", autoMenu ? "true" : "false");
		options.setProperty("autoOptions", autoOptions);
		options.setProperty("showDamage", showDamage ? "true" : "false");
		options.setProperty("critterAuras", critterAuras ? "true" : "false");
		options.setProperty("clickAuras", clickAuras ? "true" : "false");
		options.setProperty("flaskMeters", flaskMeters ? "true":"false");
		options.setProperty("hideTressp", hideTressp ? "true" : "false");
		options.setProperty("hideTheft", hideTheft ? "true" : "false");
		options.setProperty("hideAsslt", hideAsslt ? "true" : "false");
		options.setProperty("hideBatt", hideBatt ? "true" : "false");
		options.setProperty("hideVand", hideVand ? "true" : "false");
		options.setProperty("hideMurd", hideMurd ? "true" : "false");
		options.setProperty("customtheme", customTheme ? "true" : "false");
		options.setProperty("oldbars", oldBars ? "true" : "false");
		options.setProperty("crop_stages", showCropStages ? "true" : "false");
		options.setProperty("tree_stages", showTreeStages ? "true" : "false");
		options.remove("solaristheme");
		options.setProperty("show_minimap_profits", show_minimap_profits ? "true" : "false");
		options.setProperty("show_gob_health", show_gob_health ? "true" : "false");
		options.setProperty("show_minimap_players", show_minimap_players ? "true" : "false");
		options.setProperty("show_minimap_radius", show_minimap_radius ? "true" : "false");
		options.setProperty("minimap_fog", minimap_fog ? "true" : "false");
		options.setProperty("fps_limit", fps == 0 ? "none" : String.valueOf(fps));
		options.setProperty("fps_limit_bg", bgfps == 0 ? "none" : String.valueOf(bgfps));
		options.setProperty("vsync", vsync ? "true" : "false");
		options.setProperty("holdToWalk", holdToWalk ? "true" : "false");
		options.setProperty("altWalk", altWalk ? "true" : "false");
		options.setProperty("altDrop", altDrop ? "true" : "false");
		options.setProperty("holdWalkInterval", String.valueOf(holdWalkInterval));
		options.setProperty("reverseShiftScroll", reverseShiftScroll ? "true" : "false");

		SettingsFile.save();                           // settings.ini (with the hidden objects and highlight colours)
	}
}
