/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.awt.Color;
import java.awt.image.BufferedImage;

import javax.media.opengl.GL;

/**
 * The world's light, so it does not feel flat (the user, 2026-12-29: "seeing the darkness in the
 * rain made it feel so alive"). Options > Video, Lighting Mood (Config.lightMood). Outdoors only
 * (not in houses or below ground: Ambience.INDOORS), and only on this screen: it goes by the game
 * time the server sends (Glob.ast), and the darkness the server sends is as dark as before.
 *
 *   colour    each time of day its own: dawn cool and pale, morning fresh and a little golden,
 *             noon as it is, evening warm gold, dusk rosy, night moonlit blue (a multiplying
 *             tint over the world, smoothly from one to the next)
 *   night     the darkness deep blue instead of black (MapView: the light map's colour)
 *   fires     the light round fires, torches and candles warm and orange, fading softly, and
 *             flickering (ILM: the light map's holes breathe with them)
 *   edges     the screen's edges a little darker
 */
public class LightMood {
	/** The day's colours: { hour, r, g, b } (multiplied over the world; 1 is as it is), in order round the day. */
	static final double[][] KEYS = {
		{ 0.0, 0.72, 0.74, 0.82 },	// midnight: deepest ("just a bit darker", the user 2026-12-29; was as the rest of the night)
		{ 4.5, 0.84, 0.86, 0.94 },
		{ 5.8, 0.86, 0.84, 1.00 },	// dawn: cool and pale
		{ 7.5, 1.00, 0.96, 0.86 },	// morning: fresh, a little golden
		{ 10.0, 1.00, 1.00, 1.00 },	// noon: as it is
		{ 15.0, 1.00, 1.00, 1.00 },
		{ 17.0, 1.00, 0.86, 0.66 },	// evening: warm gold
		{ 18.3, 0.95, 0.74, 0.84 },	// dusk: rosy
		{ 19.6, 0.84, 0.86, 0.94 },	// night again
		{ 24.0, 0.72, 0.74, 0.82 } };	// (nights much less blue: "WAY too blue", the user 2026-12-29)

	/** The night's darkness colour outdoors (its see-through is the server's). */
	static final int[] NIGHT = { 8, 10, 18 };	// (was 8,14,34: "WAY too blue", the user 2026-12-29)
	/** Firelight: its colour, how strong at most (in the dark), and how far past the light's own size it glows. */
	static final double GLOW = 0.18,	// (was 0.42, then 0.28: "the orange is still too intense", the user 2026-12-29)
			 GLOW_REACH = 1.15;

	static boolean on() { return (Config.lightMood); }

	static boolean outdoors() { return (!Rain.indoors()); }

	/** In a cave or a mine (the server's tune for it: Ambience.CAVE_TUNE). */
	static boolean underground() { return (Ambience.CAVE_TUNE.equals(Account.serverMusic())); }

	/** Below ground, always a little darker than the surface at midnight (the user, 2026-12-30), with the darker edges; houses have none. */
	static final double[] UNDERGROUND = { 0.54, 0.555, 0.615 };	// (midnight's 0.72, 0.74, 0.82, 25% darker: the user, 2026-12-30)

	/** The colour now, from the game time (0 to 1 from midnight). */
	static double[] tint(double dayTime) {
		double h = ((dayTime % 1) + 1) % 1 * 24;
		for (int i = 0; i < KEYS.length - 1; i++) {
			double[] a = KEYS[i], b = KEYS[i + 1];
			if (h >= a[0] && h <= b[0]) {
				double u = (b[0] == a[0]) ? 0 : (h - a[0]) / (b[0] - a[0]);
				u = u * u * (3 - 2 * u);
				return (new double[] { a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u, a[3] + (b[3] - a[3]) * u });
			}
		}
		return (new double[] { 1, 1, 1 });
	}

	/** The darkness colour, outdoors at night: the server's see-through, our blue. */
	static Color night(Color amb) {
		if (amb == null || !on() || !outdoors()) return (amb);
		return (new Color(NIGHT[0], NIGHT[1], NIGHT[2], amb.getAlpha()));
	}

	/** A light's flicker now (about 1, a few % either way), its own for each light (seed: its object). */
	static double flicker(long seed) {
		if (!on()) return (1);
		double t = System.currentTimeMillis() / 1000.0, p = (seed * 0.6180339887) % 1 * 6.283;
		return (1 + 0.035 * Math.sin(t * 7.3 + p) + 0.025 * Math.sin(t * 13.1 + p * 2.1) + 0.015 * Math.sin(t * 23.7 + p * 3.7));
	}

	// ------------------------------------------------------------ pictures, made once

	private static TexI glowtex, vigtex;

