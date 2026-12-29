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

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.media.opengl.GL;

public class ILM extends TexRT {
    public final static BufferedImage ljusboll;
    OCache oc;
    double offx, offy;	// how far off their gobs' sc the lights go, for a smooth camera (see MapView; nightdawg)
    TexI lbtex, softtex;
    Color amb;
	
    static {
	int sz = 200, min = 50;
	BufferedImage lb = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
	Graphics g = lb.createGraphics();
	for(int y = 0; y < sz; y++) {
	    for(int x = 0; x < sz; x++) {
		double dx = sz / 2 - x;
		double dy = sz / 2 - y;
		double d = Math.sqrt(dx * dx + dy * dy);
		int gs;
		if(d > sz / 2)
		    gs = 255;
		else if(d < min)
		    gs = 0;
		else
		    gs = (int)(((d - min) / ((sz / 2) - min)) * 255);
		gs /= 2;
		Color c = new Color(gs, gs, gs, 128 - gs);
		g.setColor(c);
		g.fillRect(x, y, 1, 1);
	    }
	}
	ljusboll = lb;
    }
	
    /** The same light, fading out smoothly (no flat middle with a hard rim): for LightMood. */
    static BufferedImage softball() {
	int sz = 200;
	BufferedImage lb = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
	for(int y = 0; y < sz; y++) {
	    for(int x = 0; x < sz; x++) {
		double d = Math.sqrt((sz / 2 - x) * (sz / 2 - x) + (sz / 2 - y) * (sz / 2 - y)) / (sz / 2.0);
		double u = Math.max(0, Math.min(1, (d - 0.2) / 0.8));
		u = u * u * (3 - 2 * u);
		int gs = (int)(u * 255) / 2;
		lb.setRGB(x, y, ((128 - gs) << 24) | (gs << 16) | (gs << 8) | gs);
	    }
	}
	return(lb);
    }

    public ILM(Coord sz, OCache oc) {
	super(sz);
	this.oc = oc;
	amb = new Color(0, 0, 0, 0);
	lbtex = new TexI(ljusboll);
	softtex = new TexI(softball());
    }
	
    protected Color setenv(GL gl) {
	gl.glTexEnvi(GL.GL_TEXTURE_ENV, GL.GL_TEXTURE_ENV_MODE, GL.GL_MODULATE);
	return(amb);
    }
	
    protected boolean subrend(GOut g) {
	if(Config.nightvision){
	    return false;
	}
	GL gl = g.gl;
	gl.glClearColor(255, 255, 255, 255);
	gl.glClear(GL.GL_COLOR_BUFFER_BIT);
	synchronized(oc) {
	    for(Gob gob : oc) {
		if(gob.sc == null) {
		    /* Might not have been set up by the MapView yet */
		    continue;
		}
		Lumin lum = gob.getattr(Lumin.class);
		if(lum == null)
		    continue;
		// rounded as one, or the light of what the camera follows would tremble (nightdawg)
		Coord sc = gob.sc.add((int) Math.floor(gob.nudgex + offx + 0.5 + 1e-6), (int) Math.floor(gob.nudgey + offy + 0.5 + 1e-6));
		if (Config.lightMood) {		// (a softer edge, and breathing with the fire: LightMood; the user, 2026-12-29)
		    int s = (int) Math.round(lum.sz * LightMood.flicker(gob.id));
		    g.image(softtex, sc.add(lum.off).add(-s, -s), new Coord(s * 2, s * 2));
		    continue;
		}
		sc = sc.add(lum.off).add(-lum.sz, -lum.sz);
		g.image(lbtex, sc, new Coord(lum.sz * 2, lum.sz * 2));
	    }
	}
	return(true);
    }
    
    protected byte[] initdata() {
	return(null);
    }
}
