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

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.net.URL;
import java.net.URLConnection;
import java.security.AccessController;
import java.security.PrivilegedAction;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;

import javax.imageio.ImageIO;

import union.KerriUtils;

public class MiniMap extends Widget {
	static Map<String, Tex> grids = new WeakHashMap<String, Tex>();
	static Set<String> loading = new HashSet<String>();
	static Loader loader = new Loader();
	static long mappingSession = 0;
	static Map<String, Coord> gridsHashes = Collections.synchronizedMap(new TreeMap<String, Coord>());
	static Map<Coord, String> coordHashes = Collections.synchronizedMap(new TreeMap<Coord, String>());

	static final Map<Coord, String> known = new TreeMap<Coord, String>();
	static volatile File keepDir = null;
	static long keepTried = 0;
	static final java.util.regex.Pattern KEPT = java.util.regex.Pattern.compile("(-?\\d+)_(-?\\d+)_[0-9a-f]{12}");

	static final Object keepLock = new Object();

	/** What there is once per account. */
	static class Mine {
		final Map<Coord, Tex> caveTex = new TreeMap<Coord, Tex>();
	}

	static Map<Coord, Tex> caveTex() {
		return Account.here().own(Mine.class).caveTex;
	}

	static File keepDir() {
		synchronized (keepLock) {
			long now = System.currentTimeMillis();
			if (keepDir != null || now - keepTried < 60000)
				return (keepDir);
			keepTried = now;
			return (findKeepDir());
		}
	}

	private static File findKeepDir() {
		File dir = null;
		try {
			String host = Config.SERVER.contains(":") ? "[" + Config.SERVER + "]" : Config.SERVER;
			URLConnection c = new URL("http", host, Config.MAP_PORT, "/mm/world.txt").openConnection(java.net.Proxy.NO_PROXY);
			c.setConnectTimeout(5000);
			c.setReadTimeout(10000);
			InputStream in = c.getInputStream();
			byte[] buf = new byte[200];
			int n = 0, r;
			try {
				while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0)
					n += r;
			} finally {
				in.close();
			}
			String world = new String(buf, 0, n, "UTF-8").trim();
			if (world.matches("[A-Za-z0-9._-]{1,80}")) {
				dir = new File(new File("map", Config.SERVER.replaceAll("[^A-Za-z0-9._-]", "_")), world);
				dir.mkdirs();
			}
		} catch (IOException e) {
		}
		if (dir != null && dir.isDirectory()) {
			File[] files = dir.listFiles();
			Map<Coord, File> newest = new TreeMap<Coord, File>();
			if (files != null) {
				for (File f : files) {
					String nm = f.getName();
					if (!nm.endsWith(".png"))
						continue;
					java.util.regex.Matcher m = KEPT.matcher(nm.substring(0, nm.length() - 4));
					if (!m.matches())
						continue;
					Coord cg = new Coord(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
					File had = newest.get(cg);
					if (had == null || had.lastModified() <= f.lastModified()) {
						newest.put(cg, f);
						if (had != null)
							had.delete();
					} else {
						f.delete();
					}
				}
			}
			synchronized (known) {
				for (Map.Entry<Coord, File> e : newest.entrySet()) {
					if (!known.containsKey(e.getKey()))
						known.put(e.getKey(), e.getValue().getName().replaceFirst("\\.png$", ""));
				}
				keepDir = dir;
			}
		}
		return (keepDir);
	}

	static void remember(Coord cg, String nm) {
		synchronized (known) {
			known.put(cg, nm);
		}
	}

