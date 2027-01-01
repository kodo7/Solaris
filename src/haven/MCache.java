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

import haven.Resource.Tile;
import haven.Resource.Tileset;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.Inflater;

public class MCache {
	Tileset[] sets = null;
	Grid last = null;
	java.util.Map<Coord, Grid> req = new TreeMap<Coord, Grid>();
	public java.util.Map<Coord, Grid> grids = new TreeMap<Coord, Grid>();
	Session sess;
	Set<Overlay> ols = new HashSet<Overlay>();
	public static final Coord tileSize = new Coord(11, 11);
	public static final Coord cmaps = new Coord(100, 100);
	Random gen;
	java.util.Map<Integer, Defrag> fragbufs = new TreeMap<Integer, Defrag>();
	public static final Map<Integer, Color> colors = new TreeMap<Integer, Color>();

	public static final Coord tilesz = new Coord(11, 11);
	
	static {
		colors.put(0, new Color(0x3152a2)); // deep water
		colors.put(1, new Color(0x4480c8)); // shallow water
		colors.put(30, new Color(0x49bad8)); // shallow sea (our server: the lake's blues turned sea-green, as its pictures)
		colors.put(31, new Color(0x337eaa)); // sea
		colors.put(32, new Color(0x1f4c75)); // deep sea
		colors.put(33, new Color(0x000000)); // starfield, past the world's edge (our server: the user, 2026-12-14)
		// colors.put(5, new Color(125,125,125)); //mountain
		colors.put(8, new Color(160, 160, 160)); // stone paving
		colors.put(9, new Color(200, 200, 200)); // plowed
		colors.put(10, new Color(0x497937)); // coniferous forest
		colors.put(11, new Color(0x60864f)); // broadleaf forest
		colors.put(12, new Color(220, 220, 200)); // thicket
		colors.put(13, new Color(0x468d37)); // grass
		colors.put(14, new Color(0xac7664)); // moor
		colors.put(15, new Color(0x999927)); // heath
		colors.put(16, new Color(0x60ad8a)); // swamp 1
		colors.put(17, new Color(0x3d6242)); // swamp 2
		colors.put(18, new Color(0x5e6453)); // swamp 3
		colors.put(19, new Color(0xa67936)); // dirt
		colors.put(20, new Color(212, 164, 81)); // sand
		colors.put(21, new Color(212, 212, 212)); // house
		colors.put(22, new Color(160, 160, 160)); // cellar (our server)
		colors.put(24, new Color(80, 80, 80)); // mine
		colors.put(25, new Color(112, 116, 112)); // cave
		colors.put(26, new Color(125, 125, 125)); // mountain (our server)
		colors.put(254, new Color(0, 0, 0)); // void round a house's rooms (our server)
		colors.put(255, new Color(0, 0, 0)); // void
	}

	public class Overlay {
		Set<Overlay> list;
		public Coord c1, c2;
		public int mask;

		public Overlay(Coord c1, Coord c2, int mask) {
			this(ols, c1, c2, mask);
		}

		public Overlay(Set<Overlay> set, Coord c1, Coord c2, int mask) {
			this.list = set;
			this.c1 = c1;
			this.c2 = c2;
			this.mask = mask;
			set.add(this);
		}

		public void destroy() {
			list.remove(this);
			list = null;
		}

		public void update(Coord c1, Coord c2) {
			this.c1 = c1;
			this.c2 = c2;
		}
	}

	public class Grid {
		public int tiles[][];
		public Tile gcache[][];
		public Tile tcache[][][];
		public int ol[][];
		public Set<Overlay> ols = new HashSet<Overlay>();
		Collection<Gob> fo = new LinkedList<Gob>();
		boolean regged = false;
		public long lastreq = 0;
		public int reqs = 0;
		Coord gc;
		OCache oc = sess.glob.oc;
		String mnm;
		BufferedImage img;
		Tex tex;

		public Grid(Coord gc) {
			this.gc = gc;
			tiles = new int[cmaps.x][cmaps.y];
			ol = new int[cmaps.x][cmaps.y];
			gcache = new Tile[cmaps.x][cmaps.y];
			tcache = new Tile[cmaps.x][cmaps.y][];
		}

