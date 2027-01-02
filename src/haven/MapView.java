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

import static haven.MCache.cmaps;
import static haven.MCache.tileSize;
import haven.INIFile.Pair;
import haven.MCache.Grid;
import haven.MCache.Overlay;
import haven.Resource.Tile;
import haven.Coord;
import java.awt.Color;
import java.awt.event.KeyEvent;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import javax.media.opengl.GL;

import union.APXUtils;
import addons.PathWalker;
import union.KerriUtils;
import union.JSBotUtils;

public class MapView extends Widget implements DTarget, Console.Directory {
	static Color[] olc = new Color[31];
	static Map<String, Class<? extends Camera>> camtypes = new HashMap<String, Class<? extends Camera>>();
	public Coord mc = new Coord(0, 0), mousepos = new Coord(0, 0), pmousepos = new Coord(0, 0), mouseAtTile = new Coord(0, 0);
	Camera cam;
	Sprite.Part[] clickable = {};
	List<Sprite.Part> obscured = Collections.emptyList();
	private int[] visol = new int[31];
	private long olftimer = 0;
	private int olflash = 0;
	Grabber grab = null;
	ILM mask;
	public final MCache map;
	public final Glob glob;
	Collection<Gob> plob = null;
	/** Loontick's pathfinder: the walk in progress, and what it draws (path line, boxes). */
	public PathWalker walk = null;
	public ScriptDrawer pathfindDraw = null;
	boolean plontile;
	int plrad = 0;
	public int playergob = -1;
	/** The animal the player steers (driving a wagon: its ox), whose path line is drawn as their own; -1 none (the server's "steer", 2027-01-01). */
	public int steergob = -1;

	/** The screen offset of the map (used by the pathfinder's drawing). */
	public Coord getOC() {
		return viewoffset(sz, mc);
	}
	public Profile prof = new Profile(300);
	private Profile.Frame curf;
	Coord plfpos = null;
	long lastmove = 0;
	Sprite.Part obscpart = null;
	Gob obscgob = null;
	static Text.Foundry polownertf = new Text.Foundry("serif", 20);
	public Text polownert = null;
	public String polowner = null;
	public Coord moveto = null;
	long polchtm = 0;
	int si = 6;			// the zoom level the wheel is at
	double _scale = 1;		// the zoom on screen, which glides there
	// floats, because GL scales by one, and shift() has to reckon with the very same number
	double scales[] = { 0.5f, 0.57f, 0.66f, 0.73f, 0.8f, 0.9f, 1, 1.1f, 1.25f, 1.5f, 1.75f, 2, 2.25f, 2.5f, 3, 3.5f, 4 };
	private Coord rawmouse = Coord.z;	// the mouse in the window, whatever the zoom
	private static final int BLEED = 16;	// how far outside the view a shifted or nudged map may be drawn
	private double atx, aty;		// what nudge() has the drawing moved by
	double camfx = 0, camfy = 0;	// the camera past mc, in map units (checkmappos)
	Map<String, Integer> radiuses;
	Map<String, Integer> terobjradiuses;
	int beast_check_delay = 0;
	public boolean player_moving = false;
	public boolean objectSelecting = false; //used for JS selectObject
	public boolean waitForSelect = false; 	//used for JS selectObject
	public Gob objectUnderMouse = null;   	//current object under mouse (hover)
	public Coord myLastCoord;				//my last coord
	
	
	 private static int dup(int paramInt)
	  {
	    return paramInt << 4 | paramInt;
	  }
	
	private static Color int16toc(int paramInt) {
	    return new Color(dup((paramInt & 0xF000) >> 12), dup((paramInt & 0xF00) >> 8),
	    		dup((paramInt & 0xF0) >> 4), dup((paramInt & 0xF) >> 0));
	  }

	public double getScale() {
		return Config.zoom ? _scale : 1;
	}

	private boolean gliding() {
		return Config.zoom && Config.smoothZoom && _scale != scales[si];
	}

	/* Eased by time, so that it takes as long at any frame rate. Without smooth zooming it is there at once. */
	private void glide(long dt) {
		double to = scales[si];
		if (_scale == to)
			return;
		if (Config.smoothZoom)
			_scale += (to - _scale) * (1 - Math.pow(500, -Math.max(0, dt) / 1000.0));
		if (!Config.smoothZoom || Math.abs(to - _scale) < 0.001)
			_scale = to;
		// what is under the mouse changes with the zoom, also while it rests
		sz = MainFrame.getInnerSize().mul(1 / getScale());
		pmousepos = toview(rawmouse);
		mousepos = s2m(pmousepos.add(viewoffset(sz, mc).inv()));
		mouseAtTile = tilify(mousepos);
	}

	/**
	 * The map is drawn at getScale() times its view coordinates, moved by this many screen pixels. That
	 * holds what mc, in whole map units, cannot: what is left over of the camera's place, and the half
	 * pixels of a zoomed view. At rest the ground keeps to the screen's pixels in one way, as the camera
	 * moves over it by whole ones, so that its textures do not crawl.
	 */
	private double[] shift() {
		Coord mid = MainFrame.getInnerSize().div(2), half = sz.div(2), at = m2s(mc);
		double x = (cam == null) ? 0 : cam.panx, y = (cam == null) ? 0 : cam.pany;
		return new double[] { shift(mid.x, half.x, at.x, x), shift(mid.y, half.y, at.y, y) };
	}

	private double shift(int mid, int half, int at, double pan) {
		double s = getScale(), cam = s * (at + pan);
		if (!gliding())
			cam = Math.floor(cam + 0.5 + 1e-6) - 1.0 / 64;	// the 64th keeps off the ties between texels
		return mid - s * half + (s * at - cam);
	}

	private boolean smooth() {
		return cam != null && cam.smooth();
	}

	/*
	 * A gob is drawn at sc, in whole view pixels. A smooth camera has a moving one drawn where it is
	 * exactly, so this also says how far from sc that is. It is reckoned from the camera in whole screen
	 * pixels, as the ground is in shift(), so that what the camera follows holds still.
	 */
	private void setsc(Gob gob, Coord sc, double[] shift) {
		gob.sc = sc;
		gob.nudgex = gob.nudgey = 0;
		if (!smooth() || gob.exact == null)
			return;
		double s = getScale();
		double[] p = gob.exact;
		Coord mid = MainFrame.getInnerSize().div(2), at = m2s(mc);
		gob.nudgex = (mid.x + onscreen(s * ((p[0] - p[1]) * 2 - at.x - cam.panx)) - shift[0]) / s - sc.x;
		gob.nudgey = (mid.y + onscreen(s * (p[0] + p[1] - at.y - cam.pany)) - shift[1]) / s - sc.y;
	}

	/** The whole map units a gob is drawn at: by a smooth camera's reckoning, or where it is. */
	Coord spot(Gob gob) {
		double[] p = smooth() ? gob.exact : null;
		return (p == null) ? gob.position() : new Coord((int) Math.round(p[0]), (int) Math.round(p[1]));
	}

	private double onscreen(double v) {
		return gliding() ? v : Math.floor(v + 0.5 + 1e-6) + 1.0 / 64;
	}

	/**
	 * A crop's stage label ("2/4"), white, or green when fully grown, with its black shadow a pixel
	 * down and right: made once and kept (the user, 2026-12-31: crop stages were slow, as every crop
	 * drew its text from scratch twice every frame). Its picture is a pixel wider and taller than the text.
	 */
	private static final java.util.Map<String, Tex> cropLabels = new java.util.HashMap<String, Tex>();
	static Tex cropLabel(String txt, boolean done) {
		String key = (done ? "g" : "w") + txt;
		Tex t = cropLabels.get(key);
		if (t == null)
			cropLabels.put(key, t = shadowed(txt, done ? new java.awt.Color(120, 255, 120) : java.awt.Color.WHITE));
		return t;
	}

	/** The trees' stage labels, 1/6 to 5/6, red over orange and yellow to green: made once, one for each Gob.treestage() but the last. */
	private static final Tex[] treeLabels = new Tex[Gob.TREE_STAGES];
	private static final int[] treeColors = { 0, 0xff5a5a, 0xff8c3c, 0xffb43c, 0xffe650, 0xa0ff5a };
	static Tex treeLabel(int stage) {
		Tex t = treeLabels[stage];
		if (t == null)
			t = treeLabels[stage] = shadowed(stage + "/" + Gob.TREE_STAGES, new java.awt.Color(treeColors[stage]));
		return t;
	}

