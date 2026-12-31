package haven;

import static haven.MCache.cmaps;
import static haven.MCache.tileSize;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The name of the ground on the minimap: under the character, or under the mouse while it is over the map. So that it
 * can still be told once out of sight, the ground of each grid above ground is kept next to its picture
 * (MiniMap.keepDir) as "gridx_gridy.ground", by name: the server's tile numbers can change.
 */
class MapBiome {
	/** A grid's ground: the names found in it, and which of them each tile is. */
	private static class Ground {
		final String[] names;
		final byte[] tiles;	// row by row

		Ground(String[] names, byte[] tiles) {
			this.names = names;
			this.tiles = tiles;
		}
	}

	private static final Map<Coord, Ground> grounds = new TreeMap<Coord, Ground>();	// by grid; null: none kept
	private static final TreeSet<Coord> unsaved = new TreeSet<Coord>();
	private static Thread writer = null;
	private static final Map<String, Tex> labels = new HashMap<String, Tex>();
	private static final Map<String, String> NAMES = new HashMap<String, String>();	// where the folder's name will not do

	static {
		String[] names = {
			"water/water", "Shallow Water", "water/deep", "Deep Water",
			"water/ssea", "Shallow Sea", "water/sea", "Sea", "water/dsea", "Deep Sea",
			"wald/wald", "Conifer Forest", "wald/leaf", "Leaf Forest", "dwald", "Thicket",
			"grass", "Grassland", "playa", "Sand", "plowed", "Plowed Field", "gold", "Gold Paving",
			"floor-stone/stone", "Stone Paving", "floor-stone/sandstone", "Sandstone Paving",
			"floor-wood", "Wooden Floor", "floor-terracotta", "Terracotta Floor", "floor-mine", "Mine Floor",
		};
		for (int i = 0; i < names.length; i += 2)
			NAMES.put(names[i], names[i + 1]);
	}

	static void draw(GOut g, MiniMap mm, MapView mv) {
		MCache map = mm.ui.sess.glob.map;
		Gob pl = mm.ui.sess.glob.oc.getgob(mv.playergob);
		Coord mouse = mm.ui.mc.sub(mm.parent.rootpos().add(mm.c));
		Coord tc;
		if (mouse.isect(Coord.z, mm.sz))
			tc = mm.tile(mouse);
		else if (pl != null)
			tc = MapView.mapAt(pl).div(tileSize);
		else
			return;
		String name = friendly(ground(map, tc, FogOfWar.surface(map, pl) != null));
		if (name == null)
			return;
		Tex text = labels.get(name);
		if (text == null)
			labels.put(name, text = Text.render(name).tex());
		MapMarks.banner(g, mm, text, mm.marking ? text.sz().y + 8 : 4);	// (while marking, below the hint)
	}

	/** The server's name of the ground at a tile (gfx/tiles/...), or null where it is not known. */
	private static String ground(MCache map, Coord tc, boolean surface) {
		int n = map.gettilen(tc);
		if (n >= 0)
			return map.setnames[n];
		if (!surface)	// what is kept is the ground above, which may be at the same coordinates as a cave or house
			return null;
		Ground g = kept(tc.div(cmaps));
		if (g == null)
			return null;
		Coord c = tc.mod(cmaps);
		int i = g.tiles[c.y * cmaps.x + c.x] & 0xff;
		return i < g.names.length ? g.names[i] : null;
	}

	/** "gfx/tiles/water/ssea" is "Shallow Sea". Null: nothing to say (the void, past the world's edge). */
	static String friendly(String res) {
		if (res == null || !res.startsWith("gfx/tiles/"))
			return null;
		String path = res.substring("gfx/tiles/".length());
		int slash = path.indexOf('/');
		String kind = slash < 0 ? path : path.substring(0, slash), last = path.substring(path.lastIndexOf('/') + 1);
		if (kind.equals("nil") || kind.equals("starfield") || last.length() == 0)
			return null;
		String name = NAMES.containsKey(path) ? NAMES.get(path) : NAMES.get(kind);
		if (name != null)
			return name;
		name = Character.toUpperCase(last.charAt(0)) + last.substring(1);
		return kind.equals("brick") && slash >= 0 ? name + " Brick Paving" : name;
	}

