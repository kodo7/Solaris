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

import java.awt.Color;
import java.awt.font.TextAttribute;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OptWnd extends Window {
    public static final RichText.Foundry foundry = new RichText.Foundry(TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 10);
	public static final RichText.Foundry foundry11 = new RichText.Foundry(TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 11);
	public static final RichText.Foundry foundry12 = new RichText.Foundry(TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 12);
	public static final RichText.Foundry foundry13 = new RichText.Foundry(TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 13);
	public static final RichText.Foundry foundry14 = new RichText.Foundry(TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 14);
    private Tabs body;
    private String curcam;
    private Map<String, CamInfo> caminfomap = new HashMap<String, CamInfo>();
    private Map<String, String> camname2type = new HashMap<String, String>();
    private Map<String, String[]> camargs = new HashMap<String, String[]>();
    private Comparator<String> camcomp = new Comparator<String>() {
	public int compare(String a, String b) {
	    if(a.startsWith("The ")) a = a.substring(4);
	    if(b.startsWith("The ")) b = b.substring(4);
	    return (a.compareTo(b));
	}
    };

    private static class CamInfo {
	String name, desc;
	Tabs.Tab args;

	public CamInfo(String name, String desc, Tabs.Tab args) {
	    this.name = name;
	    this.desc = desc;
	    this.args = args;
	}
    }

    /** A key's name in the Keys tab: light blue, so it stands apart from what it does. */
    /** One of Loontick's four toolbars by its window name (toolbar1 .. toolbar4), or null. */
    static ToolbarWnd toolbar(MenuGrid mg, String name) {
	if (mg == null) return null;
	if (name.equals("toolbar1")) return mg.digitbar;
	if (name.equals("toolbar2")) return mg.functionbar;
	if (name.equals("toolbar3")) return mg.numpadbar;
	if (name.equals("toolbar4")) return mg.qwertypadbar;
	return null;
    }

    static Label keyLabel(Coord c, Widget parent, String text) {
	Label l = new Label(c, parent, text);
	l.col = new Color(150, 200, 255);
	l.settext(text);
	return l;
    }

    /** A small heading over a group of settings (the user, 2026-11-29): gold, like the camera tips. */
    static Label heading(Coord c, Widget parent, String text) {
	Label l = new Label(c, parent, text);
	l.col = new Color(225, 200, 100);
	l.settext(text);
	return l;
    }

    /** Settings in a column, each group under a heading (the user, 2026-11-29: a group's first box 10 below
     *  its heading, boxes 25 apart, the next heading 45 below the last box). */
    static class Col {
	final Widget tab;
	final int x;
	int y, next;
	boolean started = false;
	Col(Widget tab, int x, int y) { this.tab = tab; this.x = x; this.y = y; }

	Col head(String text) {
	    if (started) y = next - 25 + 45;
	    started = true;
	    heading(new Coord(x, y), tab, text);
	    next = y + 10;
	    return (this);
	}

	/** A box for one of Config's true/false settings, by its field's name (saved when it changes). */
	Col box(String label, String field) {
	    final java.lang.reflect.Field f;
	    try {
		f = Config.class.getField(field);
	    } catch (NoSuchFieldException e) {
		throw (new RuntimeException("no setting " + field));
	    }
	    CheckBox b = new CheckBox(new Coord(x, next), tab, label) {
		public void changed(boolean v) {
		    try {
			f.setBoolean(null, v);
		    } catch (IllegalAccessException e) {
		    }
		    Config.saveOptions();
		}
	    };
	    try {
		b.a = f.getBoolean(null);
	    } catch (IllegalAccessException e) {
	    }
	    next += 25;
	    return (this);
	}

	/** The y of a row of something else (25 tall), then past it. */
	int row() { int r = next; next += 25; return (r); }
    }

    public OptWnd(Coord c, Widget parent) {
	super(c, new Coord(540, 560), parent, "Options");
	panel = true;				// (the chat panel's look: the user, 2026-12-29)

	body = new Tabs(Coord.z, new Coord(540, 560), this) {
	    public void changed(Tab from, Tab to) {
		Utils.setpref("optwndtab", to.btn.text.text);
		from.btn.c.y = 0;
		to.btn.c.y = 0;
		}};
	Widget tab;

	/*
	 * The tabs (the user, 2026-12-29: "very neat and organized, it should make sense where each
	 * setting is"): General, Video, Camera, Audio, Interface, World, Hide, Alerts, Controls. Every
	 * setting keeps its settings.ini key; only where it shows changed.
	 */

	{ /* GENERAL TAB: logging in, names; Log out and Quit */
	    tab = body.new Tab(new Coord(0, 0), 58, "General");
	    new Col(tab, 10, 30)
		.head("Login")
		.box("Criminal Acts On At Login", "toggleCA")
		.box("Tracking On At Login", "toggleTR")
		.head("Names")
		.box("Display Hearthling Names", "showNames")
		.box("Always Display Kin Names", "showOtherNames")
		.box("Kin Online/Offline Notifications", "onlineNotifier");
	    Col water = new Col(tab, 270, 30)		// (the user, 2026-12-30: a key for it is in Controls, "Drink Water")
		.head("Water")
		.box("Auto Drink Water", "autoDrink");
	    int wr = water.row();
	    // (lined up as a box's label is: beside where its box would be, as low in the row: the user, 2026-12-30, "needs cleaned up")
	    Label at = new Label(new Coord(270 + CheckBox.box.sz().x, wr), tab, "Start drinking at");
	    at.c.y = wr + CheckBox.box.sz().y - at.sz.y;
	    int ex = at.c.x + at.sz.x + 8;
	    new TextEntry(new Coord(ex, at.c.y - 2), new Coord(30, 18), tab, String.valueOf(Config.autoDrinkAt)) {
		{ live = true; }
		public void wdgmsg(String msg, Object... args) {
		    if ((msg.equals("typed") || msg.equals("activate")) && args.length > 0) {
			try {
			    int v = Integer.parseInt(String.valueOf(args[0]).trim());
			    if (v >= 1 && v <= 99) { Config.autoDrinkAt = v; Config.saveOptions(); }
			} catch (NumberFormatException e) {
			}
			return;
		    }
		    super.wdgmsg(msg, args);
		}
	    };
	    new Label(new Coord(ex + 36, at.c.y), tab, "% stamina");
	    new Button(new Coord(130, 525), 125, tab, "Log out") {
		public void click() {
		    ui.sess.close();
		}};
	    new Button(new Coord(285, 525), 125, tab, "Quit") {
		public void click() {
		    HackThread.tg().interrupt();
		}};
	}

	{ /* VIDEO TAB: the screen, and what costs drawing */
	    tab = body.new Tab(new Coord(64, 0), 50, "Video");
	    new Col(tab, 10, 30)
		.head("Display")
		.box("Fullscreen (Restart Required)", "fullscreenOpt")
		.head("Graphics")
		.box("Tile Blending", "tileAA")
		.box("Show Flavor Objects (Restart Req.)", "showFlavors")
		.box("Window Animations", "windowAnims")
		.box("Swaying Trees, Plants & Leaves", "swayTrees")	// (MapView.sway; the user, 2026-12-28)
		.box("Water Shimmer", "waterShimmer")
		.box("Rain", "showRain")
		.box("Tile Effects (Mining Dust)", "tileEffects")	// (MineDust; the user, 2026-12-31)
		.box("Lighting Mood (Day Colours, Firelight)", "lightMood");	// (LightMood; the user, 2026-12-29)			// (the server's weather: Rain; the user, 2026-12-29)		// (Water; the user, 2026-12-28)
	}

	{ /* CAMERA TAB */
	    curcam = Utils.getpref("defcam", "fixed");
	    tab = body.new Tab(new Coord(120, 0), 58, "Camera");

	    final RichTextBox caminfo = new RichTextBox(new Coord(180, 70), new Coord(210, 180), tab, "", foundry);
	    caminfo.bg = new java.awt.Color(0, 0, 0, 64);
	    String dragcam = "\n\n$col[225,200,100,255]{You can drag and recenter with the middle mouse button.}";
	    String fscam = "\n\n$col[225,200,100,255]{Should be used in full-screen mode.}";
	    addinfo("orig",       "The Original",  "The camera centers where you left-click.", null);
	    addinfo("predict",    "The Predictor", "The camera tries to predict where your character is heading - à la Super Mario World - and moves ahead of your character. Works unlike a charm." + dragcam, null);
	    addinfo("border",     "Freestyle",     "You can move around freely within the larger area of the window; the camera only moves along to ensure the character does not reach the edge of the window. Boom chakalak!" + dragcam, null);
	    addinfo("fixed",      "The Fixator",   "The camera is fixed, relative to your character." + dragcam, null);
	    addinfo("kingsquest", "King's Quest",  "The camera is static until your character comes close enough to the edge of the screen, at which point the camera snaps around the edge.", null);
	    addinfo("cake",       "Pan-O-Rama",    "The camera centers at the point between your character and the mouse cursor. It's pantastic!", null);

	    final Tabs cambox = new Tabs(new Coord(100, 60), new Coord(300, 200), tab);
	    Tabs.Tab ctab;
	    ctab = cambox.new Tab();
	    new Label(new Coord(45, 10), ctab, "Fast");
	    new Label(new Coord(45, 180), ctab, "Slow");
	    new Scrollbar(new Coord(60, 20), 160, ctab, 0, 20) {
		{
		    val = Integer.parseInt(Utils.getpref("clicktgtarg1", "10"));
		    setcamargs("clicktgt", calcarg());
		}
		public boolean mouseup(Coord c, int button) {
		    if (super.mouseup(c, button)) {
			setcamargs(curcam, calcarg());
			setcamera(curcam);
			Utils.setpref("clicktgtarg1", String.valueOf(val));
			return (true);
		    }
		    return (false);
		}
		private String calcarg() {
		    return (String.valueOf(Math.cbrt(Math.cbrt(val / 24.0))));
		}};
	    addinfo("clicktgt", "The Target Seeker", "The camera recenters smoothly where you left-click." + dragcam, ctab);
	    /* fixedcake arg */
	    ctab = cambox.new Tab();
	    new Label(new Coord(45, 10), ctab, "Fast");
	    new Label(new Coord(45, 180), ctab, "Slow");
	    new Scrollbar(new Coord(60, 20), 160, ctab, 0, 20) {
		{
			val = Integer.parseInt(Utils.getpref("fixedcakearg1", "10"));
		    setcamargs("fixedcake", calcarg());
		}
		public boolean mouseup(Coord c, int button) {
		    if (super.mouseup(c, button)) {
			setcamargs(curcam, calcarg());
			setcamera(curcam);
			Utils.setpref("fixedcakearg1", String.valueOf(val));
			return (true);
		    }
		    return (false);
		}
		private String calcarg() {
		    return (String.valueOf(Math.pow(1 - (val / 20.0), 2)));
		}};
	    addinfo("fixedcake", "The Borderizer", "The camera is fixed, relative to your character unless you touch one of the screen's edges with the mouse, in which case the camera peeks in that direction." + dragcam + fscam, ctab);

	    final RadioGroup cameras = new RadioGroup(tab) {
		public void changed(int btn, String lbl) {
		    if (camname2type.containsKey(lbl))
				lbl = camname2type.get(lbl);
		    if (!lbl.equals(curcam)) {
				if (camargs.containsKey(lbl))
					setcamargs(lbl, camargs.get(lbl));
				setcamera(lbl);
		    }
		    CamInfo inf = caminfomap.get(lbl);
		    if (inf == null) {
			cambox.showtab(null);
			caminfo.settext("");
		    } else {
			cambox.showtab(inf.args);
			    caminfo.settext(String.format("$size[12]{%s}\n\n$col[200,175,150,255]{%s}", inf.name, inf.desc));
		    }
		    }};
	    List<String> clist = new ArrayList<String>();
	    for (String camtype : MapView.camtypes.keySet())
			clist.add(caminfomap.containsKey(camtype) ? caminfomap.get(camtype).name : camtype);
		Collections.sort(clist, camcomp);
	    	int y = 25;
	    	for (String camname : clist)
				cameras.add(camname, new Coord(10, y += 25));
			cameras.check(caminfomap.containsKey(curcam) ? caminfomap.get(curcam).name : curcam);
	    (new CheckBox(new Coord(10, 270), tab, "Allow Zooming With Mouse Wheel") {
		public void changed(boolean val) {
		    Config.zoom = val;
		    Config.saveOptions();
		}
	    }).a = Config.zoom;
	    (new CheckBox(new Coord(10, 300), tab, "Disable Camera Borders") {

		public void changed(boolean val) {
		    Config.noborders = val;
		    Config.saveOptions();
		}
	    }).a = Config.noborders;

		new Label(new Coord(10, 360), tab, "WARNING: Disabling camera borders can cause issues when entering a house or cave.");
		new Label(new Coord(10, 380), tab, "Check and uncheck this option if you need to fix this issue.");

	}

		{ /* AUDIO TAB */
			tab = body.new Tab(new Coord(184, 0), 50, "Audio");

			// Three columns (the user, 2026-11-29): Music | Sound | Alerts, each a volume and an on/off box;
			// under Music, which of the server's tunes play.
			new Label(new Coord(150, 40), tab, "Sound");
			new Frame(new Coord(10, 65), new Coord(20, 206), tab);
			new Label(new Coord(10, 40), tab, "Music");
			new Frame(new Coord(150, 65), new Coord(20, 206), tab);
			new Label(new Coord(290, 40), tab, "Alerts");
			new Frame(new Coord(290, 65), new Coord(20, 206), tab);
			new Label(new Coord(400, 40), tab, "Ambience");		// (outdoors: wind and birds; the user, 2026-12-28)
			new Frame(new Coord(400, 65), new Coord(20, 206), tab);
			final Label ambvol = new Label(new Coord(425, 69 + (int)((100 - Config.ambVol) * 1.86)),  tab, Config.ambVol + " %");
			(new Scrollbar(new Coord(415, 70), 196, tab, 0, 100) {{ val = 100 - Config.ambVol; }
				public void changed() {
					Config.ambVol = 100 - val;
					ambvol.c.y = 69 + (int) (val * 1.86);
					ambvol.settext(String.valueOf(100 - val) + " %");
					Config.saveOptions();
				}
				public boolean mousewheel(Coord c, int amount) {
					val = Utils.clip(val + amount, min, max);
					changed();
					return (true);
				}
			}).changed();
			final Label sfxvol = new Label(new Coord(175, 69 + (int)((100 - Config.sfxVol) * 1.86)),  tab, Config.sfxVol + " %");
			final Label musicvol = new Label(new Coord(35, 69 + (int)((100 - Config.musicVol) * 1.86)),  tab, Config.musicVol + " %");
			final Label alertvol = new Label(new Coord(315, 69 + (int)((100 - Config.alertVol) * 1.86)),  tab, Config.alertVol + " %");
			(new Scrollbar(new Coord(165, 70), 196, tab, 0, 100) {{ val = 100 - Config.sfxVol; }
				public void changed() {
					Config.sfxVol = 100 - val;
					sfxvol.c.y = 69 + (int) (val * 1.86);
					sfxvol.settext(String.valueOf(100 - val) + " %");
					Config.saveOptions();
				}
				public boolean mousewheel(Coord c, int amount) {
					val = Utils.clip(val + amount, min, max);
					changed();
					return (true);
				}
			}).changed();
			(new Scrollbar(new Coord(25, 70), 196, tab, 0, 100) {{ val = 100 - Config.musicVol; }
				public void changed() {
					Config.musicVol = 100 - val;
					Music.setVolume(Config.getMusicVolume());
					musicvol.c.y = 69 + (int) (val * 1.86);
					musicvol.settext(String.valueOf(100 - val) + " %");
					Config.saveOptions();
				}
				public boolean mousewheel(Coord c, int amount) {
					val = Utils.clip(val + amount, min, max);
					changed();
					return (true);
				}
			}).changed();
			(new Scrollbar(new Coord(305, 70), 196, tab, 0, 100) {{ val = 100 - Config.alertVol; }
				public void changed() {
					Config.alertVol = 100 - val;
					alertvol.c.y = 69 + (int) (val * 1.86);
					alertvol.settext(String.valueOf(100 - val) + " %");
					Config.saveOptions();
				}
				public boolean mousewheel(Coord c, int amount) {
					val = Utils.clip(val + amount, min, max);
					changed();
					return (true);
				}
			}).changed();
			(new CheckBox(new Coord(150, 270), tab, "Sound On") {
				public void changed(boolean val) {
					Config.isSoundOn = val;
					Config.saveOptions();
				}}).a = Config.isSoundOn;

			(new CheckBox(new Coord(10, 270), tab, "Music On") {
				public void changed(boolean val) {
					Config.isMusicOn = val;
					Music.setVolume(Config.getMusicVolume());
					Config.saveOptions();
				}}).a = Config.isMusicOn;

			(new CheckBox(new Coord(290, 270), tab, "Alerts On") {
				public void changed(boolean val) {
					Config.isAlertOn = val;
					Config.saveOptions();
				}}).a = Config.isAlertOn;

			(new CheckBox(new Coord(10, 300), tab, "House Music") {
				public void changed(boolean val) {
					Config.houseMusic = val;
					Config.saveOptions();
					Session.stopUnwantedMusic();
				}}).a = Config.houseMusic;
			(new CheckBox(new Coord(10, 330), tab, "Fishing Music") {
				public void changed(boolean val) {
					Config.fishingMusic = val;
					Config.saveOptions();
					Session.stopUnwantedMusic();
				}}).a = Config.fishingMusic;
			(new CheckBox(new Coord(10, 360), tab, "Cave Music") {
				public void changed(boolean val) {
					Config.caveMusic = val;
					Config.saveOptions();
					Session.stopUnwantedMusic();
				}}).a = Config.caveMusic;
			(new CheckBox(new Coord(150, 300), tab, "Outdoor Ambience") {	// (wind and birds above ground: Ambience)
				public void changed(boolean val) {
					Config.outdoorAmbience = val;
					Config.saveOptions();
				}}).a = Config.outdoorAmbience;
			// The game's own songs (the user, 2026-12-29): on or off by themselves (not the house, fishing or
			// cave tunes), which one is playing (its credit), and Skip. At the Music volume; Music On too.
			new Label(new Coord(10, 410), tab, "Game Music");
			(new CheckBox(new Coord(10, 412), tab, "Game Music On") {	// (Config.outdoorMusic, settings outdoor_music)
				public void changed(boolean val) {
					Config.outdoorMusic = val;
					Config.saveOptions();
				}}).a = Config.outdoorMusic;
			new Label(new Coord(100, 459), tab, "") {	// (beside Skip)
				String was = null;
				public void draw(GOut g) {
					String t;
					if (!Config.outdoorMusic || !Config.isMusicOn) t = "Now Playing: off";
					else if (Ambience.nowPlaying != null) t = "Now Playing: " + Ambience.nowPlaying;
					else {
						long m = (Ambience.quietLeft / Ambience.RATE + 59) / 60;
						t = (m > 0) ? "Now Playing: nothing (next in about " + m + " min)" : "Now Playing: nothing";
					}
					if (!t.equals(was)) { was = t; settext(t); }
					super.draw(g);
				}
			};
			new Button(new Coord(10, 455), 80, tab, "Skip") {
				public void click() {
					Ambience.skip = true;
				}};
		}

	{ /* INTERFACE TAB: the theme, the chat, the toolbars */
	    tab = body.new Tab(new Coord(240, 0), 66, "Interface");
	    new Col(tab, 10, 30)
		.head("Theme")
		.box("Use Custom Theme", "customTheme")
		.box("Panel Look (Menus, Tooltips, Slots)", "panelTheme");	// (the theme group's boxes first, the Window Color under them)
			

		heading(new Coord(10, 110), tab, "Window Color");
		new Label(new Coord(15, 130), tab, "R");
		new Label(new Coord(40, 130), tab, "G");
		new Label(new Coord(65, 130), tab, "B");
		new Label(new Coord(90, 130), tab, "A");

		new Frame(new Coord(10, 150), new Coord(20, 160), tab);
		new Frame(new Coord(35, 150), new Coord(20, 160), tab);
		new Frame(new Coord(60, 150), new Coord(20, 160), tab);
		new Frame(new Coord(85, 150), new Coord(20, 160), tab);


		(new Scrollbar(new Coord(25, 155), 150, tab, 0, 255) {{ val = max - Config.uiColor.getRed(); }
			public void changed() {
				Config.uiColor = new Color(max - val, Config.uiColor.getGreen(),
						Config.uiColor.getBlue(), Config.uiColor.getAlpha());
				Config.saveOptions();
			}
			public boolean mousewheel(Coord c, int amount) {
				val = Utils.clip(val + amount, min, max);
				changed();
				return (true);
			}
		}).changed();
		(new Scrollbar(new Coord(50, 155), 150, tab, 0, 255) {{ val = max - Config.uiColor.getGreen(); }
			public void changed() {
				Config.uiColor = new Color(Config.uiColor.getRed(), max - val,
						Config.uiColor.getBlue(), Config.uiColor.getAlpha());
				Config.saveOptions();
			}
			public boolean mousewheel(Coord c, int amount) {
				val = Utils.clip(val + amount, min, max);
				changed();
				return (true);
			}
		}).changed();
		(new Scrollbar(new Coord(75, 155), 150, tab, 0, 255) {{ val = max - Config.uiColor.getBlue(); }
			public void changed() {
				Config.uiColor = new Color(Config.uiColor.getRed(), Config.uiColor.getGreen(),
						max - val, Config.uiColor.getAlpha());
				Config.saveOptions();
			}
			public boolean mousewheel(Coord c, int amount) {
				val = Utils.clip(val + amount, min, max);
				changed();
				return (true);
			}
		}).changed();

		(new Scrollbar(new Coord(100, 155), 150, tab, 0, 255) {{ val = max - Config.uiColor.getAlpha(); }
			public void changed() {
				Config.uiColor = new Color(Config.uiColor.getRed(), Config.uiColor.getGreen(),
						Config.uiColor.getBlue(), max - val);
				Config.saveOptions();
			}
			public boolean mousewheel(Coord c, int amount) {
				val = Utils.clip(val + amount, min, max);
				changed();
				return (true);
			}
		}).changed();

	
	    Col r = new Col(tab, 280, 30)
		.head("Chat")
		.box("Enable Emojis In Chat", "use_smileys")
		.box("Show Timestamp In Chat", "timestamp");
	    // Chat Text Size: every text in the chat panel scales with it (ChatPanel; the user, 2026-12-28)
	    int sy = r.row() + 18;
	    new Label(new Coord(284, sy), tab, "Chat Text Size:");
	    final Label chatsz = new Label(new Coord(418, sy), tab, String.valueOf(Config.chatFontSize));
	    new Button(new Coord(388, sy - 3), 24, tab, "-") {
		public void click() {
		    if(Config.chatFontSize > Config.CHAT_FONT_MIN) { Config.chatFontSize--; Config.saveOptions(); chatsz.settext(String.valueOf(Config.chatFontSize)); }
		}};
	    new Button(new Coord(440, sy - 3), 24, tab, "+") {
		public void click() {
		    if(Config.chatFontSize < Config.CHAT_FONT_MAX) { Config.chatFontSize++; Config.saveOptions(); chatsz.settext(String.valueOf(Config.chatFontSize)); }
		}};
	    // Loontick's four toolbars: shown or not (kept with the windows' places, as before)
	    r.head("Toolbars");
	    final MenuGrid mg = ui.menugrid;
	    String[][] bars = { { "toolbar1", "Show Digit Toolbar (1 to 0)" }, { "toolbar2", "Show Function Toolbar (F1 to F12)" },
		{ "toolbar3", "Show Numpad Toolbar" }, { "toolbar4", "Show Qwerty Toolbar (Q to P)" } };
	    for (final String[] b : bars) {
		(new CheckBox(new Coord(280, r.row()), tab, b[1]) {
		    public void changed(boolean val) {
			ToolbarWnd w = toolbar(mg, b[0]);
			if (w != null) w.visible = val;
			Config.setWindowOpt(b[0], val);
		    }
		}).a = toolbar(mg, b[0]) != null ? toolbar(mg, b[0]).visible : Config.window_props.getProperty(b[0], "true").equals("true");
	    }
	}

	{ /* WORLD TAB: what is shown in the world and on the map */
	    tab = body.new Tab(new Coord(312, 0), 50, "World");
	    new Col(tab, 10, 30)
		.head("Highlighting")
		.box("Highlight Objects (Mouse Hover)", "objectHighlighting")
		.box("Highlight Objects (Alt Key)", "objectBlink")
		.box("Optimize Claim Highlighting", "newclaim")
		.box("Draw Highlighted Herbs As Icons", "drawIcons")
		.head("Map")
		.box("Show Highlighted Objects On Map", "show_minimap_profits")
		.box("Show Vision Radius On Map", "show_minimap_radius")
		.head("Pathfinder")		// (Loontick's; ON/OFF is the Pathfinder menu button)
		.box("Draw Pathfinder Path", "pathfinderLine")
		.box("Draw Pathfinder Obstacle Boxes", "pathfinderRectangles");
	    new Col(tab, 280, 30)
		.head("Shown In The World")
		.box("Show All Mob Paths", "showpathAll")
		.box("Show Player Moving Path", "showpath")
		.box("Always Show Item Quality", "showq")
		.box("Show Object Health %", "show_gob_health")
		.box("Show Liquid Meters", "flaskMeters")
		.box("Show Dowsing Direction", "showDirection")
		.box("Show Day Time", "showDayTime")
		.box("Show Crop Stages", "showCropStages");
	}

	{ /* HIDE OBJECTS TAB */
	    tab = body.new Tab(new Coord(368, 0), 44, "Hide");

	    String[][] checkboxesList = { { "Walls", "gfx/arch/walls" },
		    { "Gates", "gfx/arch/gates" },
		    { "Houses", "gfx/arch/cabin" },	// (Log Cabin, Timber House, Sandstone House: the user, 2026-12-14)
		    { "Stone Mansions", "gfx/arch/inn" },
		    { "Plants", "gfx/terobjs/plants" },
		    { "Trees", "gfx/terobjs/trees" },
		    { "Stones", "gfx/terobjs/bumlings" },
		    { "Bushes", "gfx/tiles/wald" },
		    { "Thicket", "gfx/tiles/dwald" },
		    { "Ridges", "gfx/terobjs/ridges/grass/" }, 
		    { "Mountain Ridges", "gfx/terobjs/ridges/mountain/" } };
	    heading(new Coord(10, 30), tab, "Objects");
	    int y = 15;
	    for (final String[] checkbox : checkboxesList) {
		CheckBox chkbox = new CheckBox(new Coord(10, y += 25), tab,
			checkbox[0]) {

		    public void changed(boolean val) {
			if (val) {
			    Config.addhide(checkbox[1]);
			} else {
			    Config.remhide(checkbox[1]);
			}
			Config.saveOptions();
		    }
		};
		chkbox.a = Config.hideObjectList.contains(checkbox[1]);
	    }

	    heading(new Coord(200, 30), tab, "Scents");
	    (new CheckBox(new Coord(200, 40), tab, "Hide Trespass Scents") {
			public void changed(boolean val) {
			    Config.hideTressp = val;
			    Config.saveOptions();
			}}).a = Config.hideTressp;
	    (new CheckBox(new Coord(200, 65), tab, "Hide Theft Scents") {
			public void changed(boolean val) {
			    Config.hideTheft = val;
			    Config.saveOptions();
			}}).a = Config.hideTheft;
	    (new CheckBox(new Coord(200, 90), tab, "Hide Assault Scents") {
			public void changed(boolean val) {
			    Config.hideAsslt = val;
			    Config.saveOptions();
			}}).a = Config.hideAsslt;
	    (new CheckBox(new Coord(200, 115), tab, "Hide Vandalism Scents") {
			public void changed(boolean val) {
			    Config.hideVand = val;
			    Config.saveOptions();
			}}).a = Config.hideVand;
	    (new CheckBox(new Coord(200, 140), tab, "Hide Battery Scents") {
			public void changed(boolean val) {
			    Config.hideBatt = val;
			    Config.saveOptions();
			}}).a = Config.hideBatt;
	    (new CheckBox(new Coord(200, 165), tab, "Hide Murder Scents") {
			public void changed(boolean val) {
			    Config.hideMurd = val;
			    Config.saveOptions();
			}}).a = Config.hideMurd;
	
	    heading(new Coord(200, 215), tab, "Hidden Object Color");
		new Label(new Coord(205, 235), tab, "R");
	    new Label(new Coord(230, 235), tab, "G");
	    new Label(new Coord(255, 235), tab, "B");
	    new Label(new Coord(280, 235), tab, "A");

	    new Frame(new Coord(200, 255), new Coord(20, 160), tab);
	    new Frame(new Coord(225, 255), new Coord(20, 160), tab);
	    new Frame(new Coord(250, 255), new Coord(20, 160), tab);
	    new Frame(new Coord(275, 255), new Coord(20, 160), tab);

	    (new Scrollbar(new Coord(215, 260), 150, tab, 0, 255) {{ val = max - Config.hideColor.getRed(); }
	    	public void changed() {
	    		Config.hideColor = new Color(max - val, Config.hideColor.getGreen(),
	    				Config.hideColor.getBlue(), Config.hideColor.getAlpha());
	    		Config.saveOptions();
	    	}
	    	public boolean mousewheel(Coord c, int amount) {
	    		val = Utils.clip(val + amount, min, max);
	    		changed();
	    		return (true);
	    	}
	    }).changed();
	    (new Scrollbar(new Coord(240, 260), 150, tab, 0, 255) {{ val = max - Config.hideColor.getGreen(); }
	    	public void changed() {
	    		Config.hideColor = new Color(Config.hideColor.getRed(), max - val,
	    				Config.hideColor.getBlue(), Config.hideColor.getAlpha());
	    		Config.saveOptions();
	    	}
	    	public boolean mousewheel(Coord c, int amount) {
	    		val = Utils.clip(val + amount, min, max);
	    		changed();
	    		return (true);
	    	}
	    }).changed();
	    (new Scrollbar(new Coord(265, 260), 150, tab, 0, 255) {{ val = max - Config.hideColor.getBlue(); }
	    	public void changed() {
	    		Config.hideColor = new Color(Config.hideColor.getRed(), Config.hideColor.getGreen(),
	    				max - val, Config.hideColor.getAlpha());
	    		Config.saveOptions();
	    	}
	    	public boolean mousewheel(Coord c, int amount) {
	    		val = Utils.clip(val + amount, min, max);
	    		changed();
	    		return (true);
	    	}
	    }).changed();
	    (new Scrollbar(new Coord(290, 260), 150, tab, 0, 255) {{ val = max - Config.hideColor.getAlpha(); }
	    	public void changed() {
	    		Config.hideColor = new Color(Config.hideColor.getRed(), Config.hideColor.getGreen(),
	    				Config.hideColor.getBlue(), max - val);
	    		Config.saveOptions();
	    	}
	    	public boolean mousewheel(Coord c, int amount) {
	    		val = Utils.clip(val + amount, min, max);
	    		changed();
	    		return (true);
	    	}
	    }).changed();

	}

	{ /* ALERTS TAB (Alerts; was Client Info) */
			tab = body.new Tab(new Coord(418, 0), 50, "Alerts");

			new AlertList(new Coord(5, 35), new Coord(380, 22 * 21), tab);
			new Button(new Coord(5, 505), 160, tab, "Open alerts folder") {
				public void click() {
					Alerts.files();	// (makes the folder)
					new Thread(new Runnable() { public void run() {
						try {
							java.awt.Desktop.getDesktop().open(Alerts.DIR.getAbsoluteFile());
						} catch (Exception e) {
							System.out.println("[alerts] could not open " + Alerts.DIR.getAbsolutePath() + ": " + e);
						}
					}}, "Open alerts folder").start();
				}};
		}

	{ /* CONTROLS TAB: the keyboard shortcuts, each changeable (KeyBinds); the key options; the rest written out */
	    tab = body.new Tab(new Coord(474, 0), 62, "Controls");
	    heading(new Coord(10, 30), tab, "Key Binds");
	    new Label(new Coord(90, 30), tab, "Click a key, then press the new one. Esc cancels.");
	    int half = (KeyBinds.BINDS.size() + 1) / 2;
	    for (int i = 0; i < KeyBinds.BINDS.size(); i++) {
		KeyBinds.Bind b = KeyBinds.BINDS.get(i);
		int x = i < half ? 10 : 275, y = 50 + (i % half) * 21;
		new Label(new Coord(x, y + 3), tab, b.label);
		new KeyButton(new Coord(x + 150, y), tab, b);
	    }
	    new Button(new Coord(10, 50 + half * 21 + 6), 110, tab, "Reset Keys") {
		public void click() {
		    KeyBinds.reset();
		    for (Widget w = parent.child; w != null; w = w.next)
			if (w instanceof KeyButton) ((KeyButton) w).refresh();
		}};

	    new Col(tab, 10, 370)
		.head("Key Options")
		.box("Enable Space Hearthing", "enableSpaceHearth")
		.box("Enable Ctrl Lift", "enableLiftClick")
		.box("Disable Land Memorizing", "landMemo");
	    heading(new Coord(275, 370), tab, "Other Keys & Mouse");
	    String o = "$col[225,200,100,255]{Keys}\n"
		+ k("Space", "Fold the bottom panel") + k("Shift+Space", "Travel to your Hearth Fire") + k("Ctrl+Space", "Travel to your Village")
		+ k("Home", "Recenter the camera") + k(":", "Console command")
		+ "\n$col[200,175,150,255]{Space Hearthing: Space travels to your Hearth Fire, Shift+Space folds the panel. Ctrl Lift: Ctrl + right click an object to lift it. Land Memorizing off: Ctrl + right click on land is a plain right click.}\n"
		+ "\n$col[225,200,100,255]{Mouse}\n"
		+ k("Shift + left click ground", "Queue a walking point") + k("Ctrl+Shift + click", "Walk there, around things")
		+ k("Ctrl + pick a menu option", "Walk to it around things first") + k("Ctrl + click minimap", "Walk there (drag: move the map)")
		+ k("Middle mouse drag", "Move the camera (some cameras)") + k("Ctrl+Alt + left click object", "Bots ignore it")
		+ "\n$col[225,200,100,255]{Items}\n"
		+ k("Alt + click item", "Move all of that kind, best first") + k("Alt + right click item", "Move all of that kind, worst first")
		+ k("Ctrl+Alt + right click item", "Drop all of that kind")
		+ "\n$col[225,200,100,255]{Menus and Windows}\n"
		+ k("Letter keys", "Menu buttons (letter in tooltip)") + k("Esc", "Back one menu level")
		+ k("Toolbar keys", "Shown on each toolbar") + k("Enter / Ctrl+Enter", "Craft one / craft all");
	    RichTextBox ref = new RichTextBox(new Coord(275, 390), new Coord(245, 160), tab, o, foundry11);
	    ref.bg = new java.awt.Color(0, 0, 0, 64);
	}

	new Frame(new Coord(0, 0), new Coord(0, 0), this);
	String last = Utils.getpref("optwndtab", "");
	for (Tabs.Tab t : body.tabs) {
	    if (t.btn.text.text.equals(last))
			body.showtab(t);
	}
    }

    /** A line of the Controls tab's written-out keys: the key in blue, what it does. */
    private static String k(String key, String what) {
	return ("$col[150,200,255,255]{" + RichText.Parser.quote(key) + "}  " + RichText.Parser.quote(what) + "\n");
    }

    /** One shortcut's key (Controls tab): click it, then press the new key; Esc cancels. */
    static class KeyButton extends Button {
	final KeyBinds.Bind bind;
	boolean waiting = false;

	KeyButton(Coord c, Widget parent, KeyBinds.Bind bind) {
	    super(c, 100, parent, bind.keyText());
	    this.bind = bind;
	}

	void refresh() { change(bind.keyText()); }

	public void click() {
	    waiting = true;
	    change("Press a key...");
	    ui.grabkeys(this);
	}

	public boolean keydown(java.awt.event.KeyEvent ev) {
	    if (!waiting) return (super.keydown(ev));
	    int code = ev.getKeyCode();
	    if (code == java.awt.event.KeyEvent.VK_SHIFT || code == java.awt.event.KeyEvent.VK_CONTROL
		|| code == java.awt.event.KeyEvent.VK_ALT || code == java.awt.event.KeyEvent.VK_META
		|| code == java.awt.event.KeyEvent.VK_ALT_GRAPH || code == java.awt.event.KeyEvent.VK_UNDEFINED)
		return (true);			// (a modifier on its own: wait for the key)
	    waiting = false;
	    ui.grabkeys(null);
	    if (code != java.awt.event.KeyEvent.VK_ESCAPE)
		KeyBinds.set(bind, code, KeyBinds.mods(ev));
	    for (Widget w = parent.child; w != null; w = w.next)		// (another may have swapped to this one's old key)
		if (w instanceof KeyButton) ((KeyButton) w).refresh();
	    return (true);
	}

	public boolean type(char key, java.awt.event.KeyEvent ev) { return (waiting || super.type(key, ev)); }
    }

    private void setcamera(String camtype) {
	curcam = camtype;
	Utils.setpref("defcam", curcam);
	String[] args = camargs.get(curcam);
	if(args == null) args = new String[0];

	MapView mv = ui.mapview;
	if (mv != null) {
	    if     (curcam.equals("clicktgt"))   mv.cam = new MapView.OrigCam2(args);
	    else if(curcam.equals("fixedcake"))  mv.cam = new MapView.FixedCakeCam(args);
	    else {
		try {
		    mv.cam = MapView.camtypes.get(curcam).newInstance();
		} catch (InstantiationException e) {
		} catch(IllegalAccessException e) {}
	    }
	}
    }

    private void setcamargs(String camtype, String... args) {
	camargs.put(camtype, args);
	if (args.length > 0 && curcam.equals(camtype))
	    Utils.setprefb("camargs", Utils.serialize(args));
    }

    private void addinfo(String camtype, String title, String text, Tabs.Tab args) {
	caminfomap.put(camtype, new CamInfo(title, text, args));
	camname2type.put(title, camtype);
    }

    public void wdgmsg(Widget sender, String msg, Object... args) {
	if ((sender == cbtn) || (sender == fbtn))
	    super.wdgmsg(sender, msg, args);
    }

    public class Frame extends Widget {
	private IBox box;

	public Frame(Coord c, Coord sz, Widget parent) {
	    super(c, sz, parent);
	    box = new IBox("gfx/hud", "tl", "tr", "bl", "br", "extvl", "extvr", "extht", "exthb");
	}

	public void draw(GOut og) {
	    super.draw(og);
	    if (Window.panel(this)) {			// (a plain frame in the panel's colour: the user, 2026-12-29)
		if (sz.x > 0 && sz.y > 0) {
		    og.chcolor(0, 0, 0, 90);
		    og.frect(Coord.z, sz);
		    og.chcolor(ChatPanel.BORDER);
		    og.rect(Coord.z, sz.add(1, 1));
		    og.chcolor();
		}
		return;
	    }
	    GOut g = og.reclip(Coord.z, sz);
	    g.chcolor(150, 200, 125, 255);
	    box.draw(g, Coord.z, sz);
	}
    }
}
