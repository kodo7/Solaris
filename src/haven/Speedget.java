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

/**
 * The speed bar: crawl, walk, run and sprint. Until the player moves it (see HudBar) it is where the server put it.
 * A click picks a speed, the wheel steps through them. Locked, only the wheel does.
 */
public class Speedget extends HudBar {
	private static final Color OLDCHOSEN = new Color(160, 255, 160);
	private static final Tex[][] oldimgs = new Tex[4][3];	// crawl to sprint: unable, off, on
	private static final Coord oldsz;
	private int cur, max, pspd;			// the speed, the fastest we can go now, the one we want

	static {
		String[] names = { "crawl", "walk", "run", "sprint" };
		String[] vars = { "dis", "off", "on" };
		int w = 0;
		for (int i = 0; i < 4; i++) {
			for (int o = 0; o < 3; o++)
				oldimgs[i][o] = Resource.loadtex("gfx/hud/meter/rmeter/" + names[i] + "-" + vars[o]);
			w += oldimgs[i][0].sz().x;
		}
		oldsz = new Coord(w, oldimgs[0][0].sz().y);

		Widget.addtype("speedget", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				int cur = (Integer) args[0];
				int max = (Integer) args[1];
				return (new Speedget(c, parent, cur, max));
			}
		});
	}

	public Speedget(Coord c, Widget parent, int cur, int max) {
		super(c, parent);
		pspd = this.cur = cur;
		this.max = max;
		ui.speedget = this;
	}

	String key() {
		return "speedbar";
	}

	/** Where the server put it, or lower if a bar as large as this would cover the buffs or the portraits there. */
	Coord spot() {
		Coord at = new Coord(home);
		if (!Config.showMyAvatar)
			at.x = Math.max(0, at.x - NO_AVATAR);
		return clear(at, DEFSZ, fixtures());
	}

	boolean carries(HudBar o) {
		return (o instanceof IMeter) && (o.c.y > c.y);	// the meters' column makes way for us
	}

	BufferedImage render(boolean lit) {
		return HudArt.speed(sz, cur, max, pspd, lit);
	}

	void click(Coord at) {
		setspeed(HudArt.speedAt(sz, at.x), true);
	}

	Coord oldSize() {
		return oldsz;
	}

	void drawOld(GOut g) {
		int x = 0;
		for (int i = 0; i < 4; i++) {
			Tex t = oldimgs[i][(i == cur) ? 2 : (i > max) ? 0 : 1];
			g.chcolor((i == pspd) ? OLDCHOSEN : Color.WHITE);
			g.image(t, new Coord(x, 0));
			x += t.sz().x;
		}
		g.chcolor();
	}

	/** A press on the old bar picks the speed right away. */
	private void pressOld(int at) {
		int x = 0;
		for (int i = 0; i < 4; i++) {
			x += oldimgs[i][0].sz().x;
			if (at < x) {
				setspeed(i, true);
				break;
			}
		}
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "cur")
			cur = (Integer) args[0];
		else if (msg == "max") {
			max = (Integer) args[0];
			if ((max > cur) && (cur < pspd)) {
				setspeed(Math.min(pspd, max), false);
			}
		}
		stale = true;
	}

	public boolean mousedown(Coord c, int button) {
		if (Config.oldBars) {
			pressOld(c.x);
			return (true);
		}
		if (super.mousedown(c, button))		// the left button drags, the right one locks
			return (true);
		if (locked() || !c.isect(Coord.z, sz))
			return (false);
		click(c);
		return (true);
	}

	public void setspeed(int speed, boolean player) {
		wdgmsg("set", speed);
		if (player) {
			pspd = speed;
			stale = true;
		}
	}

	public void setspeed(int speed) {
		setspeed(speed, true);
	}

	public int getspeed() {
		return pspd;
	}

	boolean first = true;

	@Override
	public void update(long dt) {
		super.update(dt);
		if (first) {
			setspeed(2, true);
			first = false;
		}
	}

	public boolean mousewheel(Coord c, int amount) {
		if (max >= 0)
			setspeed((cur + max + 1 + amount) % (max + 1), true);
		return (true);
	}
}
