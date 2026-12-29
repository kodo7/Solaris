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
import java.util.HashMap;
import java.util.HashSet;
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
	static Coord mappingStartPoint = null;
	static long mappingSession = 0;
	static Map<String, Coord> gridsHashes = new TreeMap<String, Coord>();
	static Map<Coord, String> coordHashes = new TreeMap<Coord, String>();
	static Map<Coord, Tex> caveTex = new TreeMap<Coord, Tex>();

	/*
	 * The minimap is kept between sessions (the user, 2026-11-27). Every picture fetched from the
	 * server is saved as map/<server>/<world>/<name>.png, where its name is "gridx_gridy_fingerprint"
	 * (our server's names: the grid's real place, and a fingerprint of what it shows). On the next
	 * start they are read back, so everything explored shows at once, wherever one is. A picture
	 * is fetched again only when the server names a new one for that grid (it changed); the old
	 * file is then deleted. <world> comes from the server (/mm/world.txt): a new world starts with
	 * a blank map. Only what this player has seen is ever saved.
	 */
	static final Map<Coord, String> known = new TreeMap<Coord, String>();	// grid -> its picture's name, as last seen (TreeMap: Coord has equals but no hashCode, so a HashMap never found a grid by a new Coord: the kept map vanished once out of sight; the user, 2026-12-05)
	static volatile File keepDir = null;
	static long keepTried = 0;	// when it was last looked for (looked for again a minute later while not found: the server may be starting)
	static final java.util.regex.Pattern KEPT = java.util.regex.Pattern.compile("(-?\\d+)_(-?\\d+)_[0-9a-f]{12}");

	/* The folder for this server's world, made and read the first time (null: not known, nothing is kept). */
	static final Object keepLock = new Object();
	static File keepDir() {
		synchronized (keepLock) {	// (the first one asking finds it; any other waits for it: the game itself never asks)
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
			Map<Coord, File> newest = new TreeMap<Coord, File>();	// one per grid: the newest (an older one left behind is deleted)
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
					if (!known.containsKey(e.getKey()))	// (one seen this session already wins)
						known.put(e.getKey(), e.getValue().getName().replaceFirst("\\.png$", ""));
				}
				keepDir = dir;
			}
		}
		return (keepDir);
	}

	/* A grid's picture, as the server names it now (it is in view). */
	static void remember(Coord cg, String nm) {
		synchronized (known) {
			known.put(cg, nm);
		}
	}

	/* Saves a picture fetched from the server, in place of any older one of the same grid. */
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
	boolean dm = false;
	public int scale = 4;
	double scales[] = { 0.5, 0.66, 0.8, 0.9, 1, 1.1, 1.25, 1.5, 1.75, 2 };

	/* New minimap functions */
	public Set<Pair<Coord, Color>> profits = new HashSet<Pair<Coord, Color>>();
	public Set<Pair<Coord, String>> hherbs = new HashSet<Pair<Coord, String>>();
	public Map<String, Color> hcolors = new java.util.HashMap<String, Color>();	// icon picture -> its circle colour (haven.ini)
	public Set<Pair<Coord, Color>> players = new HashSet<Pair<Coord, Color>>();

	/* End of new functions */

	/** The zoom as shown: it glides to the step picked (scale) as the map's does (the user, 2026-12-28). */
	private double shown = -1, shownv = 0;
	private long zlast = 0;

	public double getScale() {
		return (shown < 0) ? scales[scale] : shown;
	}

	/** Each frame: the shown zoom a step nearer the one picked. */
	void glideScale() {
		double t = scales[scale];
		long now = System.nanoTime();
		double dt = (zlast == 0) ? 0 : Math.min(0.1, (now - zlast) / 1e9);
		zlast = now;
		if (shown < 0) { shown = t; return; }
		if (shown == t && shownv == 0) return;
		double[] sv = MapView.spring(shown, shownv, t, dt);	// (the same soft spring as the map's zoom)
		shown = sv[0];
		shownv = sv[1];
	}

	public void setScale(int scale) {
		this.scale = Math.max(0, Math.min(scale, scales.length - 1));
	}

	static class Loader implements Runnable {
		Thread me = null;

		/*
		 * A minimap image not saved on this computer: downloaded from our own game server's map
		 * web server (Config.SERVER, port Config.MAP_PORT), and from nowhere else. Only names the
		 * server makes (grid x, grid y, fingerprint) are asked for.
		 */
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
			if (dir != null && KEPT.matcher(nm).matches()) {	// kept from before (see keepDir)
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
							keep(grid, got.toByteArray());	// (kept for next time: see keepDir)
							in = new java.io.ByteArrayInputStream(got.toByteArray());
							cached = false;
						}
						BufferedImage img;
						try {
							img = ImageIO.read(in);
							// (the old copy into a dated session folder is gone: every picture is kept by keep() instead,
							// and a failed copy there used to lose the picture altogether)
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
		mappingSession = newSession;	// (no dated session folders any more: the map is kept by world, see keepDir)
		gridsHashes.clear();
		coordHashes.clear();
	}

	public MiniMap(Coord c, Coord sz, Widget parent, MapView mv) {
		super(c, sz, parent);
		this.mv = mv;
		off = new Coord();
		newMappingSession();
		ui.minimap = this;
		Thread kt = new HackThread(new Runnable() { public void run() { keepDir(); } }, "Minimap keep");	// (the saved map read back, without holding up the game)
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
	
	private Coord localToReal(Coord lc) {
		Gob pl = ui.sess.glob.oc.getgob(mv.playergob);
		if (pl == null) return Coord.z;
		Coord at = MapView.mapAt(pl);
		return at.add(lc.sub(at.div(tileSize).add(mv.mc.div(tileSize).add(off.div(scales[scale])).inv()).add(sz.div(scales[scale]).div(2))).mul(tileSize));
	}

	/** How far from the character, in tiles, the server sends map grids (its map_range, 50 by default). */
	public static final int MAP_REACH_TILES = 50;
	/** And always the grids this many round the character's own (the 3 x 3: the server's MAP_GRIDS_AROUND). */
	public static final int MAP_GRIDS_AROUND = 1;

	/**
	 * The grids the server will send: the 3 x 3 round the character's grid, and any within
	 * MAP_REACH_TILES of the character (as the server's World.mapGrids). Only these are
	 * asked for; asking for every grid on a big, zoomed-out minimap sent hundreds of requests a
	 * second while it was dragged, and the server disconnected the client for flooding it (Vatas,
	 * 2026-12-12). Null: where the character is is not known yet (ask for nothing).
	 */
	private int[] reachableGrids() {
		Gob pl = ui.sess.glob.oc.getgob(mv.playergob);
		if (pl == null)
			return null;
		Coord at = MapView.mapAt(pl);	// (where they are drawn: a boat's passenger rides along with it, their own spot stays where they got in: 2026-12-13)
		int tx = Math.floorDiv(at.x, tileSize.x), ty = Math.floorDiv(at.y, tileSize.y);
		int gx = Math.floorDiv(tx, cmaps.x), gy = Math.floorDiv(ty, cmaps.y), a = MAP_GRIDS_AROUND;
		return new int[] {
			Math.min(gx - a, Math.floorDiv(tx - MAP_REACH_TILES, cmaps.x)), Math.min(gy - a, Math.floorDiv(ty - MAP_REACH_TILES, cmaps.y)),
			Math.max(gx + a, Math.floorDiv(tx + MAP_REACH_TILES, cmaps.x)), Math.max(gy + a, Math.floorDiv(ty + MAP_REACH_TILES, cmaps.y)) };
	}

	public void draw(GOut og) {
		glideScale();
		int[] reach = reachableGrids();
		double scale = getScale();
		Coord hsz = sz.div(scale);

		// Where its middle is, to a fraction of a tile (the camera's exact place: MapView.camf), so it
		// scrolls smoothly as the character walks rather than a tile at a time (the user, 2026-12-28):
		// whole tiles here, the fraction moved on the screen below (glTranslated).
		double tcx = (mv.mc.x + mv.camfx) / tileSize.x + off.x / scale, tcy = (mv.mc.y + mv.camfy) / tileSize.y + off.y / scale;
		Coord tc = new Coord((int) Math.floor(tcx), (int) Math.floor(tcy));
		double tfx = tcx - tc.x, tfy = tcy - tc.y;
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
		g.gl.glTranslated(-tfx, -tfy, 0);	// (the fraction of a tile: smooth scrolling)

		synchronized (caveTex) {

			for (int y = ulg.y; (y * cmaps.y) - tc.y + (hsz.y / 2) < hsz.y; y++) {
				for (int x = ulg.x; (x * cmaps.x) - tc.x + (hsz.x / 2) < hsz.x; x++) {
					Coord cg = new Coord(x, y);
					if (mappingStartPoint == null) {
						mappingStartPoint = new Coord(cg);
					}
					Grid grid;
					synchronized (ui.sess.glob.map.req) {
						synchronized (ui.sess.glob.map.grids) {
							grid = ui.sess.glob.map.grids.get(cg);
							if ((grid == null) && (reach != null) && (x >= reach[0]) && (y >= reach[1]) && (x <= reach[2]) && (y <= reach[3]))
								ui.sess.glob.map.requestQuiet(cg);	// (only grids the server sends, near the character: see reachableGrids)
						}
					}
					String mnm = null;

					if (grid == null) {	// not loaded (out of sight): as it was last seen, if ever (see keepDir)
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
						caveTex.clear();
						tex = getgrid(mnm);
						if ((tex == null) && (grid != null)) {
							tex = grid.getTex();
						}
					} else {
						if (grid != null) {
							tex = grid.getTex();
							if (tex != null) {
								caveTex.put(cg, tex);
							}
						}
						tex = caveTex.get(cg);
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
		super.draw(og);
	}

	public boolean isCave() {
		synchronized (caveTex) {
			return !caveTex.isEmpty();
		}
	}

	public void saveCaveMaps() {
		synchronized (caveTex) {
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
			for (Coord c : caveTex.keySet()) {
				if (rc == null) {
					rc = c;
				}
				TexI tex = (TexI) caveTex.get(c);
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

	public boolean mousedown(Coord c, int button) {
		if (button == 1) {
			if (ui.modctrl) {	// (Loontick) Ctrl+click walks there; a plain drag moves the map
				Coord tc = localToReal(c);
				if (Config.pathfinder) {
					// Loontick's pathfinder: walk there around obstacles.
					if (mv.walk != null) mv.walk.stopPF();
					ui.m_util.wait(60);
					mv.startWalk(new addons.PathWalker(ui.m_util, tc));
					mv.walk.start();
				} else {
					mv.map_abs_click(tc.x, tc.y, button, 0);
				}
				return false;
			} else {
				ui.grabmouse(this);
				dm = true;
				doff = c;
			}
		}
		return (true);
	}

	public boolean mouseup(Coord c, int button) {
		if (dm) {
			ui.grabmouse(null);
			dm = false;
			return true;
		} else {
			return super.mouseup(c, button);
		}
	}

	public void mousemove(Coord c) {
		if (dm) {
			off = off.add(doff.sub(c));
			doff = c;
		} else {
			super.mousemove(c);
		}
	}

	public void hide() {
		hidden = true;
	}

	public void show() {
		hidden = false;
	}
}