	/** Text with its black shadow a pixel down and right, in a picture a pixel wider and taller than the text. */
	private static Tex shadowed(String txt, java.awt.Color col) {
		java.awt.image.BufferedImage sh = Text.render(txt, java.awt.Color.BLACK).img;
		java.awt.image.BufferedImage fg = Text.render(txt, col).img;
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(fg.getWidth() + 1, fg.getHeight() + 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics gr = img.getGraphics();
		gr.drawImage(sh, 1, 1, null);
		gr.drawImage(fg, 0, 0, null);
		gr.dispose();
		return new TexI(img);
	}

	/** Has what is drawn next moved as far as this gob is from its sc (see setsc), or back with null. */
	void nudge(GOut g, Gob gob) {
		double x = (gob == null) ? 0 : gob.nudgex, y = (gob == null) ? 0 : gob.nudgey;
		if (x == atx && y == aty)
			return;
		atx = x;
		aty = y;
		g.gl.glMatrixMode(GL.GL_MODELVIEW);	// the zoom is in the projection, which has no room to push
		g.gl.glLoadIdentity();
		g.gl.glTranslated(x, y, 0);
		g.gl.glMatrixMode(GL.GL_PROJECTION);
	}

	/** The tree being drawn bends with the wind (TexGL.bend), or nothing does (null). */
	void bend(Gob gob) {
		double a = (gob == null) ? 0 : sway(gob);
		if (a == 0) {
			TexGL.bendOn = false;
		} else {
			boolean plant = gob.swaying() == Gob.SWAY_PLANT;
			TexGL.bendOn = true;
			TexGL.bendPx = plant ? a * PLANT_SWAY : a;
			TexGL.bendH = plant ? PLANT_H : TREE_MIN_H;		// (the least height a picture is bent over: a shadow is not tall)
			TexGL.bendRef = plant ? PLANT_H : TexGL.BEND_H;	// (the height at which it moves the full amount)
			TexGL.bendJit = 0.25 / Math.max(0.5, getScale());	// (a quarter of a screen pixel)
			TexGL.bendFoot = gob.sc.y;
		}
	}

	/*
	 * Trees in the wind (the user, 2026-12-28: "sway a bit, without animating them"; the first,
	 * leaning one was "very choppy"): each tree's picture bends a little this way and that, its foot
	 * still, its crown most (TexGL.bend: in thin bands, smoothly, by fractions of a pixel), up to SWAY
	 * pixels at the top of a big tree. Two slow waves and a slower gust, each tree a little behind
	 * its neighbour along the wind (the phase runs with its place), so the wind is seen crossing a
	 * forest. Options > General: Swaying Trees.
	 */
	static final double SWAY = 2.6;	// (2.0 -> 2.6, "a tad more noticeable": the user, 2026-12-30)
	/** Bushes and plants: a tiny amount (the user, 2026-12-28): a third of a tree's, over a small plant's height (PLANT_H, pixels). */
	static final double PLANT_SWAY = 0.35, PLANT_H = 20, TREE_MIN_H = 60;

	/** How far this gob's top is moved now, in pixels: 0 unless it is a standing tree. */
	double sway(Gob gob) {
		if (!Config.swayTrees || gob.swaying() == 0)
			return (0);
		double t = System.currentTimeMillis() / 1000.0;
		Coord c = gob.rc;
		/* Each tree its own (the user, 2026-12-30: "so that they all dont sway at once"): from where it
		 * stands, the same every time, a place in the swing anywhere in it, a pace a little faster or
		 * slower, and a swing a little bigger or smaller. The wind still crosses a forest (the first part of ph). */
		int h = c.x * 73856093 ^ c.y * 19349663;
		h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
		double r1 = (h & 1023) / 1023.0, r2 = ((h >>> 10) & 1023) / 1023.0, r3 = ((h >>> 20) & 1023) / 1023.0;
		double ph = (c.x * 0.9 + c.y * 0.5) * 0.0045 + r1 * 2 * Math.PI;
		double pace = 0.75 + 0.5 * r2, size = 0.8 + 0.4 * r3;	// (pace 0.85-1.15 -> 0.75-1.25: they still looked in step, the user 2026-12-30)
		double gust = 0.65 + 0.35 * Math.sin(t * 2 * Math.PI / 19.0 + ph * 0.4 + r3 * 2 * Math.PI);	// (its gusts its own too)
		double wave = 0.65 * Math.sin(t * pace * 2 * Math.PI / 4.6 - ph) + 0.35 * Math.sin(t * pace * 2 * Math.PI / 2.9 - ph * 1.7);
		return (SWAY * size * gust * wave);
	}

	/** Where the gob is drawn, to the nearest view pixel. */
	static Coord drawnsc(Gob gob) {
		return gob.sc.add((int) Math.round(gob.nudgex), (int) Math.round(gob.nudgey));
	}

	/** The view coordinates of what is drawn at this point of the window. */
	Coord toview(Coord c) {
		double s = getScale();
		double[] d = shift();
		return new Coord((int) Math.floor((c.x + 0.5 - d[0]) / s), (int) Math.floor((c.y + 0.5 - d[1]) / s));
	}

	public static final Comparator<Sprite.Part> clickcmp = new Comparator<Sprite.Part>() {
		public int compare(Sprite.Part a, Sprite.Part b) {
			return (-Sprite.partidcmp.compare(a, b));
		}
	};

	static {
		Widget.addtype("mapview", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				Coord sz = MainFrame.getInnerSize();
				Coord mc = (Coord) args[1];
				int pgob = -1;
				if (args.length > 2) {
					pgob = (Integer) args[2];
					JSBotUtils.my().playerID = pgob;
				}
				return (new MapView(c, sz, parent, mc, pgob));
			}
		});
		olc[0] = new Color(255, 0, 128);
		olc[1] = new Color(0, 0, 255);
		olc[2] = new Color(255, 0, 0);
		olc[3] = new Color(128, 0, 255);
		olc[16] = new Color(0, 255, 0);
		olc[17] = new Color(255, 255, 0);
	}

	public interface Grabber {
		void mmousedown(Coord mc, int button);
		void mmouseup(Coord mc, int button);
		void mmousemove(Coord mc);
	}

	@SuppressWarnings("serial")
	public static class GrabberException extends RuntimeException {
	}

	public static class Camera {
		double panx, pany;	// how far the camera is off mv.mc, which is in whole map units: view pixels

		/** Puts the camera at this point, in the pixels of m2s. */
		void lookat(MapView mv, double x, double y) {
			mv.mc = new Coord((int) Math.round(x / 4 + y / 2), (int) Math.round(y / 2 - x / 4));
			Coord at = m2s(mv.mc);
			panx = x - at.x;
			pany = y - at.y;
		}

		public void setpos(MapView mv, Gob player, Coord sz) {
		}

		public boolean click(MapView mv, Coord sc, Coord mc, int button) {
			return (false);
		}

		public void move(MapView mv, Coord sc, Coord mc) {
		}

		public boolean release(MapView mv, Coord sc, Coord mc, int button) {
			return (false);
		}

		public void moved(MapView mv) {
		}

		/** Does it follow to the fraction of a map unit? Then what moves is drawn so, too. */
		public boolean smooth() {
			return (false);
		}

		/** With a smooth camera: does what the server corrects catch up (Gob.drawnplace), or jump there at once? */
		public boolean easesCorrections() {
			return (true);
		}

		/**
		 * How far from the middle of the view the player may get with this border. Zoomed in, the view is
		 * small, and the border takes half of it at most.
		 */
		static Coord room(Coord sz, Coord border) {
			return (new Coord(Math.max(0, (sz.x / 2) - Math.min(border.x, sz.x / 4)),
					Math.max(0, (sz.y / 2) - Math.min(border.y, sz.y / 4))));
		}

		/* The least the feet keep from the view's edges, at the far end of Config.cameraEdge. The character's
		 * picture reaches up to 48 pixels above them (a druid's helm, a fishing pole), 36 to a side and 15 below. */
		private static final int EDGE_SIDE = 40, EDGE_TOP = 55, EDGE_BOTTOM = 20;

		/** room, or further out towards closest, by as much of the way as Options > Camera says. */
		private static int closer(int room, int closest) {
			return (room + Math.max(0, closest - room) * Config.cameraEdge / 100);
		}

		public static void borderize(MapView mv, Gob player, Coord sz,
				Coord border) {
			if (Config.noborders) {
				return;
			}
			Coord mc = mv.mc;
			Coord oc = m2s(mc).inv();
			Coord room = room(sz, border), half = sz.div(2);
			int bt = -closer(room.y, half.y - EDGE_TOP);
			int bb = closer(room.y, half.y - EDGE_BOTTOM);
			int br = closer(room.x, half.x - EDGE_SIDE);
			int bl = -br;
			Coord sc = m2s(player.position()).add(oc);
			if (sc.x < bl)
				mc = mc.add(s2m(new Coord(sc.x - bl, 0)));
			if (sc.x > br)
				mc = mc.add(s2m(new Coord(sc.x - br, 0)));
			if (sc.y < bt)
				mc = mc.add(s2m(new Coord(0, sc.y - bt)));
			if (sc.y > bb)
				mc = mc.add(s2m(new Coord(0, sc.y - bb)));
			mv.mc = mc;
		}

		public void reset() {
			panx = pany = 0;
		}
	}

	private static abstract class DragCam extends Camera {
		Coord o;		// where in the window the button went down, then where the drag was last
		private double dragx, dragy;	// where the drag has the camera, in the pixels of m2s
		boolean dragging = false;
		private boolean moving;
		boolean needreset = false;

		public boolean click(MapView mv, Coord sc, Coord mc, int button) {
			if (button == 2) {
				mv.ui.grabmouse(mv);
				o = sc;
				moving = false;
				dragging = true;
				return (true);
			}
			return (false);
		}

		public void move(MapView mv, Coord sc, Coord mc) {
			if (dragging) {
				if (!moving && (sc.dist(o) > 5)) {
					// from here on, without a jump by what it took to tell a drag from a click
					Coord at = m2s(mv.mc);
					dragx = at.x + panx;
					dragy = at.y + pany;
					o = sc;
					moving = true;
				}
				if (moving) {
					dragx -= (sc.x - o.x) / mv.getScale();
					dragy -= (sc.y - o.y) / mv.getScale();
					o = sc;
					lookat(mv, dragx, dragy);
					moved(mv);
				}
			}
		}

		public void reset() {
			super.reset();
			needreset = true;
		}

		public boolean release(MapView mv, Coord sc, Coord mc, int button) {
			if ((button == 2) && dragging) {
				mv.ui.grabmouse(null);
				dragging = false;
				if (!moving) {
					mv.mc = mc;
					panx = pany = 0;
					moved(mv);
				}
				return (true);
			}
			return (false);
		}
	}

	static class OrigCam extends Camera {
		public final Coord border = new Coord(250, 150);

		public void setpos(MapView mv, Gob player, Coord sz) {
			borderize(mv, player, sz, border);
		}

		public boolean click(MapView mv, Coord sc, Coord mc, int button) {
			if (button == 1)
				mv.mc = mc;
			return (false);
		}
	}

	static {
		camtypes.put("orig", OrigCam.class);
	}

	static class OrigCam2 extends DragCam {
		public final Coord border = new Coord(250, 125);
		private final double v;		// the share of the way that is left after 20 ms
		private Coord tgt = null;
		private long lmv;
		private double x, y;		// where the camera is on the way, unrounded
		private Coord set;		// what mv.mc was last made from that

		public OrigCam2(double v) {
			this.v = Math.max(0, Math.min(0.98, v));	// at 1 it would never arrive
		}

		public OrigCam2() {
			this(0.9);
		}

		public OrigCam2(String... args) {
			this((args.length < 1) ? 0.9 : Double.parseDouble(args[0]));
		}

		public void setpos(MapView mv, Gob player, Coord sz) {

			if (needreset) {
				needreset = false;
				mv.mc = player.position();
			}

			if (tgt != null) {
				if (mv.mc.dist(tgt) < 10) {
					tgt = null;
				} else {
					long now = System.currentTimeMillis();
					double left = Math.pow(v, (now - lmv) / 20.0);
					lmv = now;
					// take over what has moved mv.mc since (borderize), without losing the fraction
					x = glide(x + mv.mc.x - set.x, tgt.x, left);
					y = glide(y + mv.mc.y - set.y, tgt.y, left);
					mv.mc = set = new Coord((int) Math.round(x), (int) Math.round(y));
				}
			}
			borderize(mv, player, sz, border);
		}

		/* Rounding to whole units used to add about half a unit to each step, at 50 steps a second. It is
		 * added here by time, so that the camera has that same speed at any frame rate. */
		private double glide(double from, int to, double left) {
			double d = from - to, more = 0.5 / (1 - v);
			return (to + Math.signum(d) * Math.max(0, (Math.abs(d) + more) * left - more));
		}

		public boolean click(MapView mv, Coord sc, Coord mc, int button) {
			if ((button == 1) && (mv.ui.root.cursor == RootWidget.defcurs)) {
				tgt = mc;
				lmv = System.currentTimeMillis();
				set = mv.mc;
				x = set.x;
				y = set.y;
			}
			return (super.click(mv, sc, mc, button));
		}

		public void moved(MapView mv) {
			tgt = null;
		}

		public void reset() {
			super.reset();
			tgt = null;
		}
	}

	static {
		camtypes.put("clicktgt", OrigCam2.class);
	}

	static class WrapCam extends Camera {
		public final Coord region = new Coord(200, 150);

		public void setpos(MapView mv, Gob player, Coord sz) {
			// zoomed in, the region may be more than the view shows
			Coord r = new Coord(Math.min(region.x, sz.x / 3), Math.min(region.y, sz.y / 3));
			Coord sc = m2s(player.position().add(mv.mc.inv()));
			if (sc.x < -r.x)
				mv.mc = mv.mc.add(s2m(new Coord(-r.x * 2, 0)));
			if (sc.x > r.x)
				mv.mc = mv.mc.add(s2m(new Coord(r.x * 2, 0)));
			if (sc.y < -r.y)
				mv.mc = mv.mc.add(s2m(new Coord(0, -r.y * 2)));
			if (sc.y > r.y)
				mv.mc = mv.mc.add(s2m(new Coord(0, r.y * 2)));
		}
	}

	static {
		camtypes.put("kingsquest", WrapCam.class);
	}

	static class BorderCam extends DragCam {
		public final Coord border = new Coord(250, 150);

		public void setpos(MapView mv, Gob player, Coord sz) {
			if (needreset) {
				needreset = false;
				mv.mc = player.position();
			}
			borderize(mv, player, sz, border);
		}
	}

	static {
		camtypes.put("border", BorderCam.class);
	}

	static class PredictCam extends DragCam {
		private double xa = 0, ya = 0;
		private boolean reset = true;
		private final double speed = 0.15, rspeed = 0.15;
		private double sincemove = 0;
		private long last = System.currentTimeMillis();
		private int pushx = 0, pushy = 0;	// which edges the player has been over since the last step

		public void setpos(MapView mv, Gob player, Coord sz) {
			long now = System.currentTimeMillis();

			if (needreset) {
				needreset = false;
				mv.mc = player.position();
			}

			Coord hud = s2m(sz.add(mv.sz.inv()).div(2));	// to aim at the middle of what the HUD leaves
			Coord mc = mv.mc.add(hud);
			Coord sc = m2s(player.position()).add(m2s(mc).inv());
			if (reset) {
				xa = (double) sc.x / (double) sz.x;
				ya = (double) sc.y / (double) sz.y;
				if (xa < -0.25)
					xa = -0.25;
				if (xa > 0.25)
					xa = 0.25;
				if (ya < -0.15)
					ya = -0.15;
				if (ya > 0.25)
					ya = 0.25;
				pushx = pushy = 0;
				reset = false;
			}
			Coord vsz = sz.div(16);
			Coord vc = new Coord((int) (sz.x * xa), (int) (sz.y * ya));
			if (sc.x < vc.x - vsz.x) {
				pushx = 1;
				mc = mc.add(s2m(new Coord(sc.x - (vc.x - vsz.x) - 4, 0)));
			}
			if (sc.x > vc.x + vsz.x) {
				pushx = -1;
				mc = mc.add(s2m(new Coord(sc.x - (vc.x + vsz.x) + 4, 0)));
			}
			if (sc.y < vc.y - vsz.y) {
				pushy = 1;
				mc = mc.add(s2m(new Coord(0, sc.y - (vc.y - vsz.y) - 2)));
			}
			if (sc.y > vc.y + vsz.y) {
				pushy = -1;
				mc = mc.add(s2m(new Coord(0, sc.y - (vc.y + vsz.y) + 2)));
			}
			// It follows the player every frame, but changes how far it looks ahead in steps of 20 ms,
			// which makes that the same at any frame rate.
			long steps = (now - last) / 20;
			if (steps > 0) {
				double dt = steps * 0.02;
				last += steps * 20;
				if ((pushx > 0 && xa < 0.25) || (pushx < 0 && xa > -0.25))
					xa += pushx * speed * dt;
				if ((pushy > 0 && ya < 0.25) || (pushy < 0 && ya > -0.15))
					ya += pushy * speed * dt;
				if (pushx == 0 && pushy == 0) {
					sincemove += dt;
					if (sincemove > 1) {
						if (xa < -0.1)
							xa += rspeed * dt;
						if (xa > 0.1)
							xa -= rspeed * dt;
						if (ya < -0.1)
							ya += rspeed * dt;
						if (ya > 0.1)
							ya -= rspeed * dt;
					}
				} else {
					sincemove = 0;
				}
				pushx = pushy = 0;
			}
			mv.mc = mc.add(hud.inv());	// exactly back, or an odd height makes the camera creep
		}

		public void moved(MapView mv) {
			reset = true;
		}

		public void reset() {
			reset = true;
			xa = ya = 0;
			super.reset();
		}
	}

	static {
		camtypes.put("predict", PredictCam.class);
	}

	static class FixedCam extends DragCam {
		public final Coord border = new Coord(250, 150);
		private Coord off = Coord.z;
		private boolean setoff = false;

		public void setpos(MapView mv, Gob player, Coord sz) {
			if (setoff) {
				borderize(mv, player, sz, border);
				off = mv.mc.add(player.position().inv());
				setoff = false;
			}
			mv.mc = player.position().add(off);
		}

		public void moved(MapView mv) {
			setoff = true;
		}

		public void reset() {
			off = Coord.z;
			panx = pany = 0;
		}
	}

	static {
		camtypes.put("fixed", FixedCam.class);
	}

	/** The fixed camera, but following to the screen pixel, where that one goes by whole map units. */
	static class SmoothCam extends DragCam {
		public final Coord border = new Coord(250, 150);
		private double offx, offy;	// from the player, in the pixels of m2s
		private boolean setoff = false;

		public boolean smooth() {
			return (true);
		}

		public void setpos(MapView mv, Gob player, Coord sz) {
			double[] p = player.place();
			double x = (p[0] - p[1]) * 2, y = p[0] + p[1];	// m2s, unrounded
			if (setoff) {
				borderize(mv, player, sz, border);
				Coord at = m2s(mv.mc);
				offx = at.x + panx - x;
				offy = at.y + pany - y;
				setoff = false;
			}
			lookat(mv, x + offx, y + offy);
		}

		public void moved(MapView mv) {
			setoff = true;
		}

		public void reset() {
			offx = offy = 0;
			panx = pany = 0;
		}
	}

	static {
		camtypes.put("smooth", SmoothCam.class);
	}

	/** The smooth camera, but the server's corrections are jumps, not glided over (the user, 2027-01-02). */
	static class SmoothJumpCam extends SmoothCam {
		public boolean easesCorrections() {
			return (false);
		}
	}

	static {
		camtypes.put("smoothnoglide", SmoothJumpCam.class);
	}

	static class CakeCam extends Camera {
		private Coord border = new Coord(250, 150);
		private Coord size, center, diff;

		public void setpos(MapView mv, Gob player, Coord sz) {
			if (size == null || !size.equals(sz)) {
				size = new Coord(sz);
				center = size.div(2);
				diff = room(size, border);
			}
			if (player != null && mv.pmousepos != null)
				mv.mc = player.position().sub(
						s2m(center.sub(mv.rawmouse.div(mv.getScale())).mul(diff).div(center)));
		}
	}

	static {
		camtypes.put("cake", CakeCam.class);
	}

	static class FixedCakeCam extends DragCam {
		public final Coord border = new Coord(250, 150);
		private Coord size, center, diff;
		private boolean setoff = false;
		private double offx, offy;	// from the player, in map units
		private double curx, cury;	// unrounded, or small steps at high frame rates would be lost
		private long last = System.currentTimeMillis();
		private double vel = 0.2;	// the share of the way to go in 20 ms

		public FixedCakeCam(double vel) {
			this.vel = Math.min(1.0, Math.max(0.1, vel));
		}

		public FixedCakeCam(String... args) {
			this(args.length < 1 ? 0.2 : Double.parseDouble(args[0]));
		}

		public void setpos(MapView mv, Gob player, Coord sz) {
			if (setoff) {
				borderize(mv, player, sz, border);
				Coord d = mv.mc.sub(player.position());
				offx = d.x + panx / 4 + pany / 2;	// with what a drag left over
				offy = d.y + pany / 2 - panx / 4;
				setoff = false;
			}
			double tx = offx, ty = offy;
			Coord at = mv.rawmouse, win = MainFrame.getInnerSize();
			int hud = (mv.ui.slenhud == null) ? 0 : mv.ui.slenhud.foldheight();
			// in window pixels, as a zoomed out view has pixels that the mouse can't point at
			if (at.x == 0 || at.x == win.x - 1 || at.y == 0 || at.y == win.y - hud - 1) {
				if (size == null || !size.equals(sz)) {
					size = new Coord(sz);
					center = size.div(2);
					diff = room(size, border);
				}
				Coord m = at.div(mv.getScale());	// in the view, whatever the map is shifted by
				Coord to = s2m(center.sub(m).mul(diff).div(center));
				tx = -to.x;
				ty = -to.y;
			}
			long now = System.currentTimeMillis();
			double part = 1 - Math.pow(1 - vel, (now - last) / 20.0);
			last = now;
			curx += (tx - curx) * part;
			cury += (ty - cury) * part;
			double x = player.position().x + curx, y = player.position().y + cury;
			lookat(mv, (x - y) * 2, x + y);
		}

		public void moved(MapView mv) {
			setoff = true;
		}

		public void reset() {
			offx = offy = 0;
			panx = pany = 0;
		}
	}

	static {
		camtypes.put("fixedcake", FixedCakeCam.class);
	}

	@SuppressWarnings("serial")
	private class Loading extends Exception {
	}

	private static Camera makecam(Class<? extends Camera> ct, String... args)
			throws ClassNotFoundException {
		try {
			try {
				Constructor<? extends Camera> cons = ct
						.getConstructor(String[].class);
				return (cons.newInstance(new Object[] { args }));
			} catch (IllegalAccessException e) {
			} catch (NoSuchMethodException e) {
			}
			try {
				return (ct.newInstance());
			} catch (IllegalAccessException e) {
			}
		} catch (InstantiationException e) {
			throw (new Error(e));
		} catch (InvocationTargetException e) {
			if (e.getCause() instanceof RuntimeException)
				throw ((RuntimeException) e.getCause());
			throw (new RuntimeException(e));
		}
		throw (new ClassNotFoundException(
				"No valid constructor found for camera " + ct.getName()));
	}

	private static Camera restorecam() {
		Class<? extends Camera> ct = camtypes.get(Utils.getpref("defcam",
				"fixed"));
		if (ct == null)
			return (new FixedCam());
		String[] args = (String[]) Utils.deserialize(Utils.getprefb("camargs",
				null));
		if (args == null)
			args = new String[0];
		try {
			return (makecam(ct, args));
		} catch (ClassNotFoundException e) {
			return (new BorderCam());
		}
	}

	public MapView(Coord c, Coord sz, Widget parent, Coord mc, int playergob) {
		super(c, sz, parent);
		isui = false;
		this.mc = mc;
		this.playergob = playergob;
		this.cam = restorecam();
		setcanfocus(true);
		glob = ui.sess.glob;
		map = glob.map;
		mask = new ILM(MainFrame.getScreenSize(), glob.oc);
		radiuses = new HashMap<String, Integer>();
		terobjradiuses = new HashMap<String, Integer>();
		radiuses.put("gfx/terobjs/mining/minesupport", 100);
		radiuses.put("gfx/terobjs/bhive", 150);

	}

	public void resetcam() {
		if (cam != null) {
			cam.reset();
		}
	}

	public int getTileFix(Coord tileCoord) {
		int r = map.gettilen(tileCoord);
		return r;
	}

	public static Coord m2s(Coord c) {
		return (new Coord((c.x * 2) - (c.y * 2), c.x + c.y));
	}

	public static Coord s2m(Coord c) {
		return (new Coord((c.x / 4) + (c.y / 2), (c.y / 2) - (c.x / 4)));
	}

	/* Screen to map for placing freely: s2m rounds x and y separately, so they always come out
	 * both odd or both even and half the spots can never be reached (a house then often could not
	 * line up with the tiles). This rounds once, and reaches every spot. */
	public static Coord s2mExact(Coord c) {
		return (new Coord((int) Math.floor((c.x + 2 * c.y) / 4.0), (int) Math.floor((2 * c.y - c.x) / 4.0)));
	}

	static Coord viewoffset(Coord sz, Coord vc) {
		return (m2s(vc).inv().add(sz.div(2)));
	}

	public void grab(Grabber grab) {
		this.grab = grab;
	}

	/** Has a window the clicks on the ground? */
	public boolean grabbed() {
		return grab != null;
	}

	public void release(Grabber grab) {
		if (this.grab == grab)
			this.grab = null;
	}

	/** What is at this point of the view: what has a sprite there, else a hidden object by its box. */
	public Gob gobatpos(Coord c) {
		Gob gob = spriteatpos(c);
		return (gob != null) ? gob : boxatpos(c);
	}

	Gob spriteatpos(Coord c) {
		for (Sprite.Part d : obscured) {
			Gob gob = (Gob) d.owner;
			if (gob == null)
				continue;
			if (d.checkhit(c.add(drawnsc(gob).inv()).add(gob.drawoff().inv())))   // (where it is drawn: a pulled cart is drawn behind its puller, off its own spot)
				return (gob);
		}
		for (Sprite.Part d : clickable) {
			Gob gob = (Gob) d.owner;
			if (gob == null)
				continue;
			if (d.checkhit(c.add(drawnsc(gob).inv()).add(gob.drawoff().inv())))   // (where it is drawn: a pulled cart is drawn behind its puller, off its own spot)
				return (gob);
		}
		return (null);
	}

	/**
	 * The boxes of a hidden object (Hide tab), as {corner, size} in map units. It has no sprites
	 * (Gob.drawsetup), so these are both what is drawn of it and what is clicked.
	 */
	private static List<Coord[]> hideboxes(Gob gob) {
		Resource res = gob.hide ? gob.getres() : null;
		if (res == null || res.skiphighlight)
			return Collections.emptyList();
		List<Coord[]> boxes = new ArrayList<Coord[]>(2);
		if (res.name.contains("gfx/arch/sign"))
			boxes.add(new Coord[] { gob.position(), new Coord(2, 2) });
		Resource.Neg neg = gob.getneg();
		if (neg != null && neg.bs.x > 0 && neg.bs.y > 0)
			boxes.add(new Coord[] { gob.position().add(neg.bc), neg.bs });
		return boxes;
	}

	/** The hidden object with a box on screen at this point of the view, the frontmost if several, or null. */
	private Gob boxatpos(Coord c) {
		if (!Config.showHidden || !Config.hide || !ui.account.render
				|| !c.isect(new Coord(-BLEED, -BLEED), sz.add(2 * BLEED, 2 * BLEED)))
			return null;
		Coord at = s2mExact(c.add(viewoffset(sz, mc).inv()));
		Gob front = null;
		int depth = 0;
		synchronized (glob.oc) {
			for (Gob gob : glob.oc) {
				if (ui.modctrl && gob.id == 0 || KerriUtils.iObj.contains(gob.id))
					continue;	// drawmap gives these no sprites either: clicks go through them
				for (Coord[] box : hideboxes(gob)) {
					Coord p = gob.position();
					if (at.isect(box[0], box[1]) && (front == null || p.x + p.y > depth)) {
						front = gob;
						depth = p.x + p.y;	// how low on the screen it stands, as sprites are sorted
					}
				}
			}
		}
		return front;
	}

	/** Whose aura circle takes a right click here: from a hidden object's box or the ground, not from a sprite. */
	Gob auraatpos(Coord c) {
		return (auraClicks() && spriteatpos(c) == null) ? Auras.at(this, c, circled) : null;
	}

	/**
	 * Loontick's pathfinder (from his Union client; pathfinder by Xcom). With the
	 * Pathfinder button ON, or Ctrl+Shift held, a click walks around obstacles:
	 * left-click the ground to walk there, right-click an object to walk to it and
	 * right-click it, Ctrl+Right-click an object to walk to it and lift it, an action
	 * tool (Dig, Mine, Carry...) walks there first, and so does using a held item
	 * (button 10). Returns true when it took the click.
	 */
	/** Close enough (3 tiles, in map units) that a clear straight walk beats planning a path. */
	private static final int DIRECT_RANGE = 33;

	/**
	 * Should a click on this object go straight to the server instead of through the pathfinder?
	 * Yes while sitting (a chair: feasting at its table, which the pathfinder would stand you up
	 * for), and when it is close with nothing in the way in a straight line (planning a whole
	 * path there only made it slow).
	 */
	private boolean directClick(Gob hit) {
		try {
			Gob me = ui.m_util.getPlayerGob();
			if (me == null || hit == null) return false;
			Layered l = me.getattr(Layered.class);
			if (l != null && l.containsLayerName("gfx/borka/body/sitting")) return true;
			Coord a = me.getc(), b = hit.getc();
			if (a == null || b == null || a.dist(b) > DIRECT_RANGE) return false;
			return ui.m_util.freePath(a, b, false);
		} catch (RuntimeException e) {
			return false;
		}
	}

	public boolean pathfinder(int button, Gob hit, Coord c, int modflag){
		// a plain right-click (or using the held item) on an object: straight to the server when
		// sitting, or when it is close and nothing is in the way (directClick)
		if ((ui.modflags() == 3 || Config.pathfinder) && hit != null && plob == null
				&& ui.menugrid.pathfindAction == null
				&& ((button == 3 && modflag == 0 && !ui.m_util.checkPlayerCarry()) || button == 10)
				&& directClick(hit)) {
			if (walk != null) {
				walk.stopPF();
				PathWalker old = walk;
				if (old.isAlive() && old != Thread.currentThread()) {
					try { old.join(1000); } catch (InterruptedException e) { }
				}
			}
			return false;
		}
		
		if (ui.menugrid.pathfindAction != null && Config.pathfinder) {
			if (!ui.m_util.getCursor().endsWith("arw")) {
				wdgmsg("click", JSBotUtils.getCenterScreenCoord(), ui.m_util.getPlayerCoord(), 3, 0);
			}
		}
		
		if((ui.modflags() == 3 || Config.pathfinder) && (button == 1 || button == 3 || button == 10)){
			if(walk != null) {
				walk.stopPF();
				// wait (up to a second) until the old walk has really stopped, so it cannot
				// miss the stop and keep walking alongside the new one
				PathWalker old = walk;
				if (old.isAlive() && old != Thread.currentThread()) {
					try { old.join(1000); } catch (InterruptedException e) { }
				}
			}
			
			ui.m_util.wait(60);
			
			if((button == 1 || button == 3) && plob != null ){
				Gob plb = null;
				for(Gob g : plob) plb = g;
				
				if(button == 3){
					wdgmsg("place", plb.rc, button, modflag);
					return true;
				}
				
				startWalk(new PathWalker(ui.m_util, plb.rc));
				walk.m_surfaceGob = plb;
				walk.m_place = true;
				walk.m_dropType = 2;
				walk.start();
			}else if((button == 1 || button == 3) && ui.menugrid.pathfindAction != null ){
				if(button == 3){
					wdgmsg("click", Coord.z, Coord.z, 3, 0);
					ui.menugrid.pathfindAction = null;
					return true;
				}
				
				if(hit != null){
					startWalk(new PathWalker(ui.m_util, hit));
					walk.m_action = ui.menugrid.pathfindAction;
					walk.start();
					ui.menugrid.pathfindAction = null;
				}else{
					startWalk(new PathWalker(ui.m_util, mousepos));
					walk.m_action = ui.menugrid.pathfindAction;
					walk.start();
				}
			}else if(button == 1){
				startWalk(new PathWalker(ui.m_util, mousepos));
				walk.start();
			}else if(button == 3 && hit != null && !ui.m_util.checkPlayerCarry() && ui.modflags() == 2){
				wdgmsg("click", Coord.z, Coord.z, 3, 0);
				startWalk(new PathWalker(ui.m_util, hit));
				walk.m_action = new String[]{"carry"};
				walk.start();
				ui.menugrid.pathfindAction = null;
			}else if(button == 3 && hit != null){
				startWalk(new PathWalker(ui.m_util, hit));
				walk.start();
			}else if(button == 3 && ui.m_util.checkPlayerCarry() ){
				Gob lifted = ui.m_util.getPlayerLiftedObject();
				startWalk(new PathWalker( ui.m_util, ui.modshift?tilify(mousepos):mousepos));
				walk.m_surfaceGob = lifted;
				walk.m_dropType = 3;
				walk.start();
			}else if(button == 10 && hit != null){
				startWalk(new PathWalker(ui.m_util, hit));
				walk.m_modflag = modflag;
				walk.m_itemAction = true;
				walk.start();
			}else if(button == 10){
				startWalk(new PathWalker(ui.m_util, c));
				walk.m_modflag = modflag;
				walk.m_itemAction = true;
				walk.start();
			}else if(button == 3){
				wdgmsg("click", Coord.z, Coord.z, 3, 0);
			}
			
			return true;
		}else if((button == 1 || button == 3) && (!ui.modshift || !ui.modmeta)){
			if(walk != null) walk.stopPF();
			walk = null;
		}
		ui.menugrid.pathfindAction = null;
		
		return false;
	}

	/** Marks the pathfinder as running and makes w the walk in progress (not started yet). */
	public void startWalk(PathWalker w) {
		ui.m_util.PFrunning = true;
		ui.m_util.pathing = true;
		ui.m_util.stop = false;
		walk = w;
	}

	/** Sitting in a boat (the pathfinder leaves Ctrl+Left-click alone then). */
	boolean boatTest(){
		Gob boat = ui.m_util.findClosestObject("boat");
		Gob player = ui.m_util.getPlayerGob();
		if(boat == null || player == null) return false;
		return (ui.m_util.checkPlayerSitting() && player.getc().equals(boat.getc()) );
	}

	/**
	 * Not while a right click on the ground means something else: put down, cancel, memorize the land (Ctrl,
	 * unless that takes the first option of a menu: then the click is for the thing in the circle).
	 */
	private boolean auraClicks() {
		int mod = this.ui.modflags();
		return (mod == 0 || mod == 1 || mod == 3 || mod == 2 && Config.ctrlFirstOption) && this.plob == null && this.ui.menugrid.pathfindAction == null && this.ui.root.cursor != null && this.ui.root.cursor.name.endsWith("/arw") && this.ui.m_util.getPlayerGob() != null && !this.ui.m_util.checkPlayerCarry();
	}

	// ---- holding the left button ---------------------------------------------------------

	/** A press counts as holding only after this long, so that a quick click stays one. */
	private static final int HOLD_DELAY = 150;
	private boolean holding = false;
	private volatile boolean overruled;	// something else has told the character what to do
	private PathWalker holdPath;		// the pathfinder's, when the press started one
	private Coord holdSent;			// where the last walk went
	private long holdDue;
	private int holdFocus;			// HavenPanel.focusLosses at the press
	private Item holdItem;			// on the cursor meanwhile (see walkWithItem), or null

	/** Is a left click on the ground a walk now, and not a part of placing or selecting something? */
	private boolean walkMode() {
		return plob == null && grab == null && !objectSelecting && ui.menugrid.pathfindAction == null
				&& ui.root.cursor != null && ui.root.cursor.name.endsWith("/arw");
	}

	/** With these modifiers (as UI.modflags), does a left click in the world walk, and not drop the item on the cursor? */
	private static boolean itemWalks(int mod) {
		return Config.altDrop ? (mod & 4) == 0 : Config.altWalk && mod == 4;
	}

	/** A plain left press: held on, it keeps walking toward the cursor (see tickHold). */
	private void hold(Coord at, Coord sent, Item item) {
		pmousepos = at;		// a click that brings the window to the front may come without a mouse move
		holdSent = sent;
		holdItem = item;
		holdPath = walk;
		holdDue = System.currentTimeMillis() + HOLD_DELAY;
		holdFocus = HavenPanel.focusLosses;
		overruled = false;
		holding = true;
		ui.grabmouse(this);	// to get the release also when it is over a window
	}

	void unhold() {
		if (!holding)
			return;
		holding = false;
		if (ui.grabbingmouse(this))
			ui.grabmouse(Errand.held(ui) == holdItem ? holdItem : null);	// a new item has taken it by itself
		holdItem = null;
	}

	/** For any other order to the character: walking on would undo it. */
	void overrule() {
		if (holding && Thread.currentThread() != holdPath)
			overruled = true;
	}

	private void tickHold() {
		if (!holding)
			return;
		if (overruled || !ui.grabbingmouse(this) || Account.hidden() || HavenPanel.focusLosses != holdFocus
				|| !walkMode() || Errand.current() != null || (walk != null && walk != holdPath)
				|| (holdItem != null && (!itemWalks(ui.modflags() & 4) || Errand.held(ui) != holdItem))) {
			unhold();
			return;
		}
		long now = System.currentTimeMillis();
		int mod = (holdItem != null) ? ui.modflags() & ~4 : ui.modflags();	// (Alt is as it should be, see above)
		if (now < holdDue || mod != 0 || !rawmouse.isect(Coord.z, MainFrame.getInnerSize()))
			return;
		if (walk != null) {		// the pathfinder makes way for walking straight
			walk.stopPF();
			walk = null;
		}
		Coord to = s2m(pmousepos.add(viewoffset(sz, mc).inv()));
		if (Config.assign_to_tile)
			to = tilify(to);
		if (to.equals(holdSent))
			return;
		holdDue = now + Config.holdWalkInterval;	// counted from a send, so a new target is not kept waiting
		holdSent = to;
		// past our own wdgmsg, which would take it for another order
		super.wdgmsg(this, "click", rawmouse, to, 1, 0);
	}

	/** A left click with an item on the cursor that is to stay there (see itemWalks): a plain walk there, also with an object under the mouse. */
	private void walkWithItem(Coord c0, Item item) {
		if (!walkMode())		// the click would do something else there; the item stays all the same
			return;
		setfocus(this);
		Errand.cancel();
		ui.firstOption.forget();
		rawmouse = c0;
		Coord c = toview(c0), sent = null;
		mousepos = s2m(c.add(viewoffset(sz, mc).inv()));	// for the pathfinder: the item has had the mouse moves
		if (!pathfinder(1, null, c, 0)) {
			Coord to = mousepos;
			if (cam == null || !cam.click(this, c0, to, 1))
				sent = clickGround(c0, to, 1, 0);
		}
		if (Config.holdToWalk)
			hold(c, sent, item);
	}

	/** Sends a click on the ground. Returns where it went. */
	private Coord clickGround(Coord c0, Coord mc, int button, int modflag) {
		glob.oc.movequeue.clear();
		if (Config.assign_to_tile)
			mc = tilify(mc);
		ui.m_util.forceStop();
		wdgmsg("click", c0, mc, button, modflag);
		return mc;
	}

	@Override
	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (msg.equals("click"))
			overrule();
		super.wdgmsg(sender, msg, args);
	}

	public boolean mousedown(Coord c, int button) {
		setfocus(this);
		if (button == 1 || button == 3) {
			Errand.cancel();
			ui.firstOption.forget();
		}
		if (button == 3) {
			ui.autoStore.rightClick();
		}
		Coord c0 = c;
		rawmouse = c;
		c = toview(c);
		Gob hit = gobatpos(c);
		if(objectSelecting)
		{
			objectUnderMouse = hit;
			objectSelecting = false;
			return true;
		}
		Coord mc = s2m(c.add(viewoffset(sz, this.mc).inv()));
		if (grab != null) {
			try {
				grab.mmousedown(mc, button);
				return true;
			} catch (GrabberException e) {
			}
		}

		Gob near = (button == 3) ? auraatpos(c) : null;
		if (near != null) {
			hit = near;
			mc = near.position();
		}

		if (button == 3 && ui.modflags() == 1 && plob == null && PickAll.wants(hit) && !ui.m_util.checkPlayerCarry()) {
			PickAll.pick(ui, hit);
			return true;
		}

		// before the pathfinder, which drops a pending action
		boolean holdable = button == 1 && Config.holdToWalk && ui.modflags() == 0 && walkMode();
		int modflag = ui.modflags();
		if(modflag == 5) modflag = 0; // (Loontick) Shift+Alt clicks count as plain clicks
		if(Config.landMemo && modflag == 2 && button == 3) modflag = 0; // "Disable Land Memorizing": Ctrl+Right-click counts as a plain right-click
		if (button != 1 || !ui.modctrl || !boatTest()) {
			if (hit != null && hit.resname().contains("gfx/terobjs/herbs/flotsam") && button == 3) {
				if (pathfinder(1, null, c, modflag)) {
					wdgmsg("click", c0, mc, button, ui.modflags(), hit.id, hit.position());
					return true;
				}
			} else if (pathfinder(button, hit, c, modflag)) {
				if (holdable)
					hold(c, null, null);
				return true;
			}
		}

		// "Enable Ctrl Lift" (Loontick): Ctrl+Right-click an object lifts it.
		boolean liftClick = false;
		if(hit != null && ui.modflags() == 2 && button == 3 && Config.enableLiftClick){
			liftClick = true;
			ui.menugrid.wdgmsg("act", "carry");
			wdgmsg("click", c0, mc, 1, 1, hit.id, hit.getc());
			wdgmsg("click", new Coord(0, 0), mousepos, 3, 0);
			return(true);
		}

		if ((cam != null) && cam.click(this, c0, mc, button)) {
			/* Nothing */
		} else if (plob != null) {
			Gob gob = null;
			for (Gob g : plob)
				gob = g;
			ui.m_util.forceStop();
			wdgmsg("place", gob.rc, button, modflag);
		} else {
			if (button == 1 && ui.modctrl && ui.modmeta) {
				KerriUtils.addOL(hit);
			}
			if (hit == null) {
				if (button == 1 && modflag == 1) {
					glob.oc.enqueue(mc);
					glob.oc.checkqueue();
				} else {
					mc = clickGround(c0, mc, button, modflag);
				}
			} else {
				// option
				if (ui.modmeta && Config.objectBlink)
					ui.chat.getawnd().wdgmsg("msg", "@$[" + hit.id + "]");
				if (Config.assign_to_tile) {
					mc = tilify(mc);
				}
				ui.m_util.forceStop();
				if (button == 3 && ui.firstOption.click(true))
					modflag = 0;			// for the server a plain right click
				wdgmsg("click", c0, mc, button, modflag, hit.id,
						hit.position());
			}

			if(liftClick){
				Gob player = glob.oc.getgob(playergob);
				if(player != null)wdgmsg("click", new Coord(0, 0), player.getc(), 3, 0);
			}
		}
		if (holdable)
			hold(c, mc, null);
		return (true);
	}

	public boolean mouseup(Coord c, int button) {
		if (button == 1)
			unhold();
		Coord c0 = c;
		rawmouse = c;
		c = toview(c);
		Coord mc = s2m(c.add(viewoffset(sz, this.mc).inv()));
		if (grab != null) {
			try {
				grab.mmouseup(mc, button);
				return (true);
			} catch (GrabberException e) {
			}
		}
		if ((cam != null) && cam.release(this, c0, mc, button)) {
			return (true);
		} else {
			return (true);
		}
	}

	public void mousemove(Coord c) {
		Item item = holdItem;
		if (item != null)
			item.c = ui.mc.add(item.doff.inv());	// it has lent us the mouse
		Coord c0 = c;
		rawmouse = c;
		c = toview(c);
		this.pmousepos = c;
		Coord mc = s2m(c.add(viewoffset(sz, this.mc).inv()));
		this.mousepos = mc;
		mouseAtTile = tilify(mousepos);
		Collection<Gob> plob = this.plob;
		if (cam != null)
			cam.move(this, c0, mc);

		if (grab != null) {
			try {
				grab.mmousemove(mc);
				return;
			} catch (GrabberException e) {
			}
		}
		if (plob != null) {
			Gob gob = null;
			for (Gob g : plob)
				gob = g;
			boolean plontile = this.plontile ^ ui.modshift;
			gob.move(plontile ? tilify(mc) : s2mExact(c.add(viewoffset(sz, this.mc).inv())));
		}
		if(pmousepos != null)
			objectUnderMouse = gobatpos(c);
		else
			objectUnderMouse = null;
		if(objectUnderMouse == null) {
			tip = null;
			tips = null;
		} else if(objectUnderMouse != null && ui.modshift){
			String s;
			s = "Res found on gob " + objectUnderMouse.id;
			String names[] = objectUnderMouse.resnames();
			if(names.length > 0){
				for(String name : names){
					if(name.contains("gfx/borka")){
						name = name.replace("gfx/borka/","");
						if(name.contains("/"))
							name = name.substring(0,name.indexOf("/"));
						if(name.equals("body") || name.startsWith("hair") || s.contains(name))
							continue;
					}
					s += "\n"+name;
				}
			}

			if(tip == null || !tips.equals(s)){
				tips = s;
				tip = null;
				tooltip(null,false);
			}
		} 
	}
	
	String tips;
	Text tip = null;
	public Object tooltip(Coord c,boolean again){
		if(tip != null)
			return(tip);
		if(tips != null && !tips.equals("")){
			tip = RichText.render(tips,200);
		}
		return(tip);
	}

	public boolean mousewheel(Coord c, int amount) {
		if (!Config.zoom)
			return false;
		si = Math.min(scales.length - 1, Math.max(0, si - amount));	// glide() goes there
		return (true);
	}

	public void move(Coord mc) {
		this.mc = mc;
	}

	public static Coord tilify(Coord c) {
		c = c.div(tileSize);
		c = c.mul(tileSize);
		c = c.add(tileSize.div(2));
		return (c);
	}
	
	public static Coord tilefy_ns(Coord c) {
		c = c.div(tileSize);
		c = c.mul(tileSize);
		return (c);
	}

	private void unflashol() {
		for (int i = 0; i < visol.length; i++) {
			if ((olflash & (1 << i)) != 0)
				visol[i]--;
		}
		olflash = 0;
		olftimer = 0;
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "move") {
			move((Coord) args[0]);
			if (cam != null) {
				cam.panx = cam.pany = 0;
				cam.moved(this);
			}
		} else if (msg == "flashol") {
			unflashol();
			olflash = (Integer) args[0];
			for (int i = 0; i < visol.length; i++) {
				if ((olflash & (1 << i)) != 0)
					visol[i]++;
			}
			olftimer = System.currentTimeMillis() + (Integer) args[1];
		} else if (msg == "place") {
			Collection<Gob> plob = this.plob;
			if (plob != null) {
				this.plob = null;
				glob.oc.lrem(plob);
			}
			plob = new LinkedList<Gob>();
			plontile = (Integer) args[2] != 0;
			Gob gob = new Gob(glob, plontile ? tilify(mousepos) : mousepos);
			Resource res = Resource.load((String) args[0], (Integer) args[1]);
			gob.setattr(new ResDrawable(gob, res));
			plob.add(gob);
			glob.oc.ladd(plob);
			if (args.length > 3) {
				plrad = (Integer) args[3];
				radiuses.put(res.name, plrad);
				if (res.name.equals("gfx/terobjs/bhive"))
					radiuses.put("gfx/terobjs/bhived", plrad);
			}
			this.plob = plob;
		} else if (msg == "steer") {			// driving a wagon: the path line is its ox's (the server, 2027-01-01)
			steergob = (Integer) args[0];
		} else if (msg == "unplace") {
			if (plob != null)
				glob.oc.lrem(plob);
			plob = null;
			plrad = 0;
		} else if (msg == "polowner") {
			String o = ((String) args[0]).intern();
			if (o != polowner) {
				if (o.length() == 0) {
					if (this.polowner != null)
						this.polownert = polownertf.render("Leaving "
								+ this.polowner);
					this.polowner = null;
				} else {
					this.polowner = o;
					this.polownert = polownertf.render("Entering " + o);
				}
				this.polchtm = System.currentTimeMillis();
			}
		} else {
			super.uimsg(msg, args);
		}
	}

	public void enol(int... overlays) {
		for (int ol : overlays)
			visol[ol]++;
	}

	public void disol(int... overlays) {
		for (int ol : overlays)
			visol[ol]--;
	}

	@SuppressWarnings("unused")
	public int gettilen(Coord tc) {
		int r = map.gettilen(tc);
		return (r);
	}

	private int getol(Coord tc) throws Loading {
		int ol = map.getol(tc);
		if (ol == -1)
			throw (new Loading());
		return (ol);
	}

	private void drawtile(Coord tc, Coord sc) {
		Tile t = map.getground(tc);
		if (t == null)
			return;		// (not loaded yet)
		ground.add(t.tex(), sc, 0);
		Tile[] edges = Config.tileAA ? map.gettrans(tc) : null;
		if (edges != null) {
			for (int i = 0; i < edges.length; i++)
				ground.add(edges[i].tex(), sc, i + 1);
		}
	}

	// JSBot
	public void map_move(int obj_id, Coord offset) {
		Coord oc, sc;
		int btn = 1;
		int modflags = 0;
		Gob gob;
		synchronized (glob.oc) {
			gob = glob.oc.getgob(obj_id);
		}
		if (gob == null)
			return;
		sc = new Coord((int) Math.round(Math.random() * 200 + sz.x / 2 - 100),
				(int) Math.round(Math.random() * 200 + sz.y / 2 - 100));
		oc = gob.position();
		oc = oc.add(offset);
		wdgmsg("click", sc, oc, btn, modflags, obj_id, oc);
	}

	public void map_move_step(int x, int y) {
		Gob pgob;
		int btn = 1;
		int modflags = 0;
		synchronized (glob.oc) {
			pgob = glob.oc.getgob(playergob);
		}
		if (pgob == null)
			return;
		Coord mc = tilify(pgob.position());
		Coord offset = new Coord(x, y).mul(tileSize);
		mc = mc.add(offset);
		wdgmsg("click", JSBotUtils.getCenterScreenCoord(), mc, btn, modflags);
	}

	public void map_place(int x, int y, int btn, int mod) {
		if (plob != null) {
			Gob pgob;
			synchronized (glob.oc) {
				pgob = glob.oc.getgob(playergob);
			}
			if (pgob == null)
				return;
			Coord mc = tilify(pgob.position());
			Coord offset = new Coord(x, y).mul(tileSize);
			mc = mc.add(offset);
			wdgmsg("place", mc, btn, mod);
		}
	}

	public void map_click(int x, int y, int btn, int mod) {
		Gob pgob;
		synchronized (glob.oc) {
			pgob = glob.oc.getgob(playergob);
		}
		if (pgob == null)
			return;
		Coord mc = tilify(pgob.position());
		Coord offset = new Coord(x, y).mul(tileSize);
		mc = mc.add(offset);
		wdgmsg("click", JSBotUtils.getCenterScreenCoord(), mc, btn, mod);
	}
	
	public void map_click_ntf(int x, int y, int btn, int mod) {
		Gob pgob;
		synchronized (glob.oc) {
			pgob = glob.oc.getgob(playergob);
		}
		if (pgob == null)
			return;
		Coord mc = pgob.position();
		Coord offset = new Coord(x, y).mul(tileSize);
		mc = mc.add(offset);
		wdgmsg("click", JSBotUtils.getCenterScreenCoord(), mc, btn, mod);
	}

	public void map_abs_click(int x, int y, int btn, int mod) {
		Coord mc = new Coord(x, y);
		wdgmsg("click", JSBotUtils.getCenterScreenCoord(), mc, btn, mod);
	}

	public void map_interact_click(int x, int y, int mod) {
		Gob pgob;
		synchronized (glob.oc) {
			pgob = glob.oc.getgob(playergob);
		}
		if (pgob == null)
			return;
		Coord mc = tilify(pgob.position());
		Coord offset = new Coord(x, y).mul(tileSize);
		mc = mc.add(offset);
		wdgmsg("itemact", JSBotUtils.getCenterScreenCoord(), mc, mod);
	}

	public void map_abs_interact_click(int x, int y, int mod) {
		Gob pgob;
		synchronized (glob.oc) {
			pgob = glob.oc.getgob(playergob);
		}
		if (pgob == null)
			return;
		Coord mc = new Coord(x, y);
		wdgmsg("itemact", JSBotUtils.getCenterScreenCoord(), mc, mod);
	}

	public void map_interact_click(int id, int mod) {
		Gob pgob, gob;
		synchronized (glob.oc) {
			pgob = glob.oc.getgob(playergob);
			gob = glob.oc.getgob(id);
		}
		if (pgob == null || gob == null)
			return;
		Coord mc = gob.position();
		wdgmsg("itemact", JSBotUtils.getCenterScreenCoord(), mc, mod, id, mc);
	}

	public void drop_thing(int mod) {
		wdgmsg("drop", mod);
	}

	private void drawol(GOut g, Coord tc, Coord sc) {
		int ol;
		int i;
		double w = 2;

		try {
			ol = getol(tc);

			if (ol == 0)
				return;
			Coord c1 = sc;
			Coord c2 = sc.add(m2s(new Coord(0, tileSize.y)));
			Coord c3 = sc.add(m2s(new Coord(tileSize.x, tileSize.y)));
			Coord c4 = sc.add(m2s(new Coord(tileSize.x, 0)));
			for (i = 0; i < olc.length; i++) {
				if (olc[i] == null)
					continue;
				if (((ol & (1 << i)) == 0) || (visol[i] < 1))
					continue;
				Color fc = new Color(olc[i].getRed(), olc[i].getGreen(),
						olc[i].getBlue(), 32);
				g.chcolor(fc);
				g.frect(c1, c2, c3, c4);
				if (((ol & ~getol(tc.add(new Coord(-1, 0)))) & (1 << i)) != 0) {
					g.chcolor(olc[i]);
					g.line(c2, c1, w);
				}
				if (((ol & ~getol(tc.add(new Coord(0, -1)))) & (1 << i)) != 0) {
					g.chcolor(olc[i]);
					g.line(c1.add(1, 0), c4.add(1, 0), w);
				}
				if (((ol & ~getol(tc.add(new Coord(1, 0)))) & (1 << i)) != 0) {
					g.chcolor(olc[i]);
					g.line(c4.add(1, 0), c3.add(1, 0), w);
				}
				if (((ol & ~getol(tc.add(new Coord(0, 1)))) & (1 << i)) != 0) {
					g.chcolor(olc[i]);
					g.line(c3, c2, w);
				}
			}
			g.chcolor(Color.WHITE);
		} catch (Loading e) {
		}
	}

	void drawradius(GOut g, Coord c, int radius) {
		g.fellipse(c, new Coord((int) (radius * 4 * Math.sqrt(0.5)),
				(int) (radius * 2 * Math.sqrt(0.5))));
	}

	private void drawPlaceObjectEffect(GOut g) {
		if (plob == null)
			return;
		Gob gob = null;
		for (Gob tg : plob)
			gob = tg;
		if (gob.sc == null)
			return;
		if (plrad > 0) {
			String name = gob.resname();
			g.chcolor(0, 0, 0, 32);
			synchronized (glob.oc) {
				for (Gob tg : glob.oc)
					if ((tg.sc != null) && (tg.resname() == name))
						drawradius(g, tg.sc, plrad);
			}
			g.chcolor();
		}
	}

	private void drawObjectRadius(GOut g) {
		String name;
		g.chcolor(0, 255, 0, 32);
		synchronized (glob.oc) {
			for (Gob tg : glob.oc) {
				name = tg.resname();
				if (radiuses.containsKey(name) && (tg.sc != null)) {
					drawradius(g, tg.sc, radiuses.get(name));
				}
			}
		}
		g.chcolor();
	}

	/* Ender's beasts: the animal, its minimap picture and its colour (haven.ini's colour wins when listed there). */
	private static final String[][] BEASTS = {
		{"kritter/aurochs", "mmap/aurochs", "0x7BAF8E"},
		{"kritter/bear", "mmap/bear", "0xff797c"},
		{"kritter/boar", "mmap/boar", "0xff797c"},
		{"kritter/deer", "mmap/deer", "0x7BAF8E"},
		{"kritter/fox", "mmap/fox", "0xAF8E5B"},
		{"kritter/hare", "mmap/rabbit", "0x8E8E8E"},
		{"kritter/mufflon", "mmap/mouflon", "0x7BAF8E"},	// (spelled so by the game)
		{"kritter/wolf", "mmap/wolf", "0xff797c"},
	};

	/** What else gets a picture on the map when it is highlighted, but no ring in the world. */
	private static final String[][] SMALL = {
		{"kritter/hen/chick", "gfx/invobjs/chick"},
		{"kritter/hen/rooster", "gfx/invobjs/cock"},
		{"kritter/hen", "gfx/invobjs/chicken"},
		{"kritter/frog", "gfx/invobjs/frog"},
		{"kritter/dragonfly", "gfx/invobjs/dragonfly-emerald"},
		{"kritter/moth", "gfx/invobjs/silkmoth"},
		{"kritter/ladybug", "gfx/invobjs/ladybug"},
		{"kritter/rat", "gfx/invobjs/rat"},
		{"kritter/boat", "paginae/build/rowboat"},
	};

	private static String picture(String name) {
		String[] b = beast(name);
		if (b != null) return b[1];
		if (deadBody(name)) return null;
		for (String[] s : SMALL)
			if (name.contains(s[0])) return s[1];
		return null;
	}

	/** The name to look for in the highlights: dragonflies and moths have the shadow of a rat as first picture. */
	private static String kind(Gob g, String name) {
		if (!name.contains("kritter/rat")) return name;
		for (String n : g.resnames())
			if (n.contains("kritter/dragonfly") || n.contains("kritter/moth") || n.contains("kritter/ladybug")) return n;
		return name;
	}

	/**
	 * True for a dead animal's body (no map icon, no danger ring): its picture is the animal's cdv,
	 * or for the fox its dead / skinned / bone pictures (players saw dead foxes on the map, 2026-12-13).
	 */
	static boolean deadBody(String name) {
		int k = name.indexOf("kritter/");
		if (k < 0) return false;
		int slash = name.indexOf('/', k + 8);
		if (slash < 0) return false;
		String part = name.substring(slash + 1);
		return part.startsWith("cdv") || part.startsWith("dead") || part.startsWith("skinned") || part.startsWith("bone")
				|| part.endsWith("-dead");
	}

	/**
	 * Where to put something's mark on the map: where it is drawn. Something carried, or riding in
	 * a boat, is drawn on whoever carries it, but its own spot stays where it was picked up, so its
	 * mark would stay behind (players saw it, 2026-12-13).
	 */
	static Coord mapAt(Gob g) {
		return (g.position());	// (where it is now, also part way along a walk or a flight: rc is only where its last move began; the user 2026-12-28)
	}

	private Gob lit = null;			// the mouse is in its circle

	private static String[] beast(String name) {
		if (deadBody(name)) return null;
		for (String[] b : BEASTS)
			if (name.contains(b[0])) return b;
		return null;
	}

	private static Color beastColor(String[] b) {
		for (Pair<String, Color> pp : Config.minimap_highlights)
			if (pp.fst.equals(b[0])) return pp.snd;
		return Color.decode(b[2]);
	}

	private void drawBeastRadius(GOut g) {
		synchronized (glob.oc) {
			for (Gob tg : glob.oc) {
				if (tg.sc == null) continue;
				String[] b = beast(tg.resname());
				if (b == null) continue;
				Color c = beastColor(b);
				g.chcolor(c.getRed(), c.getGreen(), c.getBlue(), 96);
				nudge(g, tg);
				drawradius(g, tg.sc, 100);
			}
		}
		nudge(g, null);
		g.chcolor();
	}

	/* A herb's minimap icon: its inventory picture (gfx/terobjs/herbs/x -> gfx/invobjs/herbs/x),
	 * but for those whose picture lives elsewhere. */
	private static String herbIcon(String name) {
		if (name.contains("mussel")) return name.replace("terobjs/herbs", "invobjs");     // gfx/invobjs/mussel
		if (name.endsWith("/seaoyster")) return "gfx/invobjs/seaoyster";                  // (Sea Oyster: the user, 2026-12-27)
		if (name.endsWith("/caveclay")) return "gfx/invobjs/clay-cave";
		if (name.endsWith("/grayclay")) return "gfx/invobjs/clay-gray";
		if (name.endsWith("/feldspar")) return "gfx/invobjs/stone-feldspar";
		return name.replace("terobjs", "invobjs");
	}

	/**
	 * A minimap icon for highlighted things that are neither one of Ender's beasts nor a herb (the
	 * user, 2026-12-28): ant hills (their mound: the client's own gfx/hud/mmap/anthill, as the hill's
	 * first picture is only its ants) and the small creatures, as their inventory pictures. Drawn as
	 * icons always, as the beasts are. Null for anything else.
	 */
	static String extraIcon(String name) {
		if (name.contains("terobjs/anthill")) return "gfx/hud/mmap/anthill";
		if (name.contains("kritter/ladybug")) return "gfx/invobjs/ladybug";
		if (name.contains("kritter/dragonfly")) return "gfx/invobjs/dragonfly-emerald";	// (the ruby looks the same)
		if (name.contains("kritter/moth")) return "gfx/invobjs/silkmoth";
		return null;
	}

	/** A raided ant hill (no ants come back to it): no mark, as a dead animal. */
	static boolean raidedHill(String name) { return name.contains("terobjs/anthill-r"); }

	/**
	 * Ways up and down: cave entrances and exits, mineholes and ladders. Always on the minimap (with
	 * "Show objects on minimap"), as their own picture in a grey circle, as Ender (the user, 2026-12-23).
	 */
	static boolean wayDown(String name) {
		return name.startsWith("gfx/terobjs/ridges/cavein") || name.startsWith("gfx/terobjs/ridges/caveout")
				|| name.equals("gfx/terobjs/mining/minehole") || name.equals("gfx/terobjs/mining/ladder");
	}
	static final Color WAY_COLOUR = Color.GRAY;

	/**
	 * What one kind of object (by its resource name) is for the minimap and the alerts: the highlights
	 * it matches (Config.minimap_highlights) and what each shows, worked out once per kind rather
	 * than every frame for every object.
	 */
	private static final class Look {
		final List<Pair<String, Color>> hits = new ArrayList<Pair<String, Color>>();
		String picture;
		String herbIcon;
		String way;
		boolean herbs, player;
	}
	private final Map<String, Look> looks = new HashMap<String, Look>();
	private int looksFor = 0;	// (the highlight list and icon setting the looks were worked out for)
	/** How often the objects are looked over for the minimap and the alerts (ms): 10 times a second, not every frame. */
	private static final long CURIO_SCAN_MS = 33;	// (30 times a second: icons of moving animals keep up with them; was 100, the user 2026-12-28)
	private long nextCurioScan = 0;
	/** Highlighted herbs on screen, circled every frame (found by the last look-over). */
	private final List<Gob> circled = new ArrayList<Gob>();

	/** The picture for this line of the highlights. */
	static String iconFor(String key) {
		if (key.equals(MapIcons.WAYS)) return "gfx/terobjs/mining/minehole";
		String p = picture(key);
		if (p == null) p = extraIcon(key);
		return p != null ? p : herbIcon("gfx/terobjs/" + key);
	}

	private Look look(String name) {
		Look l = looks.get(name);
		if (l != null)
			return l;
		l = new Look();
		l.herbs = name.contains("herbs");
		l.player = name.contains("gfx/borka");
		if (!deadBody(name) && !raidedHill(name)) {	// (a dead animal, a raided ant hill: no mark)
			for (Pair<String, Color> pp : Config.minimap_highlights) {
				if (name.contains(pp.fst))
					l.hits.add(pp);
			}
		}
		if (!l.hits.isEmpty()) {
			l.picture = picture(name);
			if (l.picture == null && l.herbs)
				l.herbIcon = herbIcon(name);
			else if (l.picture == null)
				l.herbIcon = extraIcon(name);	// (ant hills; the small creatures are in SMALL)
		}
		if (wayDown(name))
			l.way = name;
		looks.put(name, l);
		return l;
	}

	private void drawcurioses(GOut g) {
		try {
			long now = System.currentTimeMillis();
			if (now >= nextCurioScan) {
				nextCurioScan = now + CURIO_SCAN_MS;
				scanCurioses();
			}
			if (Config.show_minimap_profits) {
				for (Gob tg : circled)
					if (tg.sc != null) {
						g.chcolor(255, 153, 51, Auras.alpha(tg == lit));
						nudge(g, tg);
						drawradius(g, tg.sc, Auras.RADIUS);
					}
				nudge(g, null);
				g.chcolor();
			}
		} catch (Exception e) {

		}
	}

	/** Every object the client knows (on screen or not, as Ender's minimap): the minimap's markers and the alerts. */
	private void scanCurioses() {
		int ver = System.identityHashCode(Config.minimap_highlights) * 31 + Config.minimap_highlights.size() * 7 + (Config.drawIcons ? 1 : 0);
		if (ver != looksFor) {	// (the highlights or the icon setting changed: work the looks out again)
			looks.clear();
			looksFor = ver;
		}
		ui.minimappanel.mm.profits.clear();
		ui.minimappanel.mm.hherbs.clear();
		ui.minimappanel.mm.players.clear();
		circled.clear();
		List<Gob> shown = new ArrayList<Gob>();
		synchronized (glob.oc) {
			Gob me = glob.oc.getgob(playergob);
			Following on = (me == null) ? null : me.getattr(Following.class);
			for (Gob tg : glob.oc) {
				String name = tg.resname();
				Look l = look(kind(tg, name));
				if (on != null && on.tgt == tg.id && name.contains("kritter/boat"))
					continue;			// the boat we sit in is where we are
				boolean onMap = l.way != null && MapIcons.shown(MapIcons.WAYS);
				for (int h = 0; h < l.hits.size(); h++) {
					Pair<String, Color> pp = l.hits.get(h);
					if (!MapIcons.shown(pp.fst))
						continue;
					onMap = true;
					if (l.picture != null) {
						ui.minimappanel.mm.hherbs.add(new Pair<Coord, String>(mapAt(tg), l.picture));
						ui.minimappanel.mm.hcolors.put(l.picture, pp.snd);
					}
					else if ((l.herbIcon != null) && (!l.herbs || Config.drawIcons)) {	// (herbs as icons with "Draw Highlighted Herbs As Icons"; ant hills and the small creatures always)
						ui.minimappanel.mm.hherbs.add(new Pair<Coord, String>(mapAt(tg), l.herbIcon));
						ui.minimappanel.mm.hcolors.put(l.herbIcon, pp.snd);
					}
					else
						ui.minimappanel.mm.profits.add(new Pair<Coord, Color>(mapAt(tg), pp.snd));
				}
				if (Config.show_minimap_profits && onMap)
					shown.add(tg);
				if (l.way != null && MapIcons.shown(MapIcons.WAYS)) {
					ui.minimappanel.mm.hherbs.add(new Pair<Coord, String>(mapAt(tg), l.way));
					ui.minimappanel.mm.hcolors.put(l.way, WAY_COLOUR);
				}
				Alerts.see(tg, name);
				if (l.player) {
					if (tg.id == playergob)
						continue;
					Avatar ava = tg.getattr(Avatar.class);
					if (ava != null) {
						if (!ava.isPlayer())
							continue;
					}
					boolean included = true;
					synchronized (ui.sess.glob.party.memb) {
						for (Party.Member m : ui.sess.glob.party.memb.values()) {
							if (m.gobid == tg.id)
								included = false;
						}
					}
					if (!included)
						continue;
					// a dot in their colour in your kin list; white if you have not memorized them, or have them in white (the user, 2026-11-27)
					KinInfo k = tg.getattr(KinInfo.class);
					Alerts.see(tg, k);
					if (!Config.show_minimap_players)
						continue;
					int group = (k != null && k.group >= 0 && k.group < BuddyWnd.gc.length) ? k.group : 0;
					ui.minimappanel.mm.players.add(new Pair<Coord, Color>(mapAt(tg), BuddyWnd.gc[group]));
					shown.add(tg);
				}
				if (!l.hits.isEmpty() && l.herbs)
					circled.add(tg);
			}
		}
		ui.minimappanel.mm.shown = shown;
	}

	private void drawtracking(GOut g) {
		g.chcolor(255, 0, 255, 128);
		Coord oc = viewoffset(sz, mc);
		for (int i = 0; i < TrackingWnd.instances().size(); i++) {
			TrackingWnd wnd = TrackingWnd.instances().get(i);
			if (wnd.pos == null) {
				continue;
			}
			Coord c = m2s(wnd.pos).add(oc);
			g.fellipse(c, new Coord(100, 50), wnd.a1, wnd.a2);
		}
		g.chcolor();
	}

	private boolean follows(Gob g1, Gob g2) {
		Following flw;
		if ((flw = g1.getattr(Following.class)) != null) {
			if (flw.tgt() == g2)
				return (true);
		}
		if ((flw = g2.getattr(Following.class)) != null) {
			if (flw.tgt() == g1)
				return (true);
		}
		return (false);
	}

	private List<Sprite.Part> findobsc() {
		ArrayList<Sprite.Part> obsc = new ArrayList<Sprite.Part>();
		if (obscgob == null)
			return (obsc);
		boolean adding = false;
		for (Sprite.Part p : clickable) {
			Gob gob = (Gob) p.owner;
			if (gob == null)
				continue;
			if (gob == obscgob) {
				adding = true;
				continue;
			}
			if (follows(gob, obscgob))
				continue;
			if (adding && obscpart.checkhit(gob.sc.add(obscgob.sc.inv())))
				obsc.add(p);
		}
		return (obsc);
	}

	private void drawols(GOut g, Coord sc) {
		synchronized (map.grids) {
			for (Coord gc : map.grids.keySet()) {
				Grid grid = map.grids.get(gc);
				for (Overlay lol : grid.ols) {
					int id = getolid(lol.mask);
					if (visol[id] < 1) {
						continue;
					}
					Coord c0 = gc.mul(cmaps);
					drawol2(g, id, c0.add(lol.c1), c0.add(lol.c2), sc);
				}
			}
		}
		for (Overlay lol : map.ols) {
			int id = getolid(lol.mask);
			if (visol[id] < 1) {
				continue;
			}
			drawol2(g, id, lol.c1, lol.c2, sc);
		}
		g.chcolor();
	}

	private int getolid(int mask) {
		for (int i = 0; i < olc.length; i++) {
			if ((mask & (1 << i)) != 0) {
				return i;
			}
		}
		return 0;
	}

	private void drawol2(GOut g, int id, Coord c0, Coord cx, Coord sc) {
		cx = cx.add(1, 1);
		Coord c1 = m2s(c0.mul(tileSize)).add(sc);
		Coord c2 = m2s(new Coord(c0.x, cx.y).mul(tileSize)).add(sc);
		Coord c3 = m2s(cx.mul(tileSize)).add(sc);
		Coord c4 = m2s(new Coord(cx.x, c0.y).mul(tileSize)).add(sc);

		Color fc = new Color(olc[id].getRed(), olc[id].getGreen(),
				olc[id].getBlue(), 32);
		g.chcolor(fc);
		g.frect(c1, c2, c3, c4);
		cx = cx.sub(1, 1);
		drawline(g, new Coord(0, -1), c0.y, id, c0, cx, sc);
		drawline(g, new Coord(0, 1), cx.y, id, c0, cx, sc);
		drawline(g, new Coord(1, 0), cx.x, id, c0, cx, sc);
		drawline(g, new Coord(-1, 0), c0.x, id, c0, cx, sc);
		g.chcolor();
	}

	private void drawline(GOut g, Coord d, int med, int id, Coord c0, Coord cx,
			Coord sc) {

		Coord m = d.abs();
		Coord r = m.swap();
		Coord off = m.mul(med).add(d.add(m).div(2));
		int min = c0.mul(r).sum();
		int max = cx.mul(r).sum() + 1;
		boolean t = false;
		int begin = min;
		int ol = 1 << id;
		g.chcolor(olc[id]);
		for (int i = min; i <= max; i++) {
			Coord c = r.mul(i).add(m.mul(med)).add(d);
			int ol2;
			try {
				ol2 = getol(c);
			} catch (Loading e) {
				ol2 = ol;
			}
			if (t) {
				if (((ol2 & ol) != 0) || i == max) {
					t = false;
					Coord cb = m2s(tileSize.mul(r.mul(begin).add(off))).add(sc);
					Coord ce = m2s(tileSize.mul(r.mul(i).add(off))).add(sc);
					g.line(cb, ce, 2);
				}
			} else {
				if ((ol2 & ol) == 0) {
					t = true;
					begin = i;
				}
			}
		}
	}

	private final TileBatch ground = new TileBatch();

	public void drawmap(GOut g) {
		int x, y, i;
		int stw, sth;
		Coord oc, tc, ctc, sc, selsc = null;

		if (Config.profile)
			curf = prof.new Frame();
		Coord mouseTilePos = Coord.z;
		if (mousepos != null && Config.assign_to_tile)
			mouseTilePos = mouseAtTile.div(tileSize);
		stw = (tileSize.x * 4) - 2;
		sth = tileSize.y * 2;
		oc = viewoffset(sz, mc);
		tc = mc.div(tileSize);
		tc.x += -(sz.x / (2 * stw)) - (sz.y / (2 * sth)) - 2;
		tc.y += (sz.x / (2 * stw)) - (sz.y / (2 * sth));
		// one tile more on every side than seems needed: the edges came up short, and zoom magnifies it
		Water.begin(this);
		Mist.begin(this);
		Fireflies.begin(this);
		ground.begin(g);
		for (y = 0; y < (sz.y / sth) + 4; y++) {
			for (x = 0; x < (sz.x / stw) + 5; x++) {
				for (i = 0; i < 2; i++) {
					ctc = tc.add(new Coord(x + y - 1, -x + y + i));
					sc = m2s(ctc.mul(tileSize)).add(oc);
					sc.x -= tileSize.x * 2;
					drawtile(ctc, sc);
					sc.x += tileSize.x * 2;
					Water.tile(g, map, ctc, sc);		// (ripples on water, now and then a glint: the user, 2026-12-28)
					Mist.tile(map, ctc);			// (morning mist over lakes and rivers: the user, 2026-12-29)
					Fireflies.tile(map, ctc);		// (fireflies on dark nights: the user, 2026-12-29)
					if (mousepos != null && Config.assign_to_tile)
						if (mouseTilePos.y == ctc.y && mouseTilePos.x == ctc.x)
							selsc = sc;
				}
			}
		}//for
		ground.draw();
		if (!Config.newclaim) {
			for (y = 0; y < (sz.y / sth) + 4; y++) {
				for (x = 0; x < (sz.x / stw) + 5; x++) {
					for (i = 0; i < 2; i++) {
						ctc = tc.add(new Coord(x + y - 1, -x + y + i));
						drawol(g, ctc, m2s(ctc.mul(tileSize)).add(oc));
					}
				}
			}
		}
		if (selsc != null)
			drawTileSelection(g, mouseTilePos, selsc);
		Water.glints(g, oc);
		Mist.draw(g, oc);
		// for JSRect
		if(JSBotUtils.my().rectOffset != null && JSBotUtils.my().rectSize != null){
			if(JSBotUtils.my().rectSize.x > 0 && JSBotUtils.my().rectSize.y > 0){
				for (y = 0; y < (sz.y / sth) + 2; y++) {
					for (x = 0; x < (sz.x / stw) + 3; x++) {
						for (i = 0; i < 2; i++) {
							ctc = tc.add(new Coord(x + y, -x + y + i));
							sc = m2s(ctc.mul(tileSize)).add(oc);
							sc.x -= tileSize.x * 2;
							sc.x += tileSize.x * 2;
							if( JSBotUtils.MyCoord().div(tileSize).add(JSBotUtils.my().rectOffset).x == ctc.x && 
									JSBotUtils.MyCoord().div(tileSize).add(JSBotUtils.my().rectOffset).y == ctc.y)
								drawJSRect(g, sc, JSBotUtils.my().rectSize);
						}
					}
				}
			}
		}//for
		
		if (Config.newclaim) {
			drawols(g, oc);
		}
		if (Config.grid) {
			g.chcolor(new Color(40, 40, 40));
			Coord c1, c2, d;
			d = tc.mul(tileSize);
			int hy = (sz.y / sth) * tileSize.y;
			int hx = (sz.x / stw) * tileSize.x;
			c1 = d.add(0, 0);
			c2 = d.add(5 * hx / 2, 0);
			for (y = d.y - hy; y < d.y + hy; y = y + tileSize.y) {
				c1.y = y;
				c2.y = c1.y;
				g.line(m2s(c1).add(oc), m2s(c2).add(oc), 1);
			}
			c1 = d.add(0, -hy);
			c2 = d.add(0, hy);

			for (x = d.x; x < d.x + 5 * hx / 2; x = x + tileSize.x) {
				c1.x = x;
				c2.x = c1.x;
				g.line(m2s(c1).add(oc), m2s(c2).add(oc), 1);
			}
			g.chcolor();
			//minimap grid
			g.chcolor(new Color(0, 0, 255));
			synchronized (map.grids) {
				for (Grid grid : map.grids.values()) {
					Coord gg1 = grid.gc.mul(100, 100).mul(tileSize);
					Coord gg2 = grid.gc.mul(100, 100).add(100, 0).mul(tileSize);
					Coord gg3 = grid.gc.mul(100, 100).add(100, 100).mul(tileSize);
					Coord gg4 = grid.gc.mul(100, 100).add(0, 100).mul(tileSize);
					g.line(m2s(gg1).add(oc), m2s(gg2).add(oc), 2);
					g.line(m2s(gg2).add(oc), m2s(gg3).add(oc), 2);
					g.line(m2s(gg3).add(oc), m2s(gg4).add(oc), 2);
					g.line(m2s(gg4).add(oc), m2s(gg1).add(oc), 2);
				}
			}
			g.chcolor();
		}
		// Shift+G (Loontick): the server's grid around you
		if(Config.serverGrid){
			g.chcolor();
			Coord c1, c2, c;
			c1 = new Coord();
			c2 = new Coord();
			Gob player = glob.oc.getgob(playergob);
			if(player != null){
				c = player.getc().div(1100).mul(1100);
				Coord d = c.add(player.getc().sub(c).div(100).sub(4,4).mul(100) );
				
				c1 = new Coord(d);
				for(x = d.x; x < d.x + 901; x += 100){
					c1.x = x;
					c2 = c1.add(0,900);
					
					if(x == d.x || x > d.x + 800){
						g.chcolor(new Color(40, 40, 200));
					}else{
						g.chcolor(new Color(40, 40, 40));
					}
					
					g.line(m2s(c1).add(oc), m2s(c2).add(oc), 1);
				}
				
				c1 = new Coord(d);
				for(y = d.y; y < d.y + 901; y += 100){
					c1.y = y;
					c2 = c1.add(900,0);
					
					if(y == d.y || y > d.y + 800){
						g.chcolor(new Color(40, 40, 200));
					}else{
						g.chcolor(new Color(40, 40, 40));
					}
					
					g.line(m2s(c1).add(oc), m2s(c2).add(oc), 1);
				}
				
				g.chcolor();
			}
		}
		if (curf != null)
			curf.tick("map");

		double[] shift = shift();
		if (smooth()) {		// the circles below go by gob.sc, which would still be the last frame's
			synchronized (glob.oc) {
				for (Gob gob : glob.oc)
					setsc(gob, m2s(spot(gob)).add(oc), shift);
			}
		}

		if (Config.showRadius)
			drawObjectRadius(g);
		else
			drawPlaceObjectEffect(g);

		lit = Auras.lit(this, pmousepos, circled);
		if (Config.showBeast) {
			drawBeastRadius(g);
		}
		drawcurioses(g);
		Auras.draw(g, this, lit);
		TargetMark.draw(g, this, oc);
		drawtracking(g);

		if (curf != null)
			curf.tick("plobeff");

		final List<Sprite.Part> sprites = new ArrayList<Sprite.Part>();
		ArrayList<Speaking> speaking = new ArrayList<Speaking>();
		ArrayList<KinInfo> kin = new ArrayList<KinInfo>();
		class GobMapper implements Sprite.Drawer {
			Gob cur = null;
			Sprite.Part.Effect fx = null;
			int szo = 0;

			public void chcur(Gob cur) {
				this.cur = cur;
				GobHealth hlt = cur.getattr(GobHealth.class);
				fx = null;
				if (hlt != null)
					fx = hlt.getfx();
				if (cur.highlight != null) {
					long t = System.currentTimeMillis() - cur.highlight.time;
					if (t > 5000) {
						cur.highlight = null;
					}
				}
				if (cur.highlight != null) {
					fx = cur.highlight;
				}
				Following flw = cur.getattr(Following.class);
				szo = 0;
				if (flw != null)
					szo = flw.szo;
			}

			public void addpart(Sprite.Part p) {
				p.effect = fx;
				if ((p.ul.x >= sz.x + BLEED) || (p.ul.y >= sz.y + BLEED) || (p.lr.x < -BLEED)
						|| (p.lr.y < -BLEED))
					return;
				sprites.add(p);
				p.owner = cur;
				p.szo = szo;
			}
		}
		
		if(KerriUtils.iObj.size() > 0) {
			g.chcolor(20, 20, 250, 108);
			synchronized (glob.oc) {
				for (Gob gob : glob.oc) {
					if(KerriUtils.iObj.contains(Integer.valueOf(gob.id))) {
						Resource.Neg neg = gob.getneg();
						if (neg == null) {
							continue;
						}
						if ((neg.bs.x > 0) && (neg.bs.y > 0)) {
							Coord c1 = gob.position().add(neg.bc);
							Coord c2 = c1.add(neg.bs);
							g.frect(m2s(c1).add(oc), m2s(new Coord(c2.x, c1.y))
									.add(oc), m2s(c2).add(oc),
									m2s(new Coord(c1.x, c2.y)).add(oc));
						}
					}
				}
			}
			g.chcolor();
		}
		
		if(ui.modctrl) {
			g.chcolor(20, 20, 250, 108);
			synchronized (glob.oc) {
				for (Gob gob : glob.oc) {
					if(gob.id == 0) {
						Resource.Neg neg = gob.getneg();
						if (neg == null) {
							continue;
						}
						if ((neg.bs.x > 0) && (neg.bs.y > 0)) {
							Coord c1 = gob.position().add(neg.bc);
							Coord c2 = c1.add(neg.bs);
							g.frect(m2s(c1).add(oc), m2s(new Coord(c2.x, c1.y))
									.add(oc), m2s(c2).add(oc),
									m2s(new Coord(c1.x, c2.y)).add(oc));
						}
						break;
					}
				}
			}
			g.chcolor();
		}

		if (Config.showHidden && Config.hide) {
			if(!Config.aimacrazyman)
				g.chcolor(Config.hideColor);
			synchronized (glob.oc) {
				for (Gob gob : glob.oc) {
					if(Config.aimacrazyman) {
						Random r = new Random();
						g.chcolor(r.nextInt(20), r.nextInt(20), r.nextInt(20), r.nextInt(20));
					}
					for (Coord[] box : hideboxes(gob)) {
						Coord c1 = box[0];
						Coord c2 = c1.add(box[1]);
						g.frect(m2s(c1).add(oc), m2s(new Coord(c2.x, c1.y))
								.add(oc), m2s(c2).add(oc),
								m2s(new Coord(c1.x, c2.y)).add(oc));
					}
				}
			}
			g.chcolor();
		}

		GobMapper drawer = new GobMapper();
		synchronized (glob.oc) {
			for (Gob gob : glob.oc) {
				Integer tmp /*lol*/ = Integer.valueOf(gob.id);
				if(ui.modctrl && gob.id == 0) continue;
				if(KerriUtils.iObj.contains(tmp)) continue;
				Resource res = gob.getres();
				if(res != null) {
					if(res.name.contains("gfx/terobjs/clue")) {
						//scent checker
						LinkedList<Gob.Overlay> olays = (LinkedList<haven.Gob.Overlay>) gob.ols;
						int scent = olays.get(0).sdt.uint16K();
						if(KerriUtils.isAssault(scent) && Config.hideAsslt) continue;
						if(KerriUtils.isTheft(scent) && Config.hideTheft) continue;
						if(KerriUtils.isTresspass(scent) && Config.hideTressp) continue;
						if(KerriUtils.isVandalism(scent) && Config.hideVand) continue;
						if(KerriUtils.isBattery(scent) && Config.hideBatt) continue;
						if(KerriUtils.isMurder(scent) && Config.hideMurd) continue;
					}
				}
				drawer.chcur(gob);
				Coord dc = m2s(spot(gob)).add(oc);
				setsc(gob, dc, shift);
				gob.drawsetup(drawer, dc, sz);
				Speaking s = gob.getattr(Speaking.class);
				if (s != null)
					speaking.add(s);
				KinInfo k = gob.getattr(KinInfo.class);
				if (k != null)
					kin.add(k);
			}
			if (curf != null)
				curf.tick("setup");
			Collections.sort(sprites, Sprite.partidcmp);
			{
				Sprite.Part[] clickable = new Sprite.Part[sprites.size()];
				for (int o = 0, u = clickable.length - 1; o < clickable.length; o++, u--)
					clickable[u] = sprites.get(o);
				this.clickable = clickable;
			}
			if (curf != null)
				curf.tick("sort");
			if(pmousepos != null)
				objectUnderMouse = gobatpos(pmousepos);
			else
				objectUnderMouse = null;
			obscured = findobsc();
			if (curf != null)
				curf.tick("obsc");
			for (Sprite.Part part : sprites) {
				nudge(g, (Gob) part.owner);
				bend((Gob) part.owner);
				if (part.effect != null)
					part.draw(part.effect.apply(g));
				else
					part.draw(g);
			}
			bend(null);
			Leaves.frame(g, this, sprites);		// (now and then a leaf falls from a tree: the user, 2026-12-28)
			MineDust.frame(g, this, oc);		// (a little dust where a tile was just mined through: the user, 2026-12-31)
			nudge(g, null);
			for (Sprite.Part part : obscured) {
				nudge(g, (Gob) part.owner);
				GOut g2 = new GOut(g);
				GobHealth hlt;
				if ((part.owner != null)
						&& (part.owner instanceof Gob)
						&& ((hlt = ((Gob) part.owner).getattr(GobHealth.class)) != null))
					g2.chcolor(255, (int) (hlt.asfloat() * 255), 0, 255);
				else
					g2.chcolor(255, 255, 0, 255);
				part.drawol(g2);
			}

			if (curf != null)
				curf.tick("draw");
			nudge(g, null);
			// the light map is the screen's (see ILM), so it is not shifted with the ground
			g.gl.glTranslated(-shift[0] / getScale(), -shift[1] / getScale(), 0);
			// the darkness, over the whole view (Darkness: the old light map, ILM, could not reach past the screen's first size)
			if (!Config.nightvision) Darkness.draw(g, new Coord(-32, -32), sz.add(64, 64), mask.amb, glob.oc, mask.offx, mask.offy);
			double night = (glob.amblight == null) ? 0 : glob.amblight.getAlpha() / 255.0;	// (how dark the server says it is: no darkness is drawn any more, the user 2026-12-30, but fires still glow and spark brighter at night)
			LightMood.glows(g, glob.oc, mask.offx, mask.offy, night);	// (firelight, warm, at night)
			Embers.frame(g, this, glob.oc, mask.offx, mask.offy, night);	// (sparks rising from fires: the user, 2026-12-29)
			g.gl.glTranslated(shift[0] / getScale(), shift[1] / getScale(), 0);
			Fireflies.draw(g, oc);		// (glowing, so after the darkness; where the tiles are)
			// its lights are placed for the next frame, so a smooth camera has them told where that is
			mask.offx = smooth() ? shift[0] / getScale() : 0;
			mask.offy = smooth() ? shift[1] / getScale() : 0;
			long now = System.currentTimeMillis();
			RootWidget.names_ready = (RootWidget.screenshot && Config.sshot_nonames);
			if (!RootWidget.names_ready) {
				for (KinInfo k : kin) {
					Tex t = k.rendered();
					Coord gc = k.gob.sc;
					String name = k.gob.resname();
					boolean isother = name.contains("hearth")
							|| name.contains("skeleton");
					if (gc.isect(Coord.z, sz)) {
						if (k.seen == 0)
							k.seen = now;
						int tm = (int) (now - k.seen);
						Color show = null;
						boolean auto = (k.type & 1) == 0;
						if ((isother && Config.showOtherNames)
								|| (!isother && Config.showNames)
								|| (k.gob == objectUnderMouse)) {
							show = Color.WHITE;
						} else if (auto && (tm < 7500)) {
							show = Utils.clipcol(255, 255, 255,
									255 - ((255 * tm) / 7500));
						}
						if (show != null) {
							nudge(g, k.gob);
							g.chcolor(show);
							g.image(t, gc.add(-t.sz().x / 2, -40 - t.sz().y));
							g.chcolor();
						}
					} else {
						k.seen = 0;
					}
				}
			}
			Damage.draw(g, this);
			for (Speaking s : speaking) {
				nudge(g, s.gob);
				s.draw(g, s.gob.sc.add(s.off));
			}
			if (curf != null) {
				curf.tick("aux");
				curf.fin();
				curf = null;
			}
			if (Config.showCropStages) {                // each crop's stage over it: 2/4, green when fully grown (Options > General)
				g.chcolor();
				for (Gob gob : glob.oc) {
					Coord at = gob.sc;
					if (at == null || at.x < -60 || at.y < -60 || at.x > sz.x + 60 || at.y > sz.y + 90)
						continue;                           // (off the screen: not drawn; the user, 2026-12-31: crop stages were slow)
					ResDrawable rd = gob.getattr(ResDrawable.class);
					if (rd == null || !(rd.spr instanceof haven.resutil.GrowingPlant))
						continue;
					haven.resutil.GrowingPlant p = (haven.resutil.GrowingPlant) rd.spr;
					if (p.stages <= 1)
						continue;
					boolean done = p.stage >= p.stages - 1;
					Tex t = cropLabel((p.stage + 1) + "/" + p.stages, done);
					int w = t.sz().x - 1, h = t.sz().y - 1;     // (the text's own size: the picture has a pixel more for its shadow)
					nudge(g, gob);
					g.image(t, at.add((int) ((double) w * -0.5), -8 - h));
				}
			}
			if (Config.showTreeStages) {                // each growing tree's stage at its base: 3/6 (Options > General)
				g.chcolor();
				for (Gob gob : glob.oc) {
					Coord at = gob.sc;
					if (at == null || gob.hide || at.x < -30 || at.y < -30 || at.x > sz.x + 30 || at.y > sz.y + 30)
						continue;                           // (off the screen, or hidden with Ctrl+H)
					int stage = gob.treestage();
					if (stage == 0 || stage == Gob.TREE_STAGES)	// (fully grown: no label, the user, 2027-01-02)
						continue;
					Tex t = treeLabel(stage);
					nudge(g, gob);
					g.image(t, at.add((1 - t.sz().x) / 2, (1 - t.sz().y) / 2));
				}
			}
			if (Config.show_gob_health) {
				for (Gob gob : glob.oc) {
					GobHealth hlt = gob.getattr(GobHealth.class);
					if (hlt != null) {
						int percent = (int) (hlt.asfloat() * 100);
						if (percent < 100) {
							nudge(g, gob);
							g.atext(Integer.toString(percent) + "%", gob.sc, 0,
									1);
						}
					}
				}
			}
			nudge(g, null);
		}
	}

	/** All the data bytes the server sent with an object, 0 to 255 each, for Ctrl+D; "none" when it sent none, which is not a 0. */
	private static String blobtext(Gob gob) {
		ResDrawable rd = gob.getattr(ResDrawable.class);
		if (rd == null || rd.sdt.blob.length == 0)
			return ("none");
		StringBuilder buf = new StringBuilder();
		for (byte b : rd.sdt.blob)
			buf.append(buf.length() == 0 ? "" : " ").append(b & 0xff);
		return (buf.toString());
	}

	public void drawarrows(GOut g) {
		Coord oc = viewoffset(sz, mc);
		Coord hsz = sz.div(2); //half size
		double ca = -Coord.z.angle(hsz);
		for (Party.Member partyMember : glob.party.memb.values()) {
			Coord memberCoords = partyMember.getc();
			if (memberCoords == null)
				continue;
			Coord sc = m2s(memberCoords).add(oc);
			if (!sc.isect(Coord.z, sz)) {
				double a = -hsz.angle(sc);
				Coord ac;
				if ((a > ca) && (a < -ca)) {
					ac = new Coord(sz.x, hsz.y - (int) (Math.tan(a) * hsz.x));
				} else if ((a > -ca) && (a < Math.PI + ca)) {
					ac = new Coord(hsz.x
							- (int) (Math.tan(a - Math.PI / 2) * hsz.y), 0);
				} else if ((a > -Math.PI - ca) && (a < ca)) {
					ac = new Coord(hsz.x
							+ (int) (Math.tan(a + Math.PI / 2) * hsz.y), sz.y);
				} else {
					ac = new Coord(0, hsz.y + (int) (Math.tan(a) * hsz.x));
				}
				g.chcolor(partyMember.col);
				Coord bc = ac.add(Coord.sc(a, -10));
				g.line(bc, bc.add(Coord.sc(a, -40)), 2);
				g.line(bc, bc.add(Coord.sc(a + Math.PI / 4, -10)), 2);
				g.line(bc, bc.add(Coord.sc(a - Math.PI / 4, -10)), 2);
				g.chcolor(Color.WHITE);
			}
		}
	}

	private void checkplmove() {
		Gob pl;
		long now = System.currentTimeMillis();
		if ((playergob >= 0) && ((pl = glob.oc.getgob(playergob)) != null)
				&& (pl.sc != null)) {
			Coord plp = pl.position();
			if ((plfpos == null) || !plfpos.equals(plp)) {
				lastmove = now;
				plfpos = plp;
				if ((obscpart != null)
						&& !obscpart.checkhit(pl.sc.add(obscgob.sc.inv()))) {
					obscpart = null;
					obscgob = null;
				}
			} else if (now - lastmove > 500) {
				for (Sprite.Part p : clickable) {
					Gob gob = (Gob) p.owner;
					if ((gob == null) || (gob.sc == null))
						continue;
					if (gob == pl)
						break;
					if (p.checkhit(pl.sc.add(gob.sc.inv()))) {
						obscpart = p;
						obscgob = gob;
						break;
					}
				}
			}
		}
		player_moving = ((now - lastmove) < 400);
	}

	/** What it all rides on: itself, unless it follows something. */
	private static Gob mount(Gob gob) {
		for (int i = 0; i < 4; i++) {	// bounded, should two ever follow each other
			Following f = gob.getattr(Following.class);
			Gob on = (f == null) ? null : f.tgt();
			if (on == null)
				break;
			gob = on;
		}
		return gob;
	}

	private void checkmappos() {
		if (cam == null)
			return;
		Coord sz = this.sz;
		SlenHud slen = ui.slenhud;
		if (slen != null)	// its height is in window pixels, and the view's are zoomed
			sz = sz.add(0, -(int) Math.ceil(slen.foldheight() / getScale()));
		if (cam.smooth()) {
			// where what moves is right now, for the camera and the drawing to agree on
			synchronized (glob.oc) {
				Gob mine = glob.oc.getgob(playergob), ride = (mine == null) ? null : mount(mine);
				for (Gob gob : glob.oc) {
					// what rides along is drawn where its mount is, or it would tremble against it
					Gob on = mount(gob);
					// the character, and what goes with it, is drawn the camera's way also at rest,
					// or it would shift by a pixel against the screen as it sets off
					gob.exact = on.drawnplace(on == ride, cam.easesCorrections());
				}
			}
		}
		Gob player = glob.oc.getgob(playergob);
		if (player != null)
			cam.setpos(this, player, sz);
		// the camera's place to a fraction of a unit, beyond mc (for the minimap: MiniMap)
		camfx = cam.panx / 4 + cam.pany / 2;
		camfy = cam.pany / 2 - cam.panx / 4;
	}
	
	Coord lastWASD = new Coord(0, 0);
	public void update(long dt)
	{
		if (Config.use_wasd && !Account.hidden()) {
			Coord newWASD = APXUtils.updateWASD();
			if (!newWASD.equals(lastWASD)) {
				lastWASD = newWASD;
				map_click_ntf(lastWASD.x, lastWASD.y, 1, 0);
			}
		}
		
		Gob pl = glob.oc.getgob(playergob);
		Coord myCurrentCoord = null;
		if(pl != null)
		{
			myCurrentCoord = pl.position();
			if(myCurrentCoord != null && myLastCoord != null)
				if(myCurrentCoord.dist(myLastCoord) > 30*11 && cam != null) {
					cam.reset();
				}
		}
		myLastCoord = myCurrentCoord;
		FogOfWar.record(map, pl);	// (here, not where the minimap is drawn: also with it folded, and for accounts not on the screen)
		glide(dt);
		tickHold();
	}
	
	private void drawTileSelection(GOut g, Coord tc, Coord sc) {
		Coord c1 = sc;
		Coord c2 = sc.add(m2s(new Coord(0, tileSize.y)));
		Coord c3 = sc.add(m2s(new Coord(tileSize.x, tileSize.y)));
		Coord c4 = sc.add(m2s(new Coord(tileSize.x, 0)));
		Color cl = Color.red;
		g.chcolor(new Color(cl.getRed(), cl.getGreen(), cl.getBlue(), 32));
		g.frect(c1, c2, c3, c4);
		g.chcolor(cl);
		g.line(c2, c1, 2);
		g.line(c1.add(1, 0), c4.add(1, 0), 2);
		g.line(c4.add(1, 0), c3.add(1, 0), 2);
		g.line(c3, c2, 2);
		g.chcolor();
	}
	
	private void drawJSRect(GOut g, Coord sc, Coord size) {
		Coord c1 = sc;
		Coord c2 = sc.add(m2s(new Coord(0, tileSize.y * size.y)));
		Coord c3 = sc.add(m2s(new Coord(tileSize.x * size.x, tileSize.y * size.y)));
		Coord c4 = sc.add(m2s(new Coord(tileSize.x * size.x, 0)));
		Color cl = Color.cyan;
		g.chcolor(new Color(cl.getRed(), cl.getGreen(), cl.getBlue(), 32));
		g.frect(c1, c2, c3, c4);
		g.chcolor(cl);
		g.line(c2, c1, 2);
		g.line(c1.add(1, 0), c4.add(1, 0), 2);
		g.line(c4.add(1, 0), c3.add(1, 0), 2);
		g.line(c3, c2, 2);
		g.chcolor();
	}
	
	public void drawQuad(GOut g, Coord sc, Color c) {
		Coord c1 = sc;
		Coord c2 = sc.add(m2s(new Coord(0, tileSize.y)));
		Coord c3 = sc.add(m2s(new Coord(tileSize.x, tileSize.y)));
		Coord c4 = sc.add(m2s(new Coord(tileSize.x, 0)));
		g.chcolor(c);
		g.frect(c1, c2, c3, c4);
		g.chcolor();
	}

	public void draw(GOut og) {
		boolean hidden = Account.hidden();
		if (!ui.account.render || hidden) {			// everything but the drawing
			if (hidden) {
				if (moveto != null) {
					wdgmsg("click", moveto, moveto, 1, 0);
					moveto = null;
				}
				checkmappos();
				if (ui.minimappanel != null && ui.minimappanel.mm != null)
					scanCurioses();		// for the alert sounds, and the dots on its map
			}
			Coord requl = mc.add(-500, -500).div(tileSize).div(cmaps);
			Coord reqbr = mc.add(500, 500).div(tileSize).div(cmaps);
			Coord cgc = new Coord(0, 0);
			for (cgc.y = requl.y; cgc.y <= reqbr.y; cgc.y++) {
				for (cgc.x = requl.x; cgc.x <= reqbr.x; cgc.x++) {
					if (map.grids.get(cgc) == null)
						map.request(new Coord(cgc));
				}
			}
			map.sendreqs();
			checkplmove();
			return;
		}
		if (moveto != null) {
			wdgmsg("click", moveto, moveto, 1, 0);
			moveto = null;
		}
		hsz = MainFrame.getInnerSize();
		sz = hsz.mul(1 / getScale());
		checkmappos();		// first, as the shift depends on where the camera is
		pmousepos = toview(rawmouse);	// the camera may have moved under a resting mouse
		double[] shift = shift();
		GOut g = og.reclip(Coord.z, sz).bleed(BLEED);
		g.gl.glPushMatrix();
		g.gl.glTranslated(shift[0], shift[1], 0);
		g.scale(getScale());
		Coord requl = mc.add(-500, -500).div(tileSize).div(cmaps);
		Coord reqbr = mc.add(500, 500).div(tileSize).div(cmaps);
		Coord cgc = new Coord(0, 0);
		for (cgc.y = requl.y; cgc.y <= reqbr.y; cgc.y++) {
			for (cgc.x = requl.x; cgc.x <= reqbr.x; cgc.x++) {
				if (map.grids.get(cgc) == null)
					map.request(new Coord(cgc));
			}
		}
		long now = System.currentTimeMillis();
		if ((olftimer != 0) && (olftimer < now))
			unflashol();
		map.sendreqs();
		checkplmove();
		if (((mask.amb = glob.amblight) == null) || Config.nightvision)
			mask.amb = new Color(0, 0, 0, 0);
		else
			mask.amb = LightMood.night(mask.amb);		// (outdoors at night: deep blue, as dark as before: LightMood)
		drawmap(g);
		
		// movement highlight
		try {
			if (Config.showpath) {
				Coord oc = viewoffset(sz, mc);
				Coord pc, cc;
				synchronized (glob.oc) {
					for (Gob gob : glob.oc) {
						if(gob == null) continue;
						if(gob.sc == null) continue;
						boolean steered = gob.id == steergob;	// (the ox of the wagon they drive: their path)
						if (!(gob.isPlayer() || steered || gob.resname().contains("boat")) && !Config.showpathAll) continue;
						Moving move_attr = gob.getattr(Moving.class);
						if(move_attr == null) continue;
						if (move_attr instanceof LinMove) {
							LinMove lin_move = (LinMove) move_attr;
							pc = m2s(lin_move.t).add(oc);
							if(gob.id == playergob || steered)
						    	g.chcolor(Color.GREEN);
						    else
						    	g.chcolor(Color.WHITE);
							g.line(drawnsc(gob), pc, 2);
							if (gob.id == playergob) {
								for(Coord c:glob.oc.movequeue){
								    cc = m2s(c).add(oc);
								    g.line(pc, cc, 2);
								    pc = cc;
								}
							}
						}
					}
				}
				g.chcolor();
			}
		} catch (Exception ex) {
			
		}
		// Loontick's pathfinder: its path line and boxes (Options > General).
		ScriptDrawer pfd = pathfindDraw;
		if (pfd != null) {
			synchronized (pfd) {
				pfd.draw(g);
			}
		}
		// these have their place on the screen, not on the ground: no shift
		g.gl.glPopMatrix();
		g.gl.glPushMatrix();
		{	// rain over the whole screen, unzoomed (:rain in the console, to see how it looks; the user, 2026-12-29); its splashes kept to the ground
			double[] rsh = shift();
			double rsc = getScale();
			Coord roc = viewoffset(sz, mc);
			LightMood.screen(g, hsz, glob);		// (the time of day's colour, the edges a little darker; under the rain)
			Rain.frame(g, hsz, rsh[0] + rsc * roc.x, rsh[1] + rsc * roc.y, rsc);
		}
		g.scale(getScale());
		drawarrows(g);
		g.chcolor(Color.WHITE);
		g.gl.glPopMatrix();

		long poldt = now - polchtm;
		if ((polownert != null) && (poldt < 6000)) {
			int a;
			if (poldt < 1000)
				a = (int) ((255 * poldt) / 1000);
			else if (poldt < 4000)
				a = 255;
			else
				a = (int) ((255 * (2000 - (poldt - 4000))) / 2000);
			// on the window, not the map, so that zooming does not resize it
			GOut wg = og.reclip(Coord.z, hsz);
			wg.chcolor(255, 255, 255, a);
			wg.aimage(polownert.tex(), new Coord(hsz.x / 2, hsz.y / 4), 0.5, 0.5);
		}
		if (Config.showDebug) {
			int ay = 120;
			int margin = 15;
			g.atext("FPS: " + MainFrame.havenPanel.fps, new Coord(10, ay), 0, 1);
			ay = ay + margin;
			if (objectUnderMouse != null) {
				g.atext("Object id under mouse: " + objectUnderMouse.id + " Coords: "
						+ objectUnderMouse.position(), new Coord(10, ay), 0, 1);
				ay = ay + margin;
				g.atext("Resource name: "+objectUnderMouse.resname()+
						" BLOB: "+blobtext(objectUnderMouse), new Coord(10, ay), 0, 1);
				ay = ay + margin;
			} else {
				g.atext("Object id under mouse: NULL", new Coord(10, ay), 0, 1);
				ay = ay + margin;
			}
			if (mousepos != null) {
				g.atext("Mouse map pos: " + mousepos.toString() + " Tile: " + getTileFix(mousepos.div(tileSize))  + "TilifNS: " + tilefy_ns(mousepos).toString(), new Coord(10, ay), 0, 1);
				ay = ay + margin;
				g.atext("Tile coord: " + mouseAtTile.toString(), new Coord(10, ay), 0, 1);
				ay = ay + margin;
			}
			g.atext("Current cursor: " + UI.getInstance().root.cursor.name.replace("gfx/hud/curs/", ""),
					new Coord(10, ay), 0, 1);
			ay = ay + margin;
			g.atext("Player id: " + playergob, new Coord(10, ay), 0, 1);
		}//debug
		if (Config.dbtext)
			g.atext(mc.toString(), new Coord(10, 560), 0, 1);
		super.draw(og);
	}

	public boolean drop(Coord cc, Coord ul) {
		Item item = itemWalks(ui.modflags()) ? Errand.held(ui) : null;
		if (item != null) {
			walkWithItem(cc, item);
			return (true);
		}
		wdgmsg("drop", Config.altDrop ? ui.modflags() & ~4 : ui.modflags());	// (there Alt is only what makes it drop)
		return (true);
	}

	public boolean iteminteract(Coord cc, Coord ul) {
		Coord cc0 = cc;
		cc = toview(cc);
		Gob hit = gobatpos(cc);
		Coord mc = s2m(cc.add(viewoffset(sz, this.mc).inv()));
		if (Config.assign_to_tile) mc = tilify(mc);
		// Loontick's pathfinder: when ON, using a held item walks there around obstacles first.
		if (hit == null) {
			if (ui.modflags() == 1) mc = tilify(mc); // (Loontick) Shift: on the tile's centre
			if (!pathfinder(10, null, mc, ui.modflags()))
				wdgmsg("itemact", cc0, mc, ui.modflags());
		} else {
			if (!pathfinder(10, hit, mc, ui.modflags()))
				wdgmsg("itemact", cc0, mc, ui.modflags(), hit.id, hit.position());
		}
		return (true);
	}

	private Map<String, Console.Command> cmdmap = new TreeMap<String, Console.Command>();
	{
		cmdmap.put("cam", new Console.Command() {
			public void run(Console cons, String[] args) {
				if (args.length >= 2) {
					Class<? extends Camera> ct = camtypes.get(args[1]);
					String[] cargs = new String[args.length - 2];
					System.arraycopy(args, 2, cargs, 0, cargs.length);
					if (ct != null) {
						try {
							MapView.this.cam = makecam(ct, cargs);
							Utils.setpref("defcam", args[1]);
							Utils.setprefb("camargs", Utils.serialize(cargs));
						} catch (ClassNotFoundException e) {
							throw (new RuntimeException("no such camera: "
									+ args[1]));
						}
					} else {
						throw (new RuntimeException("no such camera: "
								+ args[1]));
					}
				}
			}
		});
		cmdmap.put("plol", new Console.Command() {
			public void run(Console cons, String[] args) {
				Indir<Resource> res = Resource.load(args[1]).indir();
				Message sdt;
				if (args.length > 2)
					sdt = new Message(0, Utils.hex2byte(args[2]));
				else
					sdt = new Message(0);
				Gob pl;
				if ((playergob >= 0)
						&& ((pl = glob.oc.getgob(playergob)) != null))
					pl.ols.add(new Gob.Overlay(-1, res, sdt));
			}
		});
	}

	public Map<String, Console.Command> findcmds() {
		return (cmdmap);
	}
	
	@Override
	public boolean keydown(KeyEvent ev) {
		KeyBinding.Key key = KeyBinding.Key.of(ev);
		if (KeyBinding.get("walkUp").pressed(key))
			APXUtils.wPressed = true;
		else if (KeyBinding.get("walkLeft").pressed(key))
			APXUtils.aPressed = true;
		else if (KeyBinding.get("walkDown").pressed(key))
			APXUtils.sPressed = true;
		else if (KeyBinding.get("walkRight").pressed(key))
			APXUtils.dPressed = true;
		else
			return false;
		ui.swallow();		// a letter bound to walking is for nothing else
		return true;
	}
	
	@Override
	public boolean keyup(KeyEvent ev) {
		KeyBinding.Key key = KeyBinding.Key.of(ev);
		boolean walk = false;
		if (KeyBinding.get("walkUp").released(key)) {
			APXUtils.wPressed = false;
			walk = true;
		}
		if (KeyBinding.get("walkLeft").released(key)) {
			APXUtils.aPressed = false;
			walk = true;
		}
		if (KeyBinding.get("walkDown").released(key)) {
			APXUtils.sPressed = false;
			walk = true;
		}
		if (KeyBinding.get("walkRight").released(key)) {
			APXUtils.dPressed = false;
			walk = true;
		}
		return walk;
	}
}
