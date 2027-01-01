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
import java.nio.*;
import java.util.*;
import javax.media.opengl.*;

/**
 * The ground's pictures (MapView.drawmap), gathered and drawn in a few large pieces, one for each
 * texture, instead of one by one: zoomed out there are over 30,000 of them, and that took most of
 * the time of a frame.
 *
 * It looks exactly as if each was drawn when it was added. Neighbouring tiles overlap by a pixel, so
 * it matters which comes on top where two kinds of ground meet, but texture by texture they are not
 * drawn in that order. So each picture is a little nearer than the one added before it, and the
 * depth buffer, which nothing else uses, keeps what was added later on top.
 *
 * That holds for pictures that are fully opaque where they are drawn at all, as all ground is. What
 * is blended over it (the edges between tiles) goes in a later pass, and must be opaque wherever it
 * reaches outside the picture that it lies on, as it is in all tilesets (2027-01-02). Only on the
 * nearly empty "nil" tile (the void) can a few pixels where two such edges meet come out otherwise.
 *
 * Only on the drawing thread.
 */
class TileBatch {
	private static final int TEXBITS = 10, TEXMASK = (1 << TEXBITS) - 1;
	private static final int QUAD = 8;			// numbers for each picture as gathered
	private static final int VERTEX = 5, CORNERS = 4 * VERTEX;	// and as drawn: a texture's x and y, then x, y and z
	private static final float DEPTH = 0.2f;	// how near and far z goes: zoom scales it too, and past 1 it is cut off

	private GOut g;
	private int cx1, cy1, cx2, cy2;		// what is drawn at all (as GOut.image)
	private final List<TexGL> texs = new ArrayList<TexGL>();
	private TexGL lasttex;
	private int lastid;
	private int n, passes;
	private int[] keys = new int[1024];	// each picture's pass, and its texture in the low bits
	private float[] quads = new float[1024 * QUAD];
	private float[] verts = new float[0];
	private FloatBuffer buf;

	void begin(GOut g) {
		this.g = g;
		cx1 = g.ul.x - g.bleed();
		cy1 = g.ul.y - g.bleed();
		cx2 = g.ul.x + g.sz.x + g.bleed();
		cy2 = g.ul.y + g.sz.y + g.bleed();
		texs.clear();
		lasttex = null;
		n = passes = 0;
	}

	/** As GOut.image(tex, c), but drawn by draw(). pass: 0 for a tile, then 1, 2 ... for what lies on it. */
	void add(Tex tex, Coord c, int pass) {
		int x1 = c.x + g.ul.x, y1 = c.y + g.ul.y, x2 = x1 + tex.dim.x, y2 = y1 + tex.dim.y;
		if ((x1 >= x2) || (y1 >= y2) || (x1 >= cx2) || (y1 >= cy2) || (x2 <= cx1) || (y2 <= cy1))
			return;
		int u = -x1, v = -y1;		// (from a place on the screen to one in the texture)
		x1 = Math.max(x1, cx1);
		y1 = Math.max(y1, cy1);
		x2 = Math.min(x2, cx2);
		y2 = Math.min(y2, cy2);
		while (tex instanceof TexSI) {
			TexSI part = (TexSI) tex;
			u += part.ul.x;
			v += part.ul.y;
			tex = part.parent;
		}
		TexGL t = (TexGL) tex;
		if (t != lasttex) {
			lastid = texid(t);
			lasttex = t;
		}
		if (n == keys.length) {
			keys = Arrays.copyOf(keys, n * 2);
			quads = Arrays.copyOf(quads, n * 2 * QUAD);
		}
		keys[n] = (pass << TEXBITS) | lastid;
		passes = Math.max(passes, pass + 1);
		float tw = t.tdim.x, th = t.tdim.y;
		int q = n++ * QUAD;
		quads[q] = (x1 + u) / tw;
		quads[q + 1] = (y1 + v) / th;
		quads[q + 2] = (x2 + u) / tw;
		quads[q + 3] = (y2 + v) / th;
		quads[q + 4] = x1;
		quads[q + 5] = y1;
		quads[q + 6] = x2;
		quads[q + 7] = y2;
	}