		public int gettile(Coord tc) {
			return (tiles[tc.x][tc.y]);
		}

		public int getol(Coord tc) {
			return (ol[tc.x][tc.y]);
		}

		public void remove() {
			if (regged) {
				oc.lrem(fo);
				regged = false;
			}
		}

		public void render() {
			img = TexI.mkbuf(cmaps);
			Graphics2D g = img.createGraphics();
			Coord c = new Coord();

			for (c.y = 0; c.y < cmaps.x; c.y++) {
				for (c.x = 0; c.x < cmaps.y; c.x++) {
					int id = tiles[c.x][c.y];
					Color col = colors.get(id);
					if (col == null) {
						col = new Color(255, 0, 255);
					}
					g.setColor(col);
					g.fillRect(c.x, c.y, 1, 1);
				}
			}
		}

		public Tex getTex() {
			if ((tex == null) && (img != null)) {
				tex = new TexI(img);
			}
			return tex;
		}

		public void makeflavor() {
			fo.clear();
			Coord c = new Coord(0, 0);
			Coord tc = gc.mul(cmaps);
			for (c.y = 0; c.y < cmaps.x; c.y++) {
				for (c.x = 0; c.x < cmaps.y; c.x++) {
					Tileset set = sets[tiles[c.x][c.y]];
					if (set.flavobjs.size() > 0) {
						Random rnd = mkrandoom(c);
						if (rnd.nextInt(set.flavprob) == 0) {
							Resource r = set.flavobjs.pick(rnd);
							Gob g = new Gob(sess.glob, c.add(tc).mul(tileSize),
									-1, 0);
							g.setattr(new ResDrawable(g, r));
							fo.add(g);
						}
					}
				}
			}
			if (!regged) {
				oc.ladd(fo);
				regged = true;
			}
		}

		public int randoom(Coord c, int r) {
			return (MCache.this.randoom(c.add(gc.mul(cmaps)), r));
		}

		public Random mkrandoom(Coord c) {
			return (MCache.this.mkrandoom(c.add(gc.mul(cmaps))));
		}
	}

	private Tileset loadset(String name, int ver) {
		Resource res = Resource.load(name, ver);
		res.loadwait();
		return (res.layer(Resource.tileset));
	}

	public MCache(Session sess) {
		this.sess = sess;
		sets = new Tileset[256];
		gen = new Random();
	}

	private static void initrandoom(Random r, Coord c) {
		r.setSeed(c.x);
		r.setSeed(r.nextInt() ^ c.y);
	}

	public int randoom(Coord c) {
		int ret;

		synchronized (gen) {
			initrandoom(gen, c);
			ret = Math.abs(gen.nextInt());
			return (ret);
		}
	}

	public int randoom(Coord c, int r) {
		return (randoom(c) % r);
	}

	public static Random mkrandoom(Coord c) {
		Random ret = new Random();
		initrandoom(ret, c);
		return (ret);
	}

	private void replace(Grid g) {
		if (g == last)
			last = null;
	}

	public void invalidate(Coord cc) {
		synchronized (req) {
			if (req.get(cc) == null)
				req.put(cc, new Grid(cc));
		}
	}

	public void invalblob(Message msg) {
		int type = msg.uint8();
		if (type == 0) {
			invalidate(msg.coord());
		} else if (type == 1) {
			Coord ul = msg.coord();
			Coord lr = msg.coord();
			trim(ul, lr);
		} else if (type == 2) {
			trimall();
		}
	}

