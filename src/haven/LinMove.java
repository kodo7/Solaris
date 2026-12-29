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

public class LinMove extends Moving {
	private static volatile double rate = 1.1;		// how much longer than 60 ms the server takes for a step, learned
	private final long began = System.currentTimeMillis();
	private long toldAt = began;
	private double told = 0;
	Coord s, t;
	int c;
	double a;
    
	public LinMove(Gob gob, Coord s, Coord t, int c) {
		super(gob);
		this.s = s;
		this.t = t;
		this.c = c;
		this.a = 0;
	}
    
	public Coord getc() {
		double dx, dy;
		dx = t.x - s.x;
		dy = t.y - s.y;
		Coord m = new Coord((int)(dx * a), (int)(dy * a));
		return(s.add(m));
	}

	public double[] exact() {
		double a = this.a;
		if (!(a >= 0 && a <= 1))	// not a number, or beyond all, when c is 0
			return null;
		return new double[] { s.x + (t.x - s.x) * a, s.y + (t.y - s.y) * a };
	}

	/** Where it ends. */
	public Coord end() {
		return t;
	}

	/** Units in a millisecond. */
	public double speed() {
		return c <= 0 ? 0 : s.dist(t) / (c * 60 * rate);
	}

	/** How many milliseconds it still takes to the end. The drawn position is a bit behind this. */
	public synchronized double left() {
		return Math.max(0, (c - told) * 60 * rate - (System.currentTimeMillis() - toldAt));
	}

	/** Where it will be in so many milliseconds, 0 for now. */
	public Coord in(double ms) {
		double far = c <= 0 ? 1 : Math.max(0, Math.min(1, 1 - (left() - ms) / (c * 60 * rate)));
		return new Coord((int) Math.round(s.x + (t.x - s.x) * far), (int) Math.round(s.y + (t.y - s.y) * far));
	}

	/** The server says that it is at step l of c now, or at the end. */
	synchronized void tell(int l) {
		if (l < 0 || l > c) l = c;
		long now = System.currentTimeMillis();
		double at = l < c ? l + 0.5 : l;				// it is somewhere in that step
		if (l == c || Math.abs((c - at) * 60 * rate - left()) > 90) {
			toldAt = now;
			told = at;
		}
		double r = l < 15 ? 0 : (now - began) / (at * 60);
		if (r > 0.85 && r < 1.4) rate += (r - rate) * 0.4;	// else it was stopped halfway
	}

	public Coord getr() {
		return gob.rc;
	}
    
	
	public void ctick(int dt) {
		double da = ((double)dt / 1000) / (((double)c) * 0.06);
		a += da * 0.9;
		if(a > 1)
			a = 1;
	}
	
	public void setl(int l) {
		tell(l);
		double a = ((double)l) / ((double)c);
		if(a > this.a)
			this.a = a;
	}
}
