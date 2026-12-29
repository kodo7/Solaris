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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One meter of the HUD: health, stamina, hunger and so on. The server makes a widget for each and MeterArt draws it.
 * Each can be dragged to a place of its own and sized by its lower right corner; windows.conf remembers both. Until
 * it is dragged it stays in one column with the others, near where the server put them.
 */
public class IMeter extends Widget {
	static final Coord DEFSZ = new Coord(210, 26), MINSZ = new Coord(80, 16), MAXSZ = new Coord(800, 80);
	static final int GRIP = 12;			// the corner that sizes it
	private static final int GAP = 4, DRAG_PX = 3;
	private static final int NO_AVATAR = 95;	// how far left the column goes while our portrait is hidden
	private static final Pattern NUMBER;

	static {
		String one = "-?\\d+(?:[.,]\\d+)*(?:\\s*%)?";
		NUMBER = Pattern.compile("(?<![\\w.])" + one + "(?:\\s*/\\s*" + one + ")*");
	}

	public String name;
	public List<Meter> meters;
	private final Coord home;			// where the server put it
	private final String kind;			// "hp", "nrj", ...

	private Tex face;
	private Coord facesz;
	private boolean facelit;
	private volatile boolean stale;			// the server changed what it shows

	private boolean hover, resizing, dragged;
	private Coord grab, startsz;			// while the mouse has hold of it