	public Tile[] gettrans(Coord tc) {
		Grid g;
		synchronized (grids) {
			Coord gc = tc.div(cmaps);
			if ((last != null) && last.gc.equals(gc))
				g = last;
			else
				last = g = grids.get(gc);
		}
		if (g == null)
			return (null);
		Coord gtc = tc.mod(cmaps);
		if (g.tcache[gtc.x][gtc.y] == null) {
			int tr[][] = new int[3][3];
			for (int y = -1; y <= 1; y++) {
				for (int x = -1; x <= 1; x++) {
					if ((x == 0) && (y == 0))
						continue;
					int tn = gettilen(tc.add(new Coord(x, y)));
					if (tn < 0)
						return (null);
					tr[x + 1][y + 1] = tn;
				}
			}
			if (rank(tr[0][0]) >= rank(tr[1][0]))
				tr[0][0] = -1;
			if (rank(tr[0][0]) >= rank(tr[0][1]))
				tr[0][0] = -1;
			if (rank(tr[2][0]) >= rank(tr[1][0]))
				tr[2][0] = -1;
			if (rank(tr[2][0]) >= rank(tr[2][1]))
				tr[2][0] = -1;
			if (rank(tr[0][2]) >= rank(tr[0][1]))
				tr[0][2] = -1;
			if (rank(tr[0][2]) >= rank(tr[1][2]))
				tr[0][2] = -1;
			if (rank(tr[2][2]) >= rank(tr[2][1]))
				tr[2][2] = -1;
			if (rank(tr[2][2]) >= rank(tr[1][2]))
				tr[2][2] = -1;
			int bx[] = { 0, 1, 2, 1 };
			int by[] = { 1, 0, 1, 2 };
			int cx[] = { 0, 2, 2, 0 };
			int cy[] = { 0, 0, 2, 2 };
			ArrayList<Tile> buf = new ArrayList<Tile>();
			// The neighbours drawn over this tile: those that come before it in drawing order,
			// nearest first (as the game did by tile number; see rank).
			int mine = gettilen(tc);
			java.util.TreeSet<Integer> under = new java.util.TreeSet<Integer>(new java.util.Comparator<Integer>() {
				public int compare(Integer a, Integer b) { int c = Double.compare(rank(b), rank(a)); return (c != 0) ? c : (b - a); }
			});
			for (int[] col : tr)
				for (int n : col)
					if ((n >= 0) && (rank(n) < rank(mine)))
						under.add(n);
			for (int i : under) {
				if ((i >= sets.length) || (sets[i] == null) || (sets[i].btrans == null)
						|| (sets[i].ctrans == null))
					continue;
				int bm = 0, cm = 0;
				for (int o = 0; o < 4; o++) {
					if (tr[bx[o]][by[o]] == i)
						bm |= 1 << o;
					if (tr[cx[o]][cy[o]] == i)
						cm |= 1 << o;
				}
				if (bm != 0)
					buf.add(sets[i].btrans[bm - 1].pick(randoom(tc)));
				if (cm != 0)
					buf.add(sets[i].ctrans[cm - 1].pick(randoom(tc)));
			}
			g.tcache[gtc.x][gtc.y] = buf.toArray(new Tile[0]);
		}
		return (g.tcache[gtc.x][gtc.y]);
	}

	/** Sandstone Paving's tile number (the server's content/Tiles.SANDSTONE). */
	public static final int SANDSTONE_PAVING = 28;
	/** The sea's tile numbers (the server's content/Tiles.SEA_SHALLOW, SEA, SEA_DEEP: the user, 2026-12-14). */
	public static final int SEA_SHALLOW = 30, SEA = 31, SEA_DEEP = 32;
	/** True for any water: lake and river water (0 deep, 1 shallow) and the sea's three. */
	public static boolean isWater(int tile) { return (tile == 0) || (tile == 1) || (tile == SEA_SHALLOW) || (tile == SEA) || (tile == SEA_DEEP); }
	/** True for water too deep to walk in: deep water and the sea and deep sea (the shallow sea is waded). */
	public static boolean isDeep(int tile) { return (tile == 0) || (tile == SEA) || (tile == SEA_DEEP); }