	static void keep(String nm, byte[] png) {
		File dir = keepDir;
		java.util.regex.Matcher m = KEPT.matcher(nm);
		if (dir == null || !m.matches())
			return;
		try {
			File tmp = new File(dir, nm + ".tmp");
			java.io.FileOutputStream out = new java.io.FileOutputStream(tmp);
			try {
				out.write(png);
			} finally {
				out.close();
			}
			File f = new File(dir, nm + ".png");
			f.delete();
			tmp.renameTo(f);
			Coord cg = new Coord(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
			String old;
			synchronized (known) {
				old = known.put(cg, nm);
			}
			if (old != null && !old.equals(nm))
				new File(dir, old + ".png").delete();
		} catch (IOException e) {
		}
	}
	public static final Tex bg = Resource.loadtex("gfx/hud/mmap/ptex");
	public static final Tex nomap = Resource.loadtex("gfx/hud/mmap/nomap");
	public static final Resource plx = Resource.load("gfx/hud/mmap/x");
	public Coord off = new Coord(0, 0), doff = new Coord(0, 0);
	boolean hidden = false, grid = false;;
	MapView mv;
	boolean dm = false, dragged = false;
	private Coord down = Coord.z;
	volatile boolean marking = false;			// the next click places a marker
	volatile List<Gob> shown = new ArrayList<Gob>();	// the things behind all the dots and pictures
	public int scale = 6;
	double scales[] = { 0.25, 0.35, 0.5, 0.66, 0.8, 0.9, 1, 1.1, 1.25, 1.5, 1.75, 2 };

	/* New minimap functions */
	public Set<Pair<Coord, Color>> profits = new HashSet<Pair<Coord, Color>>();
	public Set<Pair<Coord, String>> hherbs = new HashSet<Pair<Coord, String>>();
	public Map<String, Color> hcolors = new java.util.HashMap<String, Color>();
	public Set<Pair<Coord, Color>> players = new HashSet<Pair<Coord, Color>>();

	/* End of new functions */

	public double getScale() {
		return scales[scale];
	}

	public void setScale(int scale) {
		this.scale = Math.max(0, Math.min(scale, scales.length - 1));
	}

	static class Loader implements Runnable {
		Thread me = null;

		private InputStream getreal(String nm) throws IOException {
			if (!nm.matches("-?\\d+_-?\\d+_[0-9a-f]{12}"))
				throw (new FileNotFoundException("no minimap image " + nm));
			String host = Config.SERVER.contains(":") ? "[" + Config.SERVER + "]" : Config.SERVER;
			URL url = new URL("http", host, Config.MAP_PORT, "/mm/" + nm + ".png");
			URLConnection c = url.openConnection(java.net.Proxy.NO_PROXY);
			c.setConnectTimeout(5000);
			c.setReadTimeout(10000);
			c.addRequestProperty("User-Agent", "Haven/1.0");
			return (c.getInputStream());
		}

		private InputStream getcached(String nm) throws IOException {
			File dir = keepDir();
			if (dir != null && KEPT.matcher(nm).matches()) {
				File f = new File(dir, nm + ".png");
				if (f.exists())
					return new FileInputStream(f);
			}
			if (mappingSession > 0) {
				String fileName;
				if (gridsHashes.containsKey(nm)) {
					Coord coordinates = gridsHashes.get(nm);
					fileName = "tile_" + coordinates.x + "_" + coordinates.y;
				} else {
					fileName = nm;
				}

				File inputfile = new File("map/"
						+ Utils.sessdate(mappingSession) + "/" + fileName
						+ ".png");
				if (!inputfile.exists())
					throw (new FileNotFoundException("Minimap cache not found"));
				return new FileInputStream(inputfile);
			}
			throw (new FileNotFoundException("No resource cache installed"));
		}

		public void run() {
			try {
				while (true) {
					String grid;
					synchronized (grids) {
						grid = null;
						for (String cg : loading) {
							grid = cg;
							break;
						}
					}
					if (grid == null)
						break;
					try {
						InputStream in;
						boolean cached;
						try {
							in = getcached(grid);
							cached = true;
						} catch (FileNotFoundException e) {
							InputStream net = getreal(grid);
							java.io.ByteArrayOutputStream got = new java.io.ByteArrayOutputStream();
							try {
								byte[] b = new byte[8192];
								for (int r; (r = net.read(b)) > 0;)
									got.write(b, 0, r);
							} finally {
								net.close();
							}
							keep(grid, got.toByteArray());
							in = new java.io.ByteArrayInputStream(got.toByteArray());
							cached = false;
						}
						BufferedImage img;
						try {
							img = ImageIO.read(in);
						} finally {
							Utils.readtileof(in);
							in.close();
						}
						Tex tex = new TexI(img);
						synchronized (grids) {
							grids.put(grid, tex);
							loading.remove(grid);
						}
					} catch (IOException e) {
						synchronized (grids) {
							grids.put(grid, null);
							loading.remove(grid);
						}
					}
				}
			} finally {
				synchronized (this) {
					me = null;
				}
			}
		}

		void start() {
			synchronized (this) {
				if (me == null) {
					me = new HackThread(this, "Minimap loader");
					me.setDaemon(true);
					me.start();
				}
			}
		}

		void req(String nm) {
			synchronized (grids) {
				if (loading.contains(nm))
					return;
				loading.add(nm);
				start();
			}
		}
	}

	public static void newMappingSession() {
		long newSession = System.currentTimeMillis();
		String date = Utils.sessdate(newSession);
		mappingSession = newSession;
		gridsHashes.clear();
		coordHashes.clear();
	}

	public MiniMap(Coord c, Coord sz, Widget parent, MapView mv) {
		super(c, sz, parent);
		this.mv = mv;
		off = new Coord();
		newMappingSession();
		ui.minimap = this;
		Thread kt = new HackThread(new Runnable() { public void run() { keepDir(); } }, "Minimap keep");
		kt.setDaemon(true);
		kt.start();
	}
	
	public void unlink(){
		ui.minimap = null;
	}

	public static Tex getgrid(final String nm) {
		return (AccessController.doPrivileged(new PrivilegedAction<Tex>() {
			public Tex run() {
				synchronized (grids) {
					if (grids.containsKey(nm)) {
						return (grids.get(nm));
					} else {
						loader.req(nm);
						return (null);
					}
				}
			}
		}));
	}

	public Coord xlate(Coord c, boolean in) {
		if (in) {
			return c.div(getScale());
		} else {
			return c.mul(getScale());
		}
	}
	
	/** The tile under this point of the map. The same sums as in draw(). */
	Coord tile(Coord lc) {
		double scale = getScale();
		Coord ul = mv.mc.div(tileSize).add(off.div(scale)).sub(sz.div(scale).div(2));
		return new Coord((int)Math.floor(ul.x + lc.x / scale), (int)Math.floor(ul.y + lc.y / scale));
	}

	/** Where the middle of this tile is on the map. */
	Coord spot(Coord tile) {
		double scale = getScale();
		Coord ul = mv.mc.div(tileSize).add(off.div(scale)).sub(sz.div(scale).div(2));
		return new Coord((int)Math.ceil((tile.x - ul.x + 0.5) * scale - 0.5), (int)Math.ceil((tile.y - ul.y + 0.5) * scale - 0.5));
	}

	public static final int MAP_REACH_TILES = 50;
	public static final int MAP_GRIDS_AROUND = 1;

	private int[] reachableGrids() {
		Gob pl = ui.sess.glob.oc.getgob(mv.playergob);
		if (pl == null)
			return null;
		Coord at = MapView.mapAt(pl);
		int tx = Math.floorDiv(at.x, tileSize.x), ty = Math.floorDiv(at.y, tileSize.y);
		int gx = Math.floorDiv(tx, cmaps.x), gy = Math.floorDiv(ty, cmaps.y), a = MAP_GRIDS_AROUND;
		return new int[] {
			Math.min(gx - a, Math.floorDiv(tx - MAP_REACH_TILES, cmaps.x)), Math.min(gy - a, Math.floorDiv(ty - MAP_REACH_TILES, cmaps.y)),
			Math.max(gx + a, Math.floorDiv(tx + MAP_REACH_TILES, cmaps.x)), Math.max(gy + a, Math.floorDiv(ty + MAP_REACH_TILES, cmaps.y)) };
	}

	public void draw(GOut og) {
		int[] reach = reachableGrids();
		double scale = getScale();
		Coord hsz = sz.div(scale);

		Coord tc = mv.mc.div(tileSize).add(off.div(scale));
		Coord ulg = tc.div(cmaps);
		while ((ulg.x * cmaps.x) - tc.x + (hsz.x / 2) > 0)
			ulg.x--;
		while ((ulg.y * cmaps.y) - tc.y + (hsz.y / 2) > 0)
			ulg.y--;

		if (!hidden) {
			Coord s = bg.sz();
			for (int y = 0; (y * s.y) < sz.y; y++) {
				for (int x = 0; (x * s.x) < sz.x; x++) {
					og.image(bg, new Coord(x * s.x, y * s.y));
				}
			}
		}

		GOut g = og.reclip(og.ul.mul((1 - scale) / scale), hsz);
		g.gl.glPushMatrix();
		g.scale(scale);

		synchronized (caveTex()) {

			for (int y = ulg.y; (y * cmaps.y) - tc.y + (hsz.y / 2) < hsz.y; y++) {
				for (int x = ulg.x; (x * cmaps.x) - tc.x + (hsz.x / 2) < hsz.x; x++) {
					Coord cg = new Coord(x, y);
					Grid grid;
					synchronized (ui.sess.glob.map.req) {
						synchronized (ui.sess.glob.map.grids) {
							grid = ui.sess.glob.map.grids.get(cg);
							if ((grid == null) && (reach != null) && (x >= reach[0]) && (y >= reach[1]) && (x <= reach[2]) && (y <= reach[3]))
								ui.sess.glob.map.requestQuiet(cg);
						}
					}
					String mnm = null;

					if (grid == null) {
						synchronized (known) {
							mnm = known.get(cg);
						}
					} else {
						mnm = grid.mnm;
						if (mnm != null)
							remember(cg, mnm);
					}

					Tex tex = null;

					if (mnm != null) {
						caveTex().clear();
						tex = getgrid(mnm);
						if ((tex == null) && (grid != null)) {
							tex = grid.getTex();
						}
					} else {
						if (grid != null) {
							tex = grid.getTex();
							if (tex != null) {
								caveTex().put(cg, tex);
							}
						}
						tex = caveTex().get(cg);
					}

					if (tex == null)
						continue;

					if (!hidden)
						g.image(tex, cg.mul(cmaps).add(tc.inv())
								.add(hsz.div(2)));
				}
			}
		}
		// grid
		if (grid && !hidden) {
			g.chcolor(200, 32, 64, 255);
			Coord c1, c2;
			c1 = new Coord();
			c2 = new Coord(hsz.x, 0);
			for (int y = ulg.y + 1; (y * cmaps.y) - tc.y + (hsz.y / 2) < hsz.y; y++) {
				c1.y = (y * cmaps.y) - tc.y + (hsz.y / 2);
				c2.y = c1.y;
				g.line(c1, c2, 1);
			}
			c1 = new Coord();
			c2 = new Coord(0, hsz.y);
			for (int x = ulg.x + 1; (x * cmaps.x) - tc.x + (hsz.x / 2) < hsz.x; x++) {
				c1.x = (x * cmaps.x) - tc.x + (hsz.x / 2);
				c2.x = c1.x;
				g.line(c1, c2, 1);
			}
			g.chcolor();
		}
		// end of grid

		if ((!plx.loading) && (!hidden)) {
			synchronized (ui.sess.glob.party.memb) {
				for (Party.Member m : ui.sess.glob.party.memb.values()) {
					Coord ptc = m.getc();
					if (ptc == null)
						continue;
					ptc = ptc.div(tileSize).add(tc.inv()).add(hsz.div(2));
					g.chcolor(m.col.getRed(), m.col.getGreen(),
							m.col.getBlue(), 128);
					g.image(plx.layer(Resource.imgc).tex(),
							ptc.add(plx.layer(Resource.negc).cc.inv()));
					g.chcolor();
				}
			}
		}
		if (!hidden) {
			if (Config.show_minimap_radius) {
				KerriUtils.drawVisSquare(g, tc, hsz);
			}
			if (Config.show_minimap_profits) {
				KerriUtils.drawProfitMinimap(g, tc, hsz);
				KerriUtils.drawHerbsMinimap(g, tc, hsz);
			}
			if (Config.show_minimap_players) {
				KerriUtils.drawPlayersAtMinimap(g, tc, hsz);
			}
		}
		g.gl.glPopMatrix();
		if (!hidden) {
			MapMarks.draw(og, this);
			drawWalk(og);
			if (marking)
				MapMarks.drawPlacing(og, this, ui.mc.sub(parent.rootpos().add(this.c)));
		}
		super.draw(og);
	}

	public boolean isCave() {
		synchronized (caveTex()) {
			return !caveTex().isEmpty();
		}
	}

	public void saveCaveMaps() {
		synchronized (caveTex()) {
			Coord rc = null;
			String sess = Utils.sessdate(System.currentTimeMillis());
			File outputfile = new File("cave/" + sess);
			try {
				Writer currentSessionFile = new FileWriter(
						"cave/currentsession.js");
				currentSessionFile.write("var currentSessionC = '" + sess
						+ "';\n");
				currentSessionFile.close();
			} catch (IOException e1) {
			}
			outputfile.mkdirs();
			for (Coord c : caveTex().keySet()) {
				if (rc == null) {
					rc = c;
				}
				TexI tex = (TexI) caveTex().get(c);
				c = c.sub(rc);
				String fileName = "tile_" + c.x + "_" + c.y;
				outputfile = new File("cave/" + sess + "/" + fileName + ".png");
				try {
					ImageIO.write(tex.back, "png", outputfile);
				} catch (IOException e) {
				}
			}
		}
	}

	/** Starts or ends placing a marker. Was it going on? */
	boolean mark(boolean on) {
		boolean was = marking;
		marking = on && MapMarks.ready(ui);
		return was;
	}

	/** The herb, animal, character or whatever else is shown under this point, or null. */
	private Gob thing(Coord c) {
		Gob best = null;
		double min = Math.max(7, 10 * getScale());	// the size of the pictures
		Coord half = new Coord((int)(getScale() / 2), (int)(getScale() / 2));
		for (Gob g : shown) {
			if (ui.sess.glob.oc.getgob(g.id) != g)
				continue;
			double d = spot(MapView.mapAt(g).div(tileSize)).sub(half).dist(c);
			if (d <= min) {
				best = g;
				min = d;
			}
		}
		return best;
	}

	private void drawWalk(GOut g) {
		Errand e = Errand.current();
		if (!(e instanceof MapWalk))
			return;
		Gob pl = ui.sess.glob.oc.getgob(mv.playergob);
		Coord at = pl == null ? null : spot(MapView.mapAt(pl).div(tileSize));
		g.chcolor(255, 255, 255, 200);
		for (Coord c : ((MapWalk) e).ahead) {
			Coord to = spot(c.div(tileSize));
			if (at != null)
				g.line(at, to, 1);
			at = to;
		}
		Coord t = spot(((MapWalk) e).target.div(tileSize));
		g.chcolor(255, 60, 60, 255);
		g.line(t.sub(5, 5), t.add(5, 5), 2);
		g.line(t.add(-5, 5), t.add(5, -5), 2);
		g.chcolor();
	}

	/** Left: walk there, on release, because the same button also drags the map. Right: use what is shown there, or change that marker. */
	public boolean mousedown(Coord c, int button) {
		if (button == 1) {
			ui.grabmouse(this);
			dm = true;
			dragged = false;
			doff = down = c;
		} else if (button == 3 && !hidden) {
			if (mark(false))
				return true;
			Gob gob = thing(c);
			MapMarks.Mark m;
			if (gob != null) {
				MapUse.use(ui, gob);
				ui.firstOption.click(true);	// after use, which forgets the click before
			} else if ((m = MapMarks.at(this, c)) != null)
				MapMarks.MarkWindow.open(ui, this, c, m);
		}
		return (true);
	}

	public boolean mouseup(Coord c, int button) {
		if (dm) {
			ui.grabmouse(null);
			dm = false;
			if (button != 1 || dragged || hidden || !c.isect(Coord.z, sz))
				return true;
			if (mark(false))
				MapMarks.MarkWindow.open(ui, this, c, null);
			else if (Config.mapWalk || ui.modctrl)
				MapWalk.to(ui, tile(c).mul(tileSize).add(5, 5));
			return true;
		} else {
			return super.mouseup(c, button);
		}
	}

	public void mousemove(Coord c) {
		if (dm) {
			if (!dragged && c.dist(down) < 4)
				return;				// a hand is never quite still
			dragged = true;
			off = off.add(doff.sub(c));
			doff = c;
		} else {
			super.mousemove(c);
		}
	}

	/** Zooms, and what is under the mouse stays there. A map that follows the character keeps doing so. */
	public boolean mousewheel(Coord c, int amount) {
		double was = getScale();
		setScale(scale - (amount > 0 ? 1 : -1));
		double now = getScale();
		if (now != was && !off.equals(Coord.z)) {
			Coord m = c.sub(sz.div(2));
			off = new Coord((int)Math.round((off.x + m.x) / was * now) - m.x, (int)Math.round((off.y + m.y) / was * now) - m.y);
		}
		return true;
	}

	public void hide() {
		hidden = true;
	}

	public void show() {
		hidden = false;
	}
}
