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
import java.util.*;
import javax.media.opengl.*;
import static haven.GOut.checkerr;

public abstract class TexGL extends Tex {
	protected int id = -1;
	protected GL mygl = null;
	private Object idmon = new Object();
	protected Coord tdim;
	protected static Map<GL, Collection<Integer>> disposed = new HashMap<GL, Collection<Integer>>();
	public static boolean disableall = false;
	/*
	 * A tree in the wind (MapView.bend): drawn in bands BAND pixels tall, each moved sideways by
	 * bendPx times the square of how far up it is (BEND_H: a big tree's height), its foot (bendFoot,
	 * in the same pixels as the drawing) still, smoothly (linear filtering while it is drawn: the
	 * picture moves by fractions of a pixel). Only on the drawing thread.
	 */
	static boolean bendOn = false;
	static double bendPx = 0, bendFoot = 0, bendH = 150, bendJit = 0.25, bendRef = 150;
	static final int BAND = 3;
	static final double BEND_H = 150;

	public TexGL(Coord sz) {
		super(sz);
		tdim = new Coord(nextp2(sz.x), nextp2(sz.y));
	}

	protected abstract void fill(GOut gl);

	private void create(GOut g) {
		GL gl = g.gl;
		int[] buf = new int[1];
		gl.glGenTextures(1, buf, 0);
		id = buf[0];
		mygl = gl;
		gl.glBindTexture(GL.GL_TEXTURE_2D, id);
		gl.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER,
				GL.GL_NEAREST);
		gl.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER,
				GL.GL_NEAREST);
		fill(g);
		checkerr(gl);
	}

	protected Color setenv(GL gl) {
		gl.glTexEnvi(GL.GL_TEXTURE_ENV, GL.GL_TEXTURE_ENV_MODE, GL.GL_MODULATE);
		return (Color.WHITE);
	}

	Color blend(GOut g, Color amb) {
		Color c = g.getcolor();
		Color n = new Color((c.getRed() * amb.getRed()) / 255,
				(c.getGreen() * amb.getGreen()) / 255,
				(c.getBlue() * amb.getBlue()) / 255,
				(c.getAlpha() * amb.getAlpha()) / 255);
		return (n);
	}

	/** Makes this the texture drawn with (created first if need be). Returns the color to draw it in. */
	Color select(GOut g) {
		GL gl = g.gl;
		synchronized (idmon) {
			if ((id != -1) && (mygl != gl)) {
				dispose(mygl, id);
				id = -1;
			}
			if (id < 0)
				create(g);
			g.texsel(id);
		}
		return (blend(g, setenv(gl)));
	}

	public void render(GOut g, Coord c, Coord ul, Coord br, Coord sz) {
		GL gl = g.gl;
		Color amb = select(g);
		if (!disableall && bendOn) {
			renderBent(gl, amb, c, ul, br, sz);
		} else if (!disableall) {
			gl.glBegin(GL.GL_QUADS);
			float l = ((float) ul.x) / ((float) tdim.x);
			float t = ((float) ul.y) / ((float) tdim.y);
			float r = ((float) br.x) / ((float) tdim.x);
			float b = ((float) br.y) / ((float) tdim.y);
			gl.glColor4f((float) amb.getRed() / 255.0f,
					(float) amb.getGreen() / 255.0f,
					(float) amb.getBlue() / 255.0f,
					(float) amb.getAlpha() / 255.0f);
			gl.glTexCoord2f(l, t);
			gl.glVertex3i(c.x, c.y, 0);
			gl.glTexCoord2f(r, t);
			gl.glVertex3i(c.x + sz.x, c.y, 0);
			gl.glTexCoord2f(r, b);
			gl.glVertex3i(c.x + sz.x, c.y + sz.y, 0);
			gl.glTexCoord2f(l, b);
			gl.glVertex3i(c.x, c.y + sz.y, 0);
			gl.glEnd();
			checkerr(gl);
		}
	}

	/** The texture drawn in bands, bent (bendOn): see bendPx. */
	private void renderBent(GL gl, Color amb, Coord c, Coord ul, Coord br, Coord sz) {
		gl.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR);
		gl.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR);
		float l = ((float) ul.x) / ((float) tdim.x);
		float t = ((float) ul.y) / ((float) tdim.y);
		float r = ((float) br.x) / ((float) tdim.x);
		float b = ((float) br.y) / ((float) tdim.y);
		gl.glColor4f(amb.getRed() / 255.0f, amb.getGreen() / 255.0f, amb.getBlue() / 255.0f, amb.getAlpha() / 255.0f);
		/*
		 * How tall it is: from its foot to the top of this picture, so the top of any tree moves
		 * bendPx, a tall pine no more than a small birch (it was 4.5 px at the top of a pine). And
		 * each band a quarter pixel to one side or the other in turn (bendJit): at a zoom of 1 the
		 * whole picture otherwise went sharp and soft together as it moved by fractions of a pixel,
		 * and tall pines flashed (the user, 2026-12-28); in turn, the bands even it out.
		 */
		double h = Math.max(bendFoot - c.y, bendH);
		double amp = bendPx * Math.sqrt(Math.min(1, h / bendRef));	// (a short tree a little less than a tall one)
		gl.glBegin(GL.GL_QUADS);
		for (int y = 0, i = 0; y < sz.y; y += BAND, i++) {
			int y2 = Math.min(sz.y, y + BAND);
			double jit = ((i & 1) == 0) ? -bendJit : bendJit;
			double sy1 = c.y + y, sy2 = c.y + y2;
			double k1 = Math.min(1, Math.max(0, bendFoot - sy1) / h), k2 = Math.min(1, Math.max(0, bendFoot - sy2) / h);
			double dx1 = amp * k1 * k1 + jit, dx2 = amp * k2 * k2 + jit;
			float v1 = t + (b - t) * y / (float) sz.y, v2 = t + (b - t) * y2 / (float) sz.y;
			gl.glTexCoord2f(l, v1); gl.glVertex2d(c.x + dx1, sy1);
			gl.glTexCoord2f(r, v1); gl.glVertex2d(c.x + sz.x + dx1, sy1);
			gl.glTexCoord2f(r, v2); gl.glVertex2d(c.x + sz.x + dx2, sy2);
			gl.glTexCoord2f(l, v2); gl.glVertex2d(c.x + dx2, sy2);
		}
		gl.glEnd();
		gl.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_NEAREST);
		gl.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_NEAREST);
		checkerr(gl);
	}

	private static void dispose(GL gl, int id) {
		Collection<Integer> dc;
		synchronized (disposed) {
			dc = disposed.get(gl);
			if (dc == null) {
				dc = new LinkedList<Integer>();
				disposed.put(gl, dc);
			}
		}
		synchronized (dc) {
			dc.add(id);
		}
	}

	public void dispose() {
		synchronized (idmon) {
			if (id == -1)
				return;
			dispose(mygl, id);
			id = -1;
		}
	}

	protected void finalize() {
		dispose();
	}

	public static void disposeall(GL gl) {
		Collection<Integer> dc;
		synchronized (disposed) {
			dc = disposed.get(gl);
			if (dc == null)
				return;
		}
		synchronized (dc) {
			if (dc.isEmpty())
				return;
			int[] da = new int[dc.size()];
			int i = 0;
			for (int id : dc)
				da[i++] = id;
			dc.clear();
			gl.glDeleteTextures(da.length, da, 0);
		}
	}

	static {
		Console.setscmd("texdis", new Console.Command() {
			public void run(Console cons, String[] args) {
				disableall = (Integer.parseInt(args[1]) != 0);
			}
		});
	}
}