	static {
		Widget.addtype("im", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				List<Meter> meters = new LinkedList<Meter>();
				for (int i = 1; i < args.length; i += 2)
					meters.add(new Meter((Color) args[i], (Integer) args[i + 1]));
				return (new IMeter(c, parent, meters, (String) args[0]));
			}
		});
	}

	public IMeter(Coord c, Widget parent, List<Meter> meters, String bgname) {
		super(c, new Coord(DEFSZ), parent);
		this.meters = meters;
		name = bgname;
		kind = bgname.substring(bgname.lastIndexOf('/') + 1);
		home = new Coord(c);
	}

	public static class Meter {
		public Color c;
		public int value;

		public Meter(Color c, int a) {
			this.c = c;
			this.value = a;
		}
	}

	/** What is written on a meter: the numbers in the server's text, without its words. */
	static String numbers(String tip) {
		StringBuilder buf = new StringBuilder();
		Matcher m = NUMBER.matcher(tip);
		while (m.find()) {
			if (buf.length() > 0)
				buf.append(" \u00b7 ");
			buf.append(m.group().replaceAll("\\s+%", "%").replaceAll("\\s*/\\s*", " / "));
		}
		if (buf.length() > 0)
			return buf.toString();
		return tip.substring(tip.lastIndexOf(':') + 1).trim();
	}

	private String text() {
		if (tooltip instanceof String)
			return numbers((String) tooltip);
		List<Meter> meters = this.meters;
		return meters.isEmpty() ? "" : meters.get(meters.size() - 1).value + "%";
	}

	public void update(long dt) {
		super.update(dt);
		if (grab != null)
			return;
		Coord set = saved("_sz");
		sz = (set == null) ? new Coord(DEFSZ) : limit(set);
		Coord at = saved("_pos");
		c = inside((at != null) ? at : stacked());
	}

	private String prop(String what) {
		return "meter_" + kind + what;
	}

	private Coord saved(String what) {
		String s = Config.window_props.getProperty(prop(what));
		try {
			return (s == null) ? null : new Coord(s);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Within the smallest and largest size, and never so high for its width that the icon leaves no room for the bar. */
	private static Coord limit(Coord s) {
		int h = Utils.clip(s.y, MINSZ.y, MAXSZ.y);
		return new Coord(Utils.clip(s.x, Math.max(MINSZ.x, 3 * h), MAXSZ.x), h);
	}

	/** The place nearest to this one where all of it is inside of the game window. */
	private Coord inside(Coord at) {
		Coord off = parent.rootpos(), room = MainFrame.getInnerSize().sub(sz), p = at.add(off);
		return new Coord(Math.max(0, Math.min(p.x, room.x)), Math.max(0, Math.min(p.y, room.y))).sub(off);
	}

	/** Its place in the column of meters, which are in the server's order. */
	private Coord stacked() {
		Coord top = new Coord(home);
		int down = 0, n = 0;
		for (Widget w = parent.child; w != null; w = w.next) {
			if (!(w instanceof IMeter))
				continue;
			IMeter m = (IMeter) w;
			n++;
			top.x = Math.min(top.x, m.home.x);
			top.y = Math.min(top.y, m.home.y);
			if ((m.home.y < home.y) || ((m.home.y == home.y) && (m.home.x < home.x)))
				down += ((m.saved("_pos") == null) ? m.sz.y : DEFSZ.y) + GAP;	// one dragged away leaves its gap
		}
		if (!Config.showMyAvatar)
			top.x = Math.max(0, top.x - NO_AVATAR);
		return clear(top, new Coord(DEFSZ.x, n * (DEFSZ.y + GAP) - GAP)).add(0, down);
	}

	/** Moves the column down until it covers neither the speed buttons, the buffs nor the account portraits. */
	private Coord clear(Coord top, Coord size) {
		List<Coord[]> taken = new ArrayList<Coord[]>();
		for (Widget w = parent.child; w != null; w = w.next) {
			if ((w instanceof Speedget) || (w instanceof Bufflist))
				taken.add(new Coord[] { w.c, w.sz });
		}
		if (Config.window_props.getProperty("sessions_pos") == null)	// the portraits were never moved
			taken.add(new Coord[] { AccountBar.HOME.sub(parent.rootpos()), AccountBar.size() });
		for (int i = 0; i < taken.size(); i++) {
			Coord c = taken.get(i)[0], s = taken.get(i)[1];
			if ((top.x < c.x + s.x) && (c.x < top.x + size.x) && (top.y < c.y + s.y) && (c.y < top.y + size.y)) {
				top = new Coord(top.x, c.y + s.y + GAP);
				i = -1;			// look at all of them again
			}
		}
		return top;
	}

	public void draw(GOut g) {
		boolean lit = hover || (grab != null);
		if ((face == null) || stale || (lit != facelit) || !sz.equals(facesz)) {
			stale = false;			// first, so that a change during the drawing is not lost
			if (face != null)
				face.dispose();
			face = new TexI(MeterArt.draw(sz, kind, meters, text(), lit));
			facesz = sz;
			facelit = lit;
		}
		g.image(face, Coord.z);
	}

	public boolean mousedown(Coord at, int button) {
		if (button != 1)
			return false;			// for whatever is under it
		raise();
		ui.grabmouse(this);
		grab = at;
		startsz = sz;
		resizing = at.isect(sz.sub(GRIP, GRIP), new Coord(GRIP, GRIP));
		dragged = false;
		return true;
	}

	public void mousemove(Coord at) {
		if (grab == null) {
			hover = at.isect(Coord.z, sz);
			return;
		}
		Coord d = at.sub(grab);
		if (!dragged && (Math.abs(d.x) <= DRAG_PX) && (Math.abs(d.y) <= DRAG_PX))
			return;
		dragged = true;
		if (resizing) {
			Coord s = startsz.add(d), room = MainFrame.getInnerSize().sub(rootpos());
			s = limit(new Coord(s.x, Math.min(s.y, Math.min(room.y, room.x / 3))));
			sz = new Coord(Math.min(s.x, room.x), s.y);
		} else {
			c = inside(c.add(d));
		}
	}

	public boolean mouseup(Coord at, int button) {
		if ((grab == null) || (button != 1))
			return false;
		ui.grabmouse(null);
		grab = null;
		hover = at.isect(Coord.z, sz);
		if (dragged)
			Config.setWindowOpt(prop(resizing ? "_sz" : "_pos"), (resizing ? sz : c).toString());
		return true;
	}

	public Object tooltip(Coord at, boolean again) {
		return (grab != null) ? null : super.tooltip(at, again);
	}

	public void destroy() {
		if (face != null)
			face.dispose();
		super.destroy();
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "set") {
			List<Meter> meters = new LinkedList<Meter>();
			for (int i = 0; i < args.length; i += 2)
				meters.add(new Meter((Color) args[i], (Integer) args[i + 1]));
			this.meters = meters;
			stale = true;
		} else if (msg == "tt") {
			tooltip = args[0];
			stale = true;
			if (name.contains("hngr") && tooltip instanceof String)
				Alerts.hunger((String) tooltip);
		} else {
			super.uimsg(msg, args);
		}
	}
}