	/** A grid above ground, as the server has just sent it. A thread of its own writes it down. */
	static void keep(Coord gc, int[][] tiles, String[] setnames) {
		List<String> names = new ArrayList<String>();
		int[] index = new int[setnames.length];	// by tile number: 1 + its place in names
		byte[] ground = new byte[cmaps.x * cmaps.y];
		for (int i = 0; i < ground.length; i++) {
			int n = tiles[i % cmaps.x][i / cmaps.x];
			if (index[n] == 0) {
				names.add(setnames[n] == null ? "" : setnames[n]);
				index[n] = names.size();
			}
			ground[i] = (byte) (index[n] - 1);
		}
		synchronized (grounds) {
			grounds.put(gc, new Ground(names.toArray(new String[0]), ground));
			unsaved.add(gc);
			grounds.notifyAll();
			if (writer == null) {
				writer = new HackThread(new Runnable() { public void run() { write(); } }, "Ground keep");
				writer.setDaemon(true);
				writer.start();
			}
		}
	}

	private static void write() {
		try {
			while (true) {
				Coord gc;
				Ground ground;
				synchronized (grounds) {
					while (unsaved.isEmpty())
						grounds.wait();
					gc = unsaved.first();
					ground = grounds.get(gc);
				}
				File dir = MiniMap.keepDir();
				if (dir == null) {		// which world this is is not known yet: it waits
					Thread.sleep(10000);
					continue;
				}
				boolean saved = save(new File(dir, file(gc)), ground);
				synchronized (grounds) {
					if (grounds.get(gc) == ground) {	// (not sent anew meanwhile)
						unsaved.remove(gc);
						if (saved)
							grounds.remove(gc);		// read back when asked for
					}
				}
			}
		} catch (InterruptedException e) {
		}
	}

	private static String file(Coord gc) {
		return gc.x + "_" + gc.y + ".ground";
	}

	private static boolean save(File f, Ground ground) {
		File tmp = new File(f.getPath() + ".tmp");
		try {
			DataOutputStream out = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(tmp)));
			try {
				out.writeShort(ground.names.length);
				for (String name : ground.names)
					out.writeUTF(name);
				out.write(ground.tiles);
			} finally {
				out.close();
			}
			f.delete();
			if (!tmp.renameTo(f))
				throw new IOException("could not rename " + tmp);
			return true;
		} catch (IOException e) {
			System.out.println("[map] could not save " + f + ": " + e);
			return false;
		}
	}

	/** The ground of a grid that is not loaded, as it was last sent. Null: none kept. */
	private static Ground kept(Coord gc) {
		synchronized (grounds) {
			if (grounds.containsKey(gc))
				return grounds.get(gc);
			File dir = MiniMap.keepDir;
			if (dir == null)
				return null;
			File f = new File(dir, file(gc));
			Ground ground = null;
			if (f.exists()) {
				try {
					ground = read(f);
				} catch (IOException e) {
					System.out.println("[map] could not read " + f + ": " + e);
				}
			}
			grounds.put(gc, ground);
			return ground;
		}
	}

	private static Ground read(File f) throws IOException {
		InputStream file = new FileInputStream(f);
		try {
			DataInputStream in = new DataInputStream(new GZIPInputStream(file));
			String[] names = new String[in.readUnsignedShort()];
			for (int i = 0; i < names.length; i++)
				names[i] = in.readUTF();
			byte[] tiles = new byte[cmaps.x * cmaps.y];
			in.readFully(tiles);
			return new Ground(names, tiles);
		} finally {
			file.close();
		}
	}
}