	/**
	 * Where a kind of ground comes in drawing order: a tile's edge is drawn over its neighbours that
	 * come after it. That is its tile number, but for Sandstone Paving, which is drawn just after
	 * Stone Paving (8), so that its edges look exactly like stone paving's (the user, 2026-12-14);
	 * and for the sea's three, drawn among the lake's water (deep 0, shallow 1), deep sea first, so
	 * their edges look like the lake water's against the shore and against each other (the user,
	 * 2026-12-14).
	 */
	static double rank(int tile) {
		if (tile == SEA_DEEP) return 0.25;
		if (tile == SEA) return 0.5;
		if (tile == SEA_SHALLOW) return 0.75;
		return (tile == SANDSTONE_PAVING) ? 8.5 : tile;
	}

	public Tile getground(Coord tc) {
		Grid g;
		synchronized (grids) {
			Coord gc = tc.div(cmaps);
			if ((last != null) && last.gc.equals(gc))
				g = last;
			else
				last = g = grids.get(gc);
		}
		if (g == null)
			return (null);
		Coord gtc = tc.mod(cmaps);
		if (g.gcache[gtc.x][gtc.y] == null) {
			Tileset ts = sets[g.gettile(gtc)];
			g.gcache[gtc.x][gtc.y] = ts.ground.pick(randoom(tc));
		}
		return (g.gcache[gtc.x][gtc.y]);
	}

	public int gettilen(Coord tc) {
		Grid g;
		synchronized (grids) {
			Coord gc = tc.div(cmaps);
			if ((last != null) && last.gc.equals(gc))
				g = last;
			else
				last = g = grids.get(gc);
		}
		if (g == null)
			return (-1);
		return (g.gettile(tc.mod(cmaps)));
	}

	public Tileset gettile(Coord tc) {
		int tn = gettilen(tc);
		if (tn == -1)
			return (null);
		return (sets[tn]);
	}

	public int getol(Coord tc) {
		Grid g;
		synchronized (grids) {
			Coord gc = tc.div(cmaps);
			if ((last != null) && last.gc.equals(gc))
				g = last;
			else
				last = g = grids.get(gc);
		}
		if (g == null)
			return (-1);
		int ol = g.getol(tc.mod(cmaps));
		for (Overlay lol : ols) {
			if (tc.isect(lol.c1, lol.c2.add(lol.c1.inv()).add(new Coord(1, 1))))
				ol |= lol.mask;
		}
		return (ol);
	}

	public void mapdata2(Message msg) {
        Coord c = msg.coord();
        String mmname = msg.string().intern();
        if (mmname.equals(""))
            mmname = null;
        int[] pfl = new int[256];
        while (true) {
            int pidx = msg.uint8();
            if (pidx == 255)
                break;
            pfl[pidx] = msg.uint8();
        }
        boolean ok = true;
        Message blob = new Message(0);
        while(true) {
            try {
                    Inflater z = new Inflater();
                    z.setInput(msg.blob, msg.off, msg.blob.length - msg.off);
                    byte[] buf = new byte[10000];
                    while(true) {
                        try {
                            int len;
                            if((len = z.inflate(buf)) == 0) {
                                if(!z.finished())
                                    throw(new RuntimeException("Got unterminated map blob"));
                                break;
                            }
                            blob.addbytes(buf, 0, len);
                        } catch(java.util.zip.DataFormatException e) {
                            throw(new RuntimeException("Got malformed map blob", e));
                        }
                    }
                break;
            } catch (RuntimeException e) {
                ok = false;
                msg.off += 2;
            }
        }
        Grid got = null;
        synchronized (req) {
            synchronized (grids) {
                if (req.containsKey(c)) {
                    unanswered.remove(c);
                    int i = 0;
                    Grid g = req.get(c);
                    g.mnm = mmname;
                    for (int y = 0; y < cmaps.y; y++) {
                        for (int x = 0; x < cmaps.x; x++) {
                            g.tiles[x][y] = blob.uint8();
                        }
                    }
                    for (int y = 0; y < cmaps.y; y++) {
                        for (int x = 0; x < cmaps.x; x++)
                            g.ol[x][y] = 0;
                    }
                    if(ok) {while (true) {
                        int pidx = blob.uint8();
                        if (pidx == 255)
                            break;
                        int fl = pfl[pidx];
                        int type = blob.uint8();
                        Coord c1 = new Coord(blob.uint8(), blob.uint8());
                        Coord c2 = new Coord(blob.uint8(), blob.uint8());
                        int ol;
                        if (type == 0) {
                            if ((fl & 1) == 1)
                                ol = 2;
                            else
                                ol = 1;
                        } else if (type == 1) {
                            if ((fl & 1) == 1)
                                ol = 8;
                            else
                                ol = 4;
                        } else {
                            throw (new RuntimeException("Unknown plot type "
                                    + type));
                        }
                        for (int y = c1.y; y <= c2.y; y++) {
                            for (int x = c1.x; x <= c2.x; x++) {
                                g.ol[x][y] |= ol;
                            }
                        }
                        new Overlay(g.ols, c1, c2, ol);
                    }//while
                    }
                    req.remove(c);
                    g.makeflavor();
                    if (grids.containsKey(c))
                        minedDust(grids.get(c), g);
                    if (grids.containsKey(c)) {
                        grids.get(c).remove();
                        replace(grids.remove(c));
                    }
                    grids.put(c, g);
                    g.render();
                    got = g;
                }
            }
        }
        if (got != null && got.mnm != null)		// (above ground: caves and houses have no picture)
            MapBiome.keep(c, got.tiles, setnames);
    }

