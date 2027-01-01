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
 *  rights. Please read the file `COPYING' in the root directory of
 *  this source tree for details.
 *
 *  A copy the GNU Lesser General Public License is available in the
 *  COPYING file in the source tree root, or can be fetched from
 *  http://www.gnu.org/licenses/.
 */

package haven;

/**
 * A walk from s to t in c of the server's steps (60 ms each).
 *
 * Smooth walking (the user, 2026-12-28; the learned pace is nightdawg's): the client walks it on by
 * itself between the server's reports (OD_LINSTEP, every few steps). It used to walk 10% slow and
 * jump ahead at each report, a small hitch every few steps, and at the end. Now it walks at the pace
 * the server keeps (rate: learned from the reports), makes up what it is behind over CATCH_MS
 * rather than at once, never runs more than AHEAD steps past the last report, and at the end of
 * the walk glides the last bit to the end (ending) instead of jumping there.
 */
public class LinMove extends Moving {
	private static volatile double rate = 1.1;		// how much longer than 60 ms the server takes for a step, learned
	private final long began = System.currentTimeMillis();
	private long toldAt = began;
	private double told = 0;
	/** How long a lag is made up over (ms), more than that many steps of it is jumped. */
	static final double CATCH_MS = 90, JUMP_STEPS = 3, AHEAD = 4.5;	// (AHEAD: more than the steps between two reports, 3 on our server)
	private double catchup = 0;		// the share of the way still to make up (CATCH_MS)
	private int toldStep = 0;		// the last step reported
	/** The server says the walk is over, and it ends where it was going: the rest is walked quickly (OCache drops it when done). */
	boolean ending = false, done = false;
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
		double a = (c <= 0) ? this.a : Math.min(1, this.a + gob.glob.oc.carry() * 0.9 / (c * 60.0));	// (ctick's pace)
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

	/** The server says that it is at step l of c now, or at the end (nightdawg's: the pace learned from it). */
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

	public Coord getr() { // pathfinder: where it is heading
		return gob.rc;
	}
    
	/*
	 * The walk itself is back to how it was before the smooth walking (the user, 2026-12-29): that let
	 * the client run ahead of the server, so a new click pulled them back a little each time. Again it
	 * walks a little slow (0.9) and catches up at each report, never ahead of the server.
	 */
	public void ctick(int dt) {
		if (c <= 0) { a = 1; return; }
		double da = ((double)dt / 1000) / (((double)c) * 0.06);
		a += da * 0.9;
		if (a > 1)
			a = 1;
	}
	
	public void setl(int l) {
		tell(l);
		toldStep = l;
		double a = ((double)l) / ((double)c);
		if (a > this.a)
			this.a = a;
	}

	/** The server says the walk is done, at its end: walk the rest quickly rather than jump (OCache drops it then). */
	void end(boolean atEnd) {
		done = true;		// (there at once, as before the smooth walking)
	}
}
