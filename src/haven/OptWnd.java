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
    private KeyEditor keys;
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

    static Label heading(Coord c, Widget parent, String text) {
	Label l = new Label(c, parent, text);
	l.col = new Color(225, 200, 100);
	l.settext(text);
	return l;
    }

    /* A framerate limit. The step past the highest number is "None", which Config keeps as 0. */
    private static abstract class FpsSlider extends HSlider {
	private final Label shown;

	FpsSlider(Coord c, Widget parent, int fps) {
	    super(c, 300, parent, Config.MIN_FPS, Config.MAX_FPS + 1, (fps == 0) ? Config.MAX_FPS + 1 : fps);
	    shown = new Label(c.add(312, -2), parent, "");
	    label();
	}

	private void label() {
	    shown.settext((val > Config.MAX_FPS) ? "None" : val + " FPS");
	}

	public void changed() {
	    label();
	    keep((val > Config.MAX_FPS) ? 0 : val);
	    Config.saveOptions();
	}

	abstract void keep(int fps);
    }

    public OptWnd(Coord c, Widget parent) {
	super(c, new Coord(550, 540), parent, "Options");

	body = new Tabs(Coord.z, new Coord(470, 540), this) {
	    public void changed(Tab from, Tab to) {
		Utils.setpref("optwndtab", to.btn.text.text);
		from.btn.c.y = 0;
		to.btn.c.y = 0;
		}};
	Widget tab;

	{
	    tab = body.new Tab(new Coord(0, 0), 56, "General");

	    new Button(new Coord(250, 510), 125, tab, "Quit") {
		public void click() {
		    HackThread.tg().interrupt();
		}};
	    new Button(new Coord(50, 510), 125, tab, "Log out") {
		public void click() {
		    ui.sess.close();
		}};

	    heading(new Coord(10, 30), tab, "Chat");
	    new Label(new Coord(10, 43), tab, "Chat Text Size:");
	    final Label chatsz = new Label(new Coord(144, 43), tab, String.valueOf(Config.chatFontSize));
	    new Button(new Coord(114, 39), 24, tab, "-") {
		public void click() {
		    if (Config.chatFontSize > Config.CHAT_FONT_MIN) {
			Config.chatFontSize--;
			Config.saveOptions();
			chatsz.settext(String.valueOf(Config.chatFontSize));
		    }
		}};
	    new Button(new Coord(166, 39), 24, tab, "+") {
		public void click() {
		    if (Config.chatFontSize < Config.CHAT_FONT_MAX) {
			Config.chatFontSize++;
			Config.saveOptions();
			chatsz.settext(String.valueOf(Config.chatFontSize));
		    }
		}};
	    (new CheckBox(new Coord(10, 65), tab, "Enable Emojis In Chat") {
		public void changed(boolean val) {
		    Config.use_smileys = val;
		    Config.saveOptions();
		}
	    }).a = Config.use_smileys;
	    (new CheckBox(new Coord(10, 90), tab, "Show Timestamp In Chat") {
		public void changed(boolean val) {
		    Config.timestamp = val;
		    Config.saveOptions();
		}
	    }).a = Config.timestamp;

	    heading(new Coord(10, 135), tab, "Names");
	    (new CheckBox(new Coord(10, 145), tab, "Display Hearthling Names") {
		public void changed(boolean val) {
		    Config.showNames = val;
		    Config.saveOptions();
		}
	    }).a = Config.showNames;
	    (new CheckBox(new Coord(10, 170), tab, "Always Display Kin Names") {
		public void changed(boolean val) {
		    Config.showOtherNames = val;
		    Config.saveOptions();
		}
	    }).a = Config.showOtherNames;
	    (new CheckBox(new Coord(10, 195), tab, "Kin Online/Offline Notifications") {
		public void changed(boolean val) {
		    Config.onlineNotifier = val;
		    Config.saveOptions();
		}
	    }).a = Config.onlineNotifier;

	    heading(new Coord(10, 240), tab, "Login");
	    (new CheckBox(new Coord(10, 250), tab, "Criminal Acts On At Login") {
		public void changed(boolean val) {
		    Config.toggleCA = val;
		    Config.saveOptions();
		}
	    }).a = Config.toggleCA;
	    (new CheckBox(new Coord(10, 275), tab, "Tracking On At Login") {
		public void changed(boolean val) {
		    Config.toggleTR = val;
		    Config.saveOptions();
		}
	    }).a = Config.toggleTR;

	    heading(new Coord(10, 320), tab, "Performance");
	    (new CheckBox(new Coord(10, 330), tab, "Window Animations") {
		public void changed(boolean val) {
		    Config.windowAnims = val;
		    Config.saveOptions();
		}
	    }).a = Config.windowAnims;
	    (new CheckBox(new Coord(10, 355), tab, "Show Flavor Objects (Restart Req.)") {
		public void changed(boolean val) {
		    Config.showFlavors = val;
		    Config.saveOptions();
		}
	    }).a = Config.showFlavors;
	    (new CheckBox(new Coord(10, 380), tab, "Tile Blending") {
		public void changed(boolean val) {
		    Config.tileAA = val;
		    Config.saveOptions();
		}
	    }).a = Config.tileAA;

	    heading(new Coord(220, 30), tab, "Highlighting");
	    (new CheckBox(new Coord(220, 40), tab, "Highlight Objects (Mouse Hover)") {
		public void changed(boolean val) {
		    Config.objectHighlighting = val;
		    Config.saveOptions();
		}
	    }).a = Config.objectHighlighting;
	    (new CheckBox(new Coord(220, 65), tab, "Highlight Objects (Alt Key)") {
		public void changed(boolean val) {
		    Config.objectBlink = val;
		    Config.saveOptions();
		}
	    }).a = Config.objectBlink;
	    (new CheckBox(new Coord(220, 90), tab, "Optimize Claim Highlighting") {
		public void changed(boolean val) {
		    Config.newclaim = val;
		    Config.saveOptions();
		}
	    }).a = Config.newclaim;
	    (new CheckBox(new Coord(220, 115), tab, "Draw Highlighted Herbs As Icons") {
		public void changed(boolean val) {
		    Config.drawIcons = val;
		    Config.saveOptions();
		}
	    }).a = Config.drawIcons;

	    heading(new Coord(220, 160), tab, "Map");
	    (new CheckBox(new Coord(220, 170), tab, "Show Highlighted Objects On Map") {
		public void changed(boolean val) {
		    Config.show_minimap_profits = val;
		    Config.saveOptions();
		}
	    }).a = Config.show_minimap_profits;
	    (new CheckBox(new Coord(220, 195), tab, "Show Vision Radius On Map") {
		public void changed(boolean val) {
		    Config.show_minimap_radius = val;
		    Config.saveOptions();
		}
	    }).a = Config.show_minimap_radius;
	    (new CheckBox(new Coord(390, 195), tab, "Fog Of War") {	// (beside: no room below, above "World")
		{ tooltip = "Grays what your characters have not had in sight since the client started. Options > Keys can give its reset a key."; }
		public void draw(GOut g) {
		    a = Config.minimap_fog;	// (the map's button switches it too)
		    super.draw(g);
		}
		public void changed(boolean val) {
		    Config.minimap_fog = val;
		    Config.saveOptions();
		}
	    }).a = Config.minimap_fog;

	    heading(new Coord(220, 240), tab, "World");
	    (new CheckBox(new Coord(220, 250), tab, "Show All Mob Paths") {
		public void changed(boolean val) {
		    Config.showpathAll = val;
		    Config.saveOptions();
		}
	    }).a = Config.showpathAll;
	    (new CheckBox(new Coord(220, 275), tab, "Show Player Moving Path") {
		public void changed(boolean val) {
		    Config.showpath = val;
		    Config.saveOptions();
		}
	    }).a = Config.showpath;
	    (new CheckBox(new Coord(220, 300), tab, "Always Show Item Quality") {
		public void changed(boolean val) {
		    Config.showq = val;
		    Config.saveOptions();
		}
	    }).a = Config.showq;
	    (new CheckBox(new Coord(220, 325), tab, "Show Object Health %") {
		public void changed(boolean val) {
		    Config.show_gob_health = val;
		    Config.saveOptions();
		}
	    }).a = Config.show_gob_health;
	    (new CheckBox(new Coord(220, 350), tab, "Show Liquid Meters") {
		public void changed(boolean val) {
		    Config.flaskMeters = val;
		    Config.saveOptions();
		}
	    }).a = Config.flaskMeters;
	    (new CheckBox(new Coord(220, 375), tab, "Show Dowsing Direction") {
		public void changed(boolean val) {
		    Config.showDirection = val;
		    Config.saveOptions();
		}
	    }).a = Config.showDirection;
	    (new CheckBox(new Coord(220, 400), tab, "Show Day Time") {
		public void changed(boolean val) {
		    Config.showDayTime = val;
		    Config.saveOptions();
		}
	    }).a = Config.showDayTime;
	    (new CheckBox(new Coord(220, 425), tab, "Show Crop Stages") {
		public void changed(boolean val) {
		    Config.showCropStages = val;
		    Config.saveOptions();
		}
	    }).a = Config.showCropStages;
	    (new CheckBox(new Coord(390, 425), tab, "Show Tree Growth") {	// (beside: no room below)
		{ tooltip = "Each growing tree's stage at its base, e.g. 3/6. Fully grown trees have none. The game does not send a percentage."; }
		public void changed(boolean val) {
		    Config.showTreeStages = val;
		    Config.saveOptions();
		}
	    }).a = Config.showTreeStages;
	    (new CheckBox(new Coord(220, 450), tab, "Show Total Damage Over Heads") {
		public void changed(boolean val) {
		    Config.showDamage = val;
		    Config.saveOptions();
		}
	    }).a = Config.showDamage;
	    (new CheckBox(new Coord(220, 475), tab, "Show Study History") {
		public void changed(boolean val) {
		    Config.studyHistory = val;
		    Config.saveOptions();
		}
	    }).a = Config.studyHistory;

	    heading(new Coord(10, 425), tab, "Pathfinder");
	    (new CheckBox(new Coord(10, 435), tab, "Draw Pathfinder Path") {
		public void changed(boolean val) {
		    Config.pathfinderLine = val;
		    Config.saveOptions();
		}
	    }).a = Config.pathfinderLine;
	    (new CheckBox(new Coord(10, 460), tab, "Draw Pathfinder Obstacle Boxes") {
		public void changed(boolean val) {
		    Config.pathfinderRectangles = val;
		    Config.saveOptions();
		}
	    }).a = Config.pathfinderRectangles;

	}

	{ /* CAMERA TAB */
	    curcam = Utils.getpref("defcam", "fixed");
	    tab = body.new Tab(new Coord(62, 0), 56, "Camera");

	    final RichTextBox caminfo = new RichTextBox(new Coord(180, 70), new Coord(210, 180), tab, "", foundry);
	    caminfo.bg = new java.awt.Color(0, 0, 0, 64);
	    String dragcam = "\n\n$col[225,200,100,255]{You can drag and recenter with the middle mouse button.}";
	    String fscam = "\n\n$col[225,200,100,255]{Should be used in full-screen mode.}";
	    addinfo("orig",       "The Original",  "The camera centers where you left-click.", null);
	    addinfo("predict",    "The Predictor", "The camera tries to predict where your character is heading - à la Super Mario World - and moves ahead of your character. Works unlike a charm." + dragcam, null);
	    addinfo("border",     "Freestyle",     "You can move around freely within the larger area of the window; the camera only moves along to ensure the character does not reach the edge of the window. Boom chakalak!" + dragcam, null);
	    addinfo("fixed",      "The Fixator",   "The camera is fixed, relative to your character." + dragcam, null);
	    addinfo("smooth",     "The Smooth Fixator", "The Fixator, but the view glides along with your character instead of moving in steps." + dragcam, null);
	    addinfo("smoothnoglide", "The Smooth Fixator (No Glide)", "The Smooth Fixator, but when the server corrects a position, it jumps there at once instead of gliding." + dragcam, null);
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
	    (new CheckBox(new Coord(10, 305), tab, "Allow Zooming With Mouse Wheel") {
		public void changed(boolean val) {
		    Config.zoom = val;
		    Config.saveOptions();
		}
	    }).a = Config.zoom;
	    (new CheckBox(new Coord(10, 335), tab, "Smooth Zooming") {
		public void changed(boolean val) {
		    Config.smoothZoom = val;
		    Config.saveOptions();
		}
	    }).a = Config.smoothZoom;
	    (new CheckBox(new Coord(10, 365), tab, "Disable Camera Borders") {

		public void changed(boolean val) {
		    Config.noborders = val;
		    Config.saveOptions();
		}
	    }).a = Config.noborders;

		new Label(new Coord(10, 405), tab, "WARNING: Disabling camera borders can cause issues when entering a house or cave.");
		new Label(new Coord(10, 425), tab, "Check and uncheck this option if you need to fix this issue.");

	    final Label edge = new Label(new Coord(10, 460), tab, "Get Closer To The Screen Edge: " + Config.cameraEdge + "%");
	    new HSlider(new Coord(10, 480), 180, tab, 0, 20, Config.cameraEdge / 5) {
		{ tooltip = "With The Fixators and The Borderizer: how far you can drag the view. Not for King's Quest, Pan-O-Rama or The Predictor."; }

		public void changed() {
		    Config.cameraEdge = val * 5;
		    edge.settext("Get Closer To The Screen Edge: " + Config.cameraEdge + "%");
		    Config.saveOptions();
		}
	    };
	}

		{ /* AUDIO TAB */
			tab = body.new Tab(new Coord(124, 0), 48, "Audio");

			new Label(new Coord(120, 40), tab, "Sound");
			new Frame(new Coord(10, 65), new Coord(20, 206), tab);
			new Label(new Coord(10, 40), tab, "Music");
			new Frame(new Coord(120, 65), new Coord(20, 206), tab);
			new Label(new Coord(230, 40), tab, "Alerts");
			new Frame(new Coord(230, 65), new Coord(20, 206), tab);
			new Label(new Coord(340, 40), tab, "Water Splash");
			new Frame(new Coord(340, 65), new Coord(20, 206), tab);
			new Label(new Coord(450, 40), tab, "Ambience");
			new Frame(new Coord(450, 65), new Coord(20, 206), tab);
			final Label ambvol = new Label(new Coord(475, 69 + (int)((100 - Config.ambVol) * 1.86)),  tab, Config.ambVol + " %");
			final Label sfxvol = new Label(new Coord(145, 69 + (int)((100 - Config.sfxVol) * 1.86)),  tab, Config.sfxVol + " %");
			final Label musicvol = new Label(new Coord(35, 69 + (int)((100 - Config.musicVol) * 1.86)),  tab, Config.musicVol + " %");
			final Label alertvol = new Label(new Coord(255, 69 + (int)((100 - Config.alertVol) * 1.86)),  tab, Config.alertVol + " %");
			final Label splashvol = new Label(new Coord(365, 69 + (int)((100 - Config.splashVol) * 1.86)),  tab, Config.splashVol + " %");
			(new Scrollbar(new Coord(135, 70), 196, tab, 0, 100) {{ val = 100 - Config.sfxVol; }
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
			(new Scrollbar(new Coord(245, 70), 196, tab, 0, 100) {{ val = 100 - Config.alertVol; }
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
			(new Scrollbar(new Coord(355, 70), 196, tab, 0, 100) {{ val = 100 - Config.splashVol; }
				public void changed() {
					Config.splashVol = 100 - val;
					splashvol.c.y = 69 + (int) (val * 1.86);
					splashvol.settext(String.valueOf(100 - val) + " %");
					Config.saveOptions();
				}
				public boolean mousewheel(Coord c, int amount) {
					val = Utils.clip(val + amount, min, max);
					changed();
					return (true);
				}
			}).changed();
			(new Scrollbar(new Coord(465, 70), 196, tab, 0, 100) {{ val = 100 - Config.ambVol; }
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
			(new CheckBox(new Coord(120, 270), tab, "Sound On") {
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

			(new CheckBox(new Coord(230, 270), tab, "Alerts On") {
				public void changed(boolean val) {
					Config.isAlertOn = val;
					Config.saveOptions();
				}}).a = Config.isAlertOn;

			(new CheckBox(new Coord(340, 270), tab, "Outdoor Ambience") {	// (wind and birds above ground: Ambience)
				public void changed(boolean val) {
					Config.outdoorAmbience = val;
					Config.saveOptions();
				}}).a = Config.outdoorAmbience;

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

			// the game's own songs: on or off (not the house, fishing or cave tunes), which one plays, and Skip
			new Label(new Coord(10, 410), tab, "Game Music");
			(new CheckBox(new Coord(10, 412), tab, "Game Music On") {
				public void changed(boolean val) {
					Config.outdoorMusic = val;
					Config.saveOptions();
				}}).a = Config.outdoorMusic;
			new Label(new Coord(100, 459), tab, "") {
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

	{ /* HIDE OBJECTS TAB */
	    tab = body.new Tab(new Coord(178, 0), 84, "Hide Objects");

	    String[][] checkboxesList = { { "Walls", "gfx/arch/walls" },
		    { "Gates", "gfx/arch/gates" },
		    { "Houses", "gfx/arch/cabin" },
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

	{
			tab = body.new Tab(new Coord(268, 0), 50, "Theme");

		heading(new Coord(10, 30), tab, "Window Color");
		new Label(new Coord(15, 50), tab, "R");
		new Label(new Coord(40, 50), tab, "G");
		new Label(new Coord(65, 50), tab, "B");
		new Label(new Coord(90, 50), tab, "A");

		new Frame(new Coord(10, 70), new Coord(20, 160), tab);
		new Frame(new Coord(35, 70), new Coord(20, 160), tab);
		new Frame(new Coord(60, 70), new Coord(20, 160), tab);
		new Frame(new Coord(85, 70), new Coord(20, 160), tab);

		(new CheckBox(new Coord(10, 240), tab, "Use Custom Theme") {
			public void changed(boolean val) {
				Config.customTheme = val;
				Config.saveOptions();
			}}).a = Config.customTheme;

		(new CheckBox(new Coord(10, 290), tab, "Panel Look (Menus, Tooltips, Slots)") {
			public void changed(boolean val) {
				Config.panelTheme = val;
				Config.saveOptions();
			}}).a = Config.panelTheme;

		(new CheckBox(new Coord(10, 265), tab, "Use The Original Health, Speed And Aiming Bars") {
			{ tooltip = "The game's own bars, where they have always been. They can't be moved or resized."; }
			public void changed(boolean val) {
				Config.oldBars = val;
				Config.saveOptions();
			}}).a = Config.oldBars;

		(new Scrollbar(new Coord(25, 75), 150, tab, 0, 255) {{ val = max - Config.uiColor.getRed(); }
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
		(new Scrollbar(new Coord(50, 75), 150, tab, 0, 255) {{ val = max - Config.uiColor.getGreen(); }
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
		(new Scrollbar(new Coord(75, 75), 150, tab, 0, 255) {{ val = max - Config.uiColor.getBlue(); }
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

		(new Scrollbar(new Coord(100, 75), 150, tab, 0, 255) {{ val = max - Config.uiColor.getAlpha(); }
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

	}

	{
			tab = body.new Tab(new Coord(324, 0), 48, "Alerts");

			new AlertList(new Coord(5, 28), tab);
		}

	{
	    tab = body.new Tab(new Coord(378, 0), 60, "Controls");
	    final MenuGrid mg = ui.menugrid;
	    heading(new Coord(10, 30), tab, "Toolbars");
	    String[][] bars = { { "toolbar1", "Show Digit Toolbar" }, { "toolbar2", "Show Function Toolbar" },
		{ "toolbar3", "Show Numpad Toolbar" }, { "toolbar4", "Show Qwerty Toolbar" } };
	    int by = 40;
	    for (final String[] b : bars) {
		(new CheckBox(new Coord(10, by), tab, b[1]) {
		    public void changed(boolean val) {
			ToolbarWnd w = toolbar(mg, b[0]);
			if (w != null) w.visible = val;
			Config.setWindowOpt(b[0], val);
		    }
		}).a = toolbar(mg, b[0]) != null ? toolbar(mg, b[0]).visible : Config.window_props.getProperty(b[0], "true").equals("true");
		by += 25;
	    }
	    new Label(new Coord(10, 140), tab, "Set their keys on the Keys tab.");

	    heading(new Coord(260, 30), tab, "Walking");
	    (new CheckBox(new Coord(260, 40), tab, "Hold Left Button To Keep Walking") {
		public void changed(boolean val) {
		    Config.holdToWalk = val;
		    Config.saveOptions();
		}
	    }).a = Config.holdToWalk;
	    final Label resend = new Label(new Coord(260, 75), tab, "Resend every " + Config.holdWalkInterval + " ms");
	    new HSlider(new Coord(260, 95), 180, tab, 1, Config.MAX_HOLD_WALK / Config.HOLD_WALK_STEP,
		    Config.holdWalkInterval / Config.HOLD_WALK_STEP) {
		public void changed() {
		    Config.holdWalkInterval = val * Config.HOLD_WALK_STEP;
		    resend.settext("Resend every " + Config.holdWalkInterval + " ms");
		    Config.saveOptions();
		}
	    };

	    heading(new Coord(260, 112), tab, "Containers");
	    (new CheckBox(new Coord(260, 122), tab, "Reverse Shift + Scroll") {
		{ tooltip = "With Shift held, scrolling up moves items the way scrolling down did, and the other way round."; }

		public void changed(boolean val) {
		    Config.reverseShiftScroll = val;
		    Config.saveOptions();
		}
	    }).a = Config.reverseShiftScroll;

	    heading(new Coord(10, 160), tab, "Keys");
	    (new CheckBox(new Coord(10, 170), tab, "Enable Space Hearthing") {
		public void changed(boolean val) {
		    Config.enableSpaceHearth = val;
		    Config.saveOptions();
		    if (keys != null) keys.refresh();		// it changes two default keys
		}
	    }).a = Config.enableSpaceHearth;
	    (new CheckBox(new Coord(10, 195), tab, "Enable Ctrl Lift") {
		{ tooltip = "Turning this on switches off \"Ctrl + Right Click Takes The First Menu Option\", which uses the same click."; }

		public void changed(boolean val) {
		    Config.enableLiftClick = val;
		    if (val && FirstOption.off()) ui.slenhud.error("Ctrl + right click now lifts: taking the first menu option is switched off.");
		    Config.saveOptions();
		}

		public void draw(GOut g) {
		    a = Config.enableLiftClick;		// the first option setting may switch it off
		    super.draw(g);
		}
	    }).a = Config.enableLiftClick;
	    (new CheckBox(new Coord(10, 220), tab, "Disable Land Memorizing") {
		public void changed(boolean val) {
		    Config.landMemo = val;
		    Config.saveOptions();
		}
	    }).a = Config.landMemo;
	    (new CheckBox(new Coord(10, 245), tab, "Ctrl + Shift + Right Click Repeats A Menu Option") {
		{ tooltip = "Pick from an item's menu, and all of that kind in its window get the same. Esc or a click in the world stops it."; }

		public void changed(boolean val) {
		    Config.repeatOption = val;
		    Config.saveOptions();
		}
	    }).a = Config.repeatOption;
	    heading(new Coord(260, 160), tab, "Auras");
	    (new CheckBox(new Coord(260, 170), tab, "Ladybugs, Silkmoths, Dragonflies") {
		public void changed(boolean val) {
		    Config.critterAuras = val;
		    Config.saveOptions();
		}
	    }).a = Config.critterAuras;
	    (new CheckBox(new Coord(260, 195), tab, "Right Click Critter And Herb Auras") {
		public void changed(boolean val) {
		    Config.clickAuras = val;
		    Config.saveOptions();
		}
	    }).a = Config.clickAuras;
	    (new CheckBox(new Coord(260, 220), tab, "Alt + Left Click Walks While Holding An Item") {
		{ tooltip = "Alt + left click in the world walks there, and the item stays on the cursor. Switches off \"Only Drop Held Items With Alt\"."; }

		public void changed(boolean val) {
		    Config.altWalk = val;
		    if (val) Config.altDrop = false;
		    Config.saveOptions();
		}

		public void draw(GOut g) {
		    a = Config.altWalk;		// the one below may switch it off
		    super.draw(g);
		}
	    }).a = Config.altWalk;
	    (new CheckBox(new Coord(270, 245), tab, "Only Drop Held Items With Alt") {	// (further right: the box beside it is long)
		{ tooltip = "Left click in the world walks there, and the item stays on the cursor. Alt + left click drops it. Switches off the option above."; }

		public void changed(boolean val) {
		    Config.altDrop = val;
		    if (val) Config.altWalk = false;
		    Config.saveOptions();
		}

		public void draw(GOut g) {
		    a = Config.altDrop;		// the one above may switch it off
		    super.draw(g);
		}
	    }).a = Config.altDrop;
	    new Label(new Coord(30, 280), tab, "Space Hearthing: swaps the default keys of Hearth Fire travel and hiding the chat.");
	    new Label(new Coord(30, 295), tab, "Ctrl Lift: Ctrl + right click an object to lift it.");
	    new Label(new Coord(30, 310), tab, "Land Memorizing off: Ctrl + right click on land is a plain right click.");
	    heading(new Coord(10, 335), tab, "Helpers");
	    (new CheckBox(new Coord(10, 345), tab, "Click The Minimap To Walk There") {
		public void changed(boolean val) {
		    Config.mapWalk = val;
		    Config.saveOptions();
		}
	    }).a = Config.mapWalk;
	    (new CheckBox(new Coord(260, 345), tab, "Auto-Store Carried Objects") {
		{ tooltip = "Left-clicks the first empty slot of a cart or the like that opens while you carry something."; }

		public void changed(boolean val) {
		    Config.autoStore = val;
		    Config.saveOptions();
		}
	    }).a = Config.autoStore;
	    final Label delay = new Label(new Coord(260, 380), tab, "Click after " + Config.autoStoreDelay + " ms");
	    new HSlider(new Coord(260, 400), 180, tab, 1, Config.MAX_STORE_DELAY / Config.STORE_DELAY_STEP,
		    Config.autoStoreDelay / Config.STORE_DELAY_STEP) {
		{ tooltip = "How fast the object goes in. Raise it if nothing gets stored on a slow connection. Build signs are filled after the same wait."; }

		public void changed() {
		    Config.autoStoreDelay = val * Config.STORE_DELAY_STEP;
		    delay.settext("Click after " + Config.autoStoreDelay + " ms");
		    Config.saveOptions();
		}
	    };
	    (new CheckBox(new Coord(260, 420), tab, "Auto-Fill Build Signs") {
		{ tooltip = "Puts what a build sign still needs from your inventory into it as you open it, best quality first."; }

		public void changed(boolean val) {
		    Config.autoFill = val;
		    Config.saveOptions();
		}
	    }).a = Config.autoFill;
	    (new CheckBox(new Coord(10, 370), tab, "Auto Drink Water Below") {
		public void changed(boolean val) {
		    Config.autoDrink = val;
		    Config.saveOptions();
		}
	    }).a = Config.autoDrink;
	    (new CheckBox(new Coord(10, 395), tab, "Take The Only Option Of A Menu Right Away") {
		public void changed(boolean val) {
		    Config.autoMenu = val;
		    Config.saveOptions();
		}
	    }).a = Config.autoMenu;
	    (new CheckBox(new Coord(10, 420), tab, "Ctrl + Right Click Takes The First Menu Option") {
		{ tooltip = "Turning this on switches off Ctrl Lift and the pathfinder, which lift with the same click."; }

		public void changed(boolean val) {
		    String off = FirstOption.set(val);
		    if (off != null) ui.slenhud.error("Ctrl + right click now takes the first menu option: switched off " + off + ".");
		    Config.saveOptions();
		}

		public void draw(GOut g) {
		    a = Config.ctrlFirstOption;		// Ctrl Lift or the pathfinder may switch it off
		    super.draw(g);
		}
	    }).a = Config.ctrlFirstOption;
	    new Label(new Coord(10, 452), tab, "Menu options to take right away, for example: Pick, Harvest");
	    new TextEntry(new Coord(10, 468), new Coord(380, 20), tab, Config.autoOptions) {
		// it keeps the focus while another tab is shown, and must not take that tab's keys
		public boolean type(char c, java.awt.event.KeyEvent ev) {
		    if (!parent.visible)
			return false;
		    boolean ret = super.type(c, ev);
		    keep();
		    return ret;
		}

		public boolean keydown(java.awt.event.KeyEvent ev) {
		    if (!parent.visible)
			return false;
		    boolean ret = super.keydown(ev);
		    keep();
		    return ret;
		}

		private void keep() {
		    if (!text.equals(Config.autoOptions)) {
			Config.autoOptions = text;
			Config.saveOptions();
		    }
		}
	    };
	    new Label(new Coord(30, 495), tab, "Minimap off: only Ctrl + click walks there. Esc or a click in the world stops the walk.");
	    new Label(new Coord(30, 509), tab, "Drinking: from the first water in your inventory, until your stamina is full.");
	    new Label(new Coord(30, 523), tab, "Menus: hold Shift while you right click to see the menu anyway.");

	    // the stamina auto drink starts below, on its checkbox's row (added last, so that it does not get the focus first)
	    Label percent = new Label(new Coord(186, 370), tab, "% Stamina");
	    percent.c.y = 370 + CheckBox.box.sz().y - percent.sz.y;
	    new TextEntry(new Coord(150, percent.c.y - 2), new Coord(30, 18), tab, String.valueOf(Config.autoDrinkAt)) {
		{ live = true; }

		public void wdgmsg(String msg, Object... args) {
		    if (!msg.equals("typed")) {
			super.wdgmsg(msg, args);
			return;
		    }
		    try {
			int v = Integer.parseInt(text.trim());
			if (v >= 1 && v <= 99) {
			    Config.autoDrinkAt = v;
			    Config.saveOptions();
			}
		    } catch (NumberFormatException e) {
		    }
		}

		public boolean type(char c, java.awt.event.KeyEvent ev) {
		    return parent.visible && super.type(c, ev);
		}

		public boolean keydown(java.awt.event.KeyEvent ev) {
		    return parent.visible && super.keydown(ev);
		}
	    };
	}

	{
	    tab = body.new Tab(new Coord(444, 0), 46, "Keys");
	    keys = new KeyEditor(new Coord(10, 28), tab);
	}

	{
	    tab = body.new Tab(new Coord(496, 0), 48, "Video");
	    heading(new Coord(10, 30), tab, "Framerate Limit");
	    new Label(new Coord(10, 50), tab, "While the window is focused:");
	    new FpsSlider(new Coord(10, 72), tab, Config.fps) {
		void keep(int fps) {
		    Config.fps = fps;
		}
	    };
	    new Label(new Coord(10, 100), tab, "While it is not focused or is minimised (other accounts and bots update at this rate then):");
	    new FpsSlider(new Coord(10, 122), tab, Config.bgfps) {
		void keep(int fps) {
		    Config.bgfps = fps;
		}
	    };
	    (new CheckBox(new Coord(10, 145), tab, "VSync") {
		public void changed(boolean val) {
		    Config.vsync = val;
		    Config.saveOptions();
		}
	    }).a = Config.vsync;
	    new Label(new Coord(10, 185), tab, "VSync waits for the monitor, so no limit goes above its refresh rate.");

	    heading(new Coord(10, 215), tab, "Display");
	    (new CheckBox(new Coord(10, 225), tab, "Fullscreen (Restart Required)") {
		public void changed(boolean val) {
		    Config.fullscreenOpt = val;
		    Config.saveOptions();
		}
	    }).a = Config.fullscreenOpt;

	    heading(new Coord(10, 270), tab, "Effects");
	    (new CheckBox(new Coord(10, 280), tab, "Swaying Trees, Plants & Leaves") {
		public void changed(boolean val) {
		    Config.swayTrees = val;
		    Config.saveOptions();
		}
	    }).a = Config.swayTrees;
	    (new CheckBox(new Coord(10, 305), tab, "Water Shimmer") {
		public void changed(boolean val) {
		    Config.waterShimmer = val;
		    Config.saveOptions();
		}
	    }).a = Config.waterShimmer;
	    (new CheckBox(new Coord(10, 330), tab, "Rain") {
		public void changed(boolean val) {
		    Config.showRain = val;
		    Config.saveOptions();
		}
	    }).a = Config.showRain;
	    (new CheckBox(new Coord(10, 355), tab, "Lighting Mood (Day Colours, Firelight)") {
		public void changed(boolean val) {
		    Config.lightMood = val;
		    Config.saveOptions();
		}
	    }).a = Config.lightMood;
	    (new CheckBox(new Coord(10, 380), tab, "Tile Effects (Mining Dust)") {
		public void changed(boolean val) {
		    Config.tileEffects = val;
		    Config.saveOptions();
		}
	    }).a = Config.tileEffects;
	}

	new Frame(new Coord(0, 0), new Coord(0, 0), this);
	String last = Utils.getpref("optwndtab", "");
	for (Tabs.Tab t : body.tabs) {
	    if (t.btn.text.text.equals(last))
			body.showtab(t);
	}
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
	    GOut g = og.reclip(Coord.z, sz);
	    g.chcolor(150, 200, 125, 255);
	    box.draw(g, Coord.z, sz);
	}
    }
}