	/** A part of the map sent again: each rock tile in it now mine floor gets a little dust (MineDust; the user, 2026-12-31). */
	private void minedDust(Grid was, Grid now) {
		if (!Config.tileEffects || was == null || was.tiles == null || now.tiles == null) return;	// (Options > Video > Tile Effects off: none)
		java.util.List<Coord> hit = new ArrayList<Coord>();
		for (int y = 0; y < cmaps.y; y++)
			for (int x = 0; x < cmaps.x; x++) {
				int a = was.tiles[x][y], b = now.tiles[x][y];
				if (a == b) continue;
				if (MineDust.mined(setnames[a], setnames[b])) {
					hit.add(now.gc.mul(cmaps).add(x, y));
					if (hit.size() > MineDust.MASS_CHANGE) return;	// (many at once: not mining)
				}
			}
		for (Coord tc : hit)
			MineDust.add(tc);
	}

	public void mapdata(Message msg) {
		long now = System.currentTimeMillis();
		int pktid = msg.int32();
		int off = msg.uint16();
		int len = msg.uint16();
		Defrag fragbuf;
		synchronized (fragbufs) {
			if ((fragbuf = fragbufs.get(pktid)) == null) {
				fragbuf = new Defrag(len);
				fragbufs.put(pktid, fragbuf);
			}
			fragbuf.add(msg.blob, 8, msg.blob.length - 8, off);
			fragbuf.last = now;
			if (fragbuf.done()) {
				mapdata2(fragbuf.msg());
				fragbufs.remove(pktid);
			}

			/* Clean up old buffers */
			for (Iterator<Map.Entry<Integer, Defrag>> i = fragbufs.entrySet()
					.iterator(); i.hasNext();) {
				Map.Entry<Integer, Defrag> e = i.next();
				Defrag old = e.getValue();
				if (now - old.last > 10000)
					i.remove();
			}
		}
	}

	public void tilemap(Message msg) {
		while (!msg.eom()) {
			int id = msg.uint8();
			String resnm = msg.string();
			int resver = msg.uint16();
			if (id == 11) {
				resnm = "gfx/tiles/wald/leaf";
				resver = 6;
			}
			sets[id] = loadset(resnm, resver);
			setnames[id] = resnm;
		}
	}

	/** Each tile number's picture name, as the server named it (Ambience: which tiles are the sea). */
	final String[] setnames = new String[256];

	/** What water this tile is (Water): 1 a lake's or river's shallows, 2 its deep, 3 the shallow sea, 4 the sea or deep sea; 0 not water. */
	public int waterAt(Coord tc) {
		int tn = gettilen(tc);
		if (tn < 0) return (0);
		String n = setnames[tn];
		if (n == null || !n.startsWith("gfx/tiles/water/")) return (0);
		if (n.equals("gfx/tiles/water/water")) return (1);
		if (n.equals("gfx/tiles/water/deep")) return (2);
		if (n.equals("gfx/tiles/water/ssea")) return (3);
		if (n.equals("gfx/tiles/water/sea") || n.equals("gfx/tiles/water/dsea")) return (4);
		return (0);
	}

