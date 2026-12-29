/*
 *  This file is part of the Haven & Hearth game client (Solaris, TrevHaven).
 */

package haven;

import java.awt.Color;

import javax.media.opengl.GL;

/**
 * The darkness (night outdoors, caves), drawn straight over the view as a fine grid whose corners
 * are each as dark as the lights round them leave them (the user, 2026-12-29: darkness stopped
 * short of the screen's edges). It used to be a picture made off screen (ILM) at one fixed size,
 * copied from the screen's own buffer, so it could not reach past where that was; this covers
 * whatever the view is, at any zoom and any window size.
 *
 * The lights work as ILM's did: each takes away up to LIGHT of the darkness in its middle, fading
 * to nothing at its edge (ILM's flat middle and straight fade; with Lighting Mood a softer fade, and
 * breathing with the fire: LightMood.flicker); where lights overlap they add up.
 */
public class Darkness {
	/** How much of the darkness a light takes away in its middle (as ILM's picture did: a quarter). */
	static final double LIGHT = 0.25;
	/** A fire's (Embers.fire: a campfire, bonfire, hearth fire) gives 40% more (the user, 2026-12-29). */
	static final double FIRE_LIGHT = LIGHT * 1.4;
	/** And reaches 40% further (the user, 2026-12-29: "they need to still cover a larger area"). */
	static final double FIRE_REACH = 1.4;

	/** The main lights, given the boost above: fires (Embers.fire) and torchposts (the user, 2026-12-29: "a primary light source"). */
	static boolean bright(Gob gob) {
		if (Embers.fire(gob)) return (true);
		for (String n : gob.resnames())
			if (n.startsWith("gfx/terobjs/torchpost"))
				return (true);
		return (false);
	}
	/** The grid's step, in view units. */
	static final int STEP = 12;

	private static float[] grid = new float[0];

	/**
	 * In the view's own coordinates (as the old light map was drawn): from ul, sz big. amb: the
	 * darkness colour and see-through. offx, offy: as ILM's, where the lights are for a smooth camera.
	 */
	static void draw(GOut g, Coord ul, Coord sz, Color amb, OCache oc, double offx, double offy) {
		if (amb == null || amb.getAlpha() == 0) return;
		int nx = sz.x / STEP + 2, ny = sz.y / STEP + 2;
		if (grid.length < nx * ny) grid = new float[nx * ny];
		java.util.Arrays.fill(grid, 0, nx * ny, 1f);
		boolean soft = Config.lightMood;
		synchronized (oc) {
			for (Gob gob : oc) {
				if (gob.sc == null) continue;
				Lumin lum = gob.getattr(Lumin.class);
				if (lum == null) continue;
				double cx = gob.sc.x + Math.floor(gob.nudgex + offx + 0.5 + 1e-6) + lum.off.x;
				double cy = gob.sc.y + Math.floor(gob.nudgey + offy + 0.5 + 1e-6) + lum.off.y;
				double r = lum.sz * (soft ? LightMood.flicker(gob.id) : 1);
				if (r <= 0) continue;
				boolean fire = bright(gob);
				double light = fire ? FIRE_LIGHT : LIGHT;
				if (fire) r *= FIRE_REACH;
				int x0 = Math.max(0, (int) ((cx - r - ul.x) / STEP)), x1 = Math.min(nx - 1, (int) ((cx + r - ul.x) / STEP) + 1);
				int y0 = Math.max(0, (int) ((cy - r - ul.y) / STEP)), y1 = Math.min(ny - 1, (int) ((cy + r - ul.y) / STEP) + 1);
				for (int y = y0; y <= y1; y++) {
					double py = ul.y + y * STEP - cy;
					for (int x = x0; x <= x1; x++) {
						double px = ul.x + x * STEP - cx;
						double d = Math.sqrt(px * px + py * py) / r;
						if (d >= 1) continue;
						double k;
						if (soft) {
							double u = Math.max(0, Math.min(1, (d - 0.2) / 0.8));
							k = 1 - u * u * (3 - 2 * u);
						} else {
							k = (d < 0.5) ? 1 : (1 - d) / 0.5;
						}
						grid[y * nx + x] *= (float) (1 - light * k);
					}
				}
			}
		}
		GL gl = g.gl;
		g.texsel(-1);
		float cr = amb.getRed() / 255f, cg = amb.getGreen() / 255f, cb = amb.getBlue() / 255f, ca = amb.getAlpha() / 255f;
		for (int y = 0; y < ny - 1; y++) {
			gl.glBegin(GL.GL_QUAD_STRIP);
			for (int x = 0; x < nx; x++) {
				int vx = ul.x + x * STEP + g.ul.x;
				gl.glColor4f(cr, cg, cb, ca * grid[y * nx + x]);
				gl.glVertex2i(vx, ul.y + y * STEP + g.ul.y);
				gl.glColor4f(cr, cg, cb, ca * grid[(y + 1) * nx + x]);
				gl.glVertex2i(vx, ul.y + (y + 1) * STEP + g.ul.y);
			}
			gl.glEnd();
		}
		g.chcolor();
	}
}
