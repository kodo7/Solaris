package haven;

import static haven.MCache.cmaps;
import static haven.MCache.tileSize;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.BitSet;
import java.util.Map;
import java.util.TreeMap;

import javax.media.opengl.GL;

/**
 * The minimap's fog of war (a button on the map, or Options > General > Map): what our characters have not had in
 * sight since the client started, or since it was reset (a key, Options > Keys), is grayed. Recorded also while it is
 * off. In memory only, and one for all accounts (static on purpose, as MiniMap.known).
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

	/** The picture of the map's button: a misty cloud on a disc like those of the buttons beside it. */
	static BufferedImage icon(boolean on) {
		BufferedImage img = new BufferedImage(18, 19, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setPaint(on ? new Color(168, 134, 72) : new GradientPaint(2, 2, new Color(226, 188, 116), 15, 17, new Color(184, 140, 72)));
		g.fillOval(1, 1, 15, 16);
		g.setColor(new Color(120, 86, 40));
		g.drawOval(1, 1, 15, 16);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Area cloud = new Area(new Ellipse2D.Double(4, 6, 5, 4));
		cloud.add(new Area(new Ellipse2D.Double(6, 4, 5, 6)));
		cloud.add(new Area(new Ellipse2D.Double(9, 6, 4, 4)));
		cloud.add(new Area(new Rectangle2D.Double(6, 8, 5, 2)));
		if (on) {
			g.setStroke(new BasicStroke(2));
			g.setColor(new Color(90, 60, 25));
			g.draw(cloud);		// an outline, or the yellow is lost in the disc
		}
		g.setColor(on ? new Color(255, 235, 120) : new Color(60, 66, 84));
		g.fill(cloud);
		g.fillRect(4, 12, 9, 1);
		g.fillRect(6, 14, 6, 1);
		g.dispose();
		return img;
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