	/** Is this tile the sea (shallow, open or deep: gfx/tiles/water/ssea, sea, dsea)? 1 shallow, 2 open or deep, 0 not. */
	public int seaAt(Coord tc) {
		int tn = gettilen(tc);
		if (tn < 0) return (0);
		String n = setnames[tn];
		if (n == null) return (0);
		if (n.equals("gfx/tiles/water/ssea")) return (1);
		if (n.equals("gfx/tiles/water/sea") || n.equals("gfx/tiles/water/dsea")) return (2);
		return (0);
	}

	public void trimall() {
		synchronized (req) {
			synchronized (grids) {
				for (Grid g : req.values())
					g.remove();
				for (Grid g : grids.values())
					g.remove();
				grids.clear();
				req.clear();
			}
		}
		synchronized (MiniMap.caveTex()) {
			MiniMap.caveTex().clear();
		}
		UI.getInstance().mapview.resetcam();
	}

	public void trim(Coord ul, Coord lr) {
		synchronized (grids) {
			for (Iterator<Map.Entry<Coord, Grid>> i = grids.entrySet()
					.iterator(); i.hasNext();) {
				Map.Entry<Coord, Grid> e = i.next();
				Coord gc = e.getKey();
				Grid g = e.getValue();
				if ((gc.x < ul.x) || (gc.y < ul.y) || (gc.x > lr.x)
						|| (gc.y > lr.y)) {
					i.remove();
					g.remove();
				}
			}
		}
		synchronized (req) {
			for (Iterator<Map.Entry<Coord, Grid>> i = req.entrySet().iterator(); i
					.hasNext();) {
				Map.Entry<Coord, Grid> e = i.next();
				Coord gc = e.getKey();
				Grid g = e.getValue();
				if ((gc.x < ul.x) || (gc.y < ul.y) || (gc.x > lr.x)
						|| (gc.y > lr.y)) {
					i.remove();
					g.remove();
				}
			}
		}
	}

	public void request(Coord gc) {
		synchronized (req) {
			if (!req.containsKey(gc))
				req.put(gc, new Grid(gc));
		}
	}

	/** Grids asked for and never sent (the server only sends those near the player), and when they were given up on. */
	private final Map<Coord, Long> unanswered = new TreeMap<Coord, Long>();	// (TreeMap: Coord has no hashCode, so a HashMap never matched and the same grid was asked for again and again)
	/** How long a grid the server did not send is left alone before the minimap asks again. */
	public static final long UNANSWERED_WAIT = 30000;

	/**
	 * As request, for the minimap: a grid the server did not send (out of its range) is not asked
	 * for again until UNANSWERED_WAIT has passed, rather than over and over every frame.
	 */
	public void requestQuiet(Coord gc) {
		synchronized (req) {
			Long t = unanswered.get(gc);
			if (t != null && System.currentTimeMillis() - t < UNANSWERED_WAIT)
				return;
			if (!req.containsKey(gc))
				req.put(gc, new Grid(gc));
		}
	}

	public void sendreqs() {
		long now = System.currentTimeMillis();
		synchronized (req) {
			for (Iterator<Map.Entry<Coord, Grid>> i = req.entrySet().iterator(); i
					.hasNext();) {
				Map.Entry<Coord, Grid> e = i.next();
				Coord c = e.getKey();
				Grid gr = e.getValue();
				if (now - gr.lastreq > 1000) {
					gr.lastreq = now;
					if (++gr.reqs >= 5) {
						i.remove();
						unanswered.put(c, now);	// (not sent: the minimap leaves it alone a while)
					} else {
						Message msg = new Message(Session.MSG_MAPREQ);
						msg.addcoord(c);
						sess.sendmsg(msg);
					}
				}
			}
		}
	}
}
