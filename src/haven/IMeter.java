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
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One meter of the HUD: health, stamina, hunger and so on. The server makes a widget for each. Until the player moves
 * it (see HudBar), it stays in one column with the others, near where the server put them.
 */
public class IMeter extends HudBar {
	private static final Coord OLDSZ = new Coord(63, 18), OLDOFF = new Coord(13, 7), OLDBAR = new Coord(49, 4);
	private static final Pattern NUMBER;
	/** Hunger, by how full we are in %: starving, very hungry from 50, hungry or full from 80, overstuffed over 100. */
	private static final int VERY_HUNGRY = 50, FED = 80, MAX_FULL = 100;
	private static final Color STARVING_COL = new Color(122, 14, 14), VERY_HUNGRY_COL = new Color(212, 116, 16),
			FED_COL = new Color(52, 142, 48), OVERSTUFFED_COL = new Color(250, 30, 30);

	static {
		String one = "-?\\d+(?:[.,]\\d+)*(?:\\s*%)?";
		NUMBER = Pattern.compile("(?<![\\w.])" + one + "(?:\\s*/\\s*" + one + ")*");
	}

	public String name;
	public List<Meter> meters;
	private final String kind;			// "hp", "nrj", ...
	private final Resource bg;			// the picture of the old meter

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
		super(c, parent);
		this.meters = meters;
		name = bgname;
		kind = bgname.substring(bgname.lastIndexOf('/') + 1);
		bg = Resource.load(bgname);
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

	String key() {
		return "meter_" + kind;
	}

	private static Color hungerColor(int full) {
		if (full < VERY_HUNGRY)
			return STARVING_COL;
		if (full < FED)
			return VERY_HUNGRY_COL;
		return (full <= MAX_FULL) ? FED_COL : OVERSTUFFED_COL;
	}

	BufferedImage render(boolean lit) {
		Object tip = tooltip;
		int full = (kind.equals("hngr") && (tip instanceof String)) ? Alerts.fullness((String) tip) : -1;
		if (full >= 0) {		// one fill for the total, instead of the server's
			Meter total = new Meter(hungerColor(full), Math.min(full, MAX_FULL));
			return HudArt.meter(sz, kind, Collections.singletonList(total), full + "%", lit);
		}
		return HudArt.meter(sz, kind, meters, text(), lit);
	}

	Coord oldSize() {
		return OLDSZ;
	}

	void drawOld(GOut g) {
		if (bg.loading)
			return;
		g.chcolor(0, 0, 0, 255);
		g.frect(OLDOFF, OLDBAR);
		for (Meter m : meters) {
			g.chcolor(m.c);
			g.frect(OLDOFF, new Coord((OLDBAR.x * m.value) / 100, OLDBAR.y));
		}
		g.chcolor();
		g.image(bg.layer(Resource.imgc).tex(), Coord.z);
	}

	/** Is it over the other one in the column? */
	private boolean before(IMeter o) {
		return (home.y < o.home.y) || ((home.y == o.home.y) && (home.x < o.home.x));
	}

	boolean carries(HudBar o) {
		return (o instanceof IMeter) && before((IMeter) o);
	}

	/** Its place in the column of meters, which are in the server's order and keep clear of the speed bar. */
	Coord spot() {
		Coord top = new Coord(home);
		int down = 0, n = 0;
		List<Coord[]> taken = fixtures();
		for (Widget w = parent.child; w != null; w = w.next) {
			if (w instanceof Speedget) {
				Speedget speed = (Speedget) w;
				taken.add(new Coord[] { speed.spot(), speed.room() });	// where it starts out, moved or not
			}
			if (!(w instanceof IMeter))
				continue;
			IMeter m = (IMeter) w;
			n++;
			top.x = Math.min(top.x, m.home.x);
			top.y = Math.min(top.y, m.home.y);
			if (m.before(this))
				down += m.room().y + GAP;	// one dragged away leaves its gap
		}
		if (!Config.showMyAvatar)
			top.x = Math.max(0, top.x - NO_AVATAR);
		return clear(top, new Coord(DEFSZ.x, n * (DEFSZ.y + GAP) - GAP), taken).add(0, down);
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
