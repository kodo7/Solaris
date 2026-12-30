package haven;

import static haven.MCache.cmaps;
import static haven.MCache.tileSize;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.util.BitSet;
import java.util.Map;
import java.util.TreeMap;

import javax.media.opengl.GL;

/**
 * The minimap's fog of war (Options > General > Map): what our characters have not had in sight since the client
 * started, or since it was reset (a key, Options > Keys), is grayed. Recorded also while the option is off. In memory
 * only, and one for all accounts (static on purpose, as MiniMap.known).
 */
class FogOfWar {
	static final int SIGHT = 60;	// tiles to each side (KerriUtils.drawVisSquare)
	private static final Color GRAY = new Color(48, 48, 48, 128);
	private static final Map<Coord, Shade> shades = new TreeMap<Coord, Shade>();	// by grid
	private static final Shade unseen = new Shade();	// for all the grids never in sight

	/** A grid's tiles, a bit each: seen or not. And the texture made of them, opaque where not. */
	private static class Shade extends TexGL {
		final BitSet seen = new BitSet(cmaps.x * cmaps.y);

		Shade() {
			super(cmaps);
		}

		protected void fill(GOut g) {
			ByteBuffer alpha = ByteBuffer.allocate(tdim.x * tdim.y);
			for (int y = 0; y < cmaps.y; y++) {
				for (int x = 0; x < cmaps.x; x++) {
					if (!seen.get(y * cmaps.x + x))
						alpha.put(y * tdim.x + x, (byte) 255);
				}
			}
			g.gl.glTexImage2D(GL.GL_TEXTURE_2D, 0, GL.GL_ALPHA, tdim.x, tdim.y, 0, GL.GL_ALPHA, GL.GL_UNSIGNED_BYTE, alpha);
		}
	}

	/** Forgets all that was seen. What is in sight now is recorded again on the next tick. */
	static void reset() {
		synchronized (shades) {
			for (Shade s : shades.values())
				s.dispose();
			shades.clear();
		}
	}

	/** The character's tile, or null where there is no fog: underground and indoors (those grids have no mnm). */
	static Coord surface(MCache map, Gob me) {
		if (me == null)
			return null;
		Coord tc = MapView.mapAt(me).div(tileSize);
		MCache.Grid g;
		synchronized (map.grids) {
			g = map.grids.get(tc.div(cmaps));
		}
		return (g != null && g.mnm != null) ? tc : null;
	}

	/** Each tick of each account: remembers what its character has in sight. */
	static void record(MCache map, Gob me) {
		Coord tc = surface(map, me);
		if (tc == null)
			return;
		Coord ul = tc.sub(SIGHT, SIGHT), br = tc.add(SIGHT, SIGHT);	// (both in sight)
		Coord first = ul.div(cmaps), last = br.div(cmaps);
		synchronized (shades) {
			for (int gy = first.y; gy <= last.y; gy++) {
				for (int gx = first.x; gx <= last.x; gx++) {
					Coord gc = new Coord(gx, gy);
					Shade s = shades.get(gc);
					if (s == null)
						shades.put(gc, s = new Shade());
					Coord a = ul.sub(gc.mul(cmaps)), b = br.sub(gc.mul(cmaps));
					int x1 = Math.max(a.x, 0), x2 = Math.min(b.x + 1, cmaps.x);
					int had = s.seen.cardinality();
					for (int y = Math.max(a.y, 0); y <= Math.min(b.y, cmaps.y - 1); y++)
						s.seen.set(y * cmaps.x + x1, y * cmaps.x + x2);
					if (s.seen.cardinality() != had)
						s.dispose();	// (made anew when next drawn)
				}
			}
		}
	}

	/** Grays what was never in sight in grid gc, whose picture goes at c. */
	static void draw(GOut g, Coord gc, Coord c) {
		synchronized (shades) {
			Shade s = shades.get(gc);
			if (s == null)
				s = unseen;
			else if (s.seen.nextClearBit(0) >= cmaps.x * cmaps.y)
				return;		// all of it seen
			g.chcolor(GRAY);
			g.image(s, c);
			g.chcolor();
		}
	}
}