	/** Warm light: orange, strongest in the middle, fading softly to nothing at the edge. */
	static TexI glow() {
		if (glowtex == null) {
			int sz = 128;
			BufferedImage img = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < sz; y++)
				for (int x = 0; x < sz; x++) {
					double d = Math.hypot(x - sz / 2.0 + 0.5, y - sz / 2.0 + 0.5) / (sz / 2.0);
					double a = (d >= 1) ? 0 : Math.pow(1 - d, 1.8);
					img.setRGB(x, y, ((int) (a * 255) << 24) | (255 << 16) | (150 << 8) | 60);
				}
			glowtex = new TexI(img);
		}
		return (glowtex);
	}

	/** The edges: clear in the middle, a little dark at the sides, more in the corners. */
	static TexI vignette() {
		if (vigtex == null) {
			int sz = 128;
			BufferedImage img = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < sz; y++)
				for (int x = 0; x < sz; x++) {
					double dx = (x - sz / 2.0 + 0.5) / (sz / 2.0), dy = (y - sz / 2.0 + 0.5) / (sz / 2.0);
					double d = Math.min(1, (dx * dx + dy * dy) / 2);
					double a = Math.pow(d, 1.5) * 0.30;
					img.setRGB(x, y, ((int) (a * 255) << 24));
				}
			vigtex = new TexI(img);
		}
		return (vigtex);
	}

	// ------------------------------------------------------------ drawing

	/** The darker edges: black, see-through in the middle, 30% at the corners, smooth (colours blended between the points). */
	static void vignette(GOut g, Coord sz) {
		final int NX = 32, NY = 20;
		GL gl = g.gl;
		g.texsel(-1);
		for (int j = 0; j < NY; j++) {
			gl.glBegin(GL.GL_QUAD_STRIP);
			for (int i = 0; i <= NX; i++) {
				for (int k = 0; k < 2; k++) {
					double fx = i / (double) NX, fy = (j + k) / (double) NY;
					double dx = fx * 2 - 1, dy = fy * 2 - 1;
					double d = Math.min(1, (dx * dx + dy * dy) / 2);
					gl.glColor4f(0f, 0f, 0f, (float) (Math.pow(d, 1.5) * 0.30));
					gl.glVertex2d(g.ul.x + fx * sz.x, g.ul.y + fy * sz.y);
				}
			}
			gl.glEnd();
		}
		g.chcolor();
	}

	/** Over the whole screen (sz), after the world and its darkness: the time of day's colour, and the darker edges. */
	static void screen(GOut g, Coord sz, Glob glob) {
		boolean below = underground();
		if (!on() || glob == null || (!outdoors() && !below)) return;
		Astronomy ast = glob.ast;
		if (below || ast != null) {
			double[] c = below ? UNDERGROUND : tint(ast.dt);
			GL gl = g.gl;
			g.texsel(-1);
			gl.glBlendFunc(GL.GL_DST_COLOR, GL.GL_ZERO);		// (multiplied: the world's colours shifted, not covered)
			gl.glColor4f((float) c[0], (float) c[1], (float) c[2], 1f);
			gl.glBegin(GL.GL_QUADS);
			gl.glVertex2i(g.ul.x, g.ul.y);
			gl.glVertex2i(g.ul.x + sz.x, g.ul.y);
			gl.glVertex2i(g.ul.x + sz.x, g.ul.y + sz.y);
			gl.glVertex2i(g.ul.x, g.ul.y + sz.y);
			gl.glEnd();
			gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
			g.chcolor();
		}
		// a smooth gradient, drawn whole (a stretched 128-pixel picture showed its steps as a ring in the dark: the user, 2026-12-29;
		// and g.image cut it to the map's size when zoomed in)
		vignette(g, sz);
	}

	/** Firelight, in the light map's own place (MapView draws it right after the darkness): darkness 0 to 1, how dark it is. */
	static void glows(GOut g, OCache oc, double offx, double offy, double darkness) {
		if (!on() || darkness <= 0.02 || oc == null) return;
		GL gl = g.gl;
		TexI t = glow();
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE);			// (added: light, not paint)
		synchronized (oc) {
			for (Gob gob : oc) {
				if (gob.sc == null) continue;
				Lumin lum = gob.getattr(Lumin.class);
				if (lum == null) continue;
				double f = flicker(gob.id);
				int r = (int) Math.round(lum.sz * GLOW_REACH * f * (Darkness.bright(gob) ? Darkness.FIRE_REACH : 1));	// (a fire's reaches further: Darkness)
				Coord sc = gob.sc.add((int) Math.floor(gob.nudgex + offx + 0.5 + 1e-6), (int) Math.floor(gob.nudgey + offy + 0.5 + 1e-6)).add(lum.off);
				g.chcolor(255, 255, 255, (int) Math.min(255, 255 * GLOW * darkness * (0.85 + 0.15 * (f - 0.94) / 0.12)));
				g.image(t, sc.add(-r, -r), new Coord(r * 2, r * 2));
			}
		}
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
		g.chcolor();
	}
}