	private int texid(TexGL t) {
		for (int i = 0; i < texs.size(); i++)
			if (texs.get(i) == t)
				return (i);
		if (texs.size() > TEXMASK)
			throw (new RuntimeException("Too many ground textures"));
		texs.add(t);
		return (texs.size() - 1);
	}

	void draw() {
		GOut g = this.g;
		this.g = null;
		if (n == 0)
			return;
		int nt = texs.size(), np = passes * nt;
		int[] start = new int[np + 1];		// where each piece begins: by pass, then by texture
		for (int i = 0; i < n; i++)
			start[piece(keys[i], nt) + 1]++;
		for (int i = 0; i < np; i++)
			start[i + 1] += start[i];
		fill(start, nt);

		GL gl = g.gl;
		gl.glClear(GL.GL_DEPTH_BUFFER_BIT);
		gl.glEnable(GL.GL_DEPTH_TEST);
		gl.glDepthFunc(GL.GL_LEQUAL);
		gl.glEnable(GL.GL_ALPHA_TEST);		// (what is see-through must not hide what is below it)
		gl.glAlphaFunc(GL.GL_GREATER, 0);
		gl.glEnableClientState(GL.GL_VERTEX_ARRAY);
		gl.glEnableClientState(GL.GL_TEXTURE_COORD_ARRAY);
		try {
			((Buffer) buf).position(0);
			gl.glTexCoordPointer(2, GL.GL_FLOAT, VERTEX * 4, buf);
			((Buffer) buf).position(2);
			gl.glVertexPointer(3, GL.GL_FLOAT, VERTEX * 4, buf);
			for (int p = 0; p < np; p++) {
				int num = start[p + 1] - start[p];
				if (num == 0)
					continue;
				Color col = texs.get(p % nt).select(g);
				if (TexGL.disableall)
					continue;
				gl.glColor4f(col.getRed() / 255.0f, col.getGreen() / 255.0f, col.getBlue() / 255.0f, col.getAlpha() / 255.0f);
				gl.glDrawArrays(GL.GL_QUADS, start[p] * 4, num * 4);
			}
		} finally {
			gl.glDisableClientState(GL.GL_TEXTURE_COORD_ARRAY);
			gl.glDisableClientState(GL.GL_VERTEX_ARRAY);
			gl.glDisable(GL.GL_ALPHA_TEST);
			gl.glDisable(GL.GL_DEPTH_TEST);
			texs.clear();
			lasttex = null;
		}
		GOut.checkerr(gl);
	}

	private static int piece(int key, int nt) {
		return ((key >> TEXBITS) * nt + (key & TEXMASK));
	}

	/** The corners of every picture, piece by piece. */
	private void fill(int[] start, int nt) {
		if (verts.length < n * CORNERS) {
			verts = new float[keys.length * CORNERS];
			buf = ByteBuffer.allocateDirect(verts.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
		}
		int[] next = Arrays.copyOf(start, start.length);
		for (int i = 0; i < n; i++) {
			int q = i * QUAD, o = next[piece(keys[i], nt)]++ * CORNERS;
			float l = quads[q], t = quads[q + 1], r = quads[q + 2], b = quads[q + 3];
			float x1 = quads[q + 4], y1 = quads[q + 5], x2 = quads[q + 6], y2 = quads[q + 7];
			float z = DEPTH * (2f * i / n - 1);
			o = corner(o, l, t, x1, y1, z);
			o = corner(o, r, t, x2, y1, z);
			o = corner(o, r, b, x2, y2, z);
			corner(o, l, b, x1, y2, z);
		}
		((Buffer) buf).clear();		// (the cast: Java 8 has these only in Buffer)
		buf.put(verts, 0, n * CORNERS);
	}

	private int corner(int o, float u, float v, float x, float y, float z) {
		verts[o] = u;
		verts[o + 1] = v;
		verts[o + 2] = x;
		verts[o + 3] = y;
		verts[o + 4] = z;
		return (o + VERTEX);
	}
}
