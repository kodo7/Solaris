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

public class CheckBox extends Widget {
	static Tex box, mark;
	public boolean a = false;
	Text lbl;

	static {
		Widget.addtype("chk", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				return (new CheckBox(c, parent, (String) args[0]));
			}
		});
		box = Resource.loadtex("gfx/hud/chkbox");
		mark = Resource.loadtex("gfx/hud/chkmark");
	}

	/**
	 * The box picture is 32 high, but the box itself only fills its lower part (rows 18-31); the top
	 * is room for the tick to stick up into. A click above CLICK_TOP is not this box's: it goes on to
	 * whatever lies underneath (the box above, set 25 apart in the options window). (The user,
	 * 2026-11-29: boxes ticked the one below what was clicked.)
	 */
	static final int CLICK_TOP = 16;

	/** Only where it can be clicked: the empty top of the picture covers the box above. */
	public Object tooltip(Coord c, boolean again) {
		return c.y < CLICK_TOP ? null : super.tooltip(c, again);
	}

	public CheckBox(Coord c, Widget parent, String lbl) {
		super(c, box.sz(), parent);
		this.lbl = Text.std.render(lbl, java.awt.Color.WHITE);
		sz = new Coord(box.sz().x + this.lbl.sz().x, box.sz().y);	// (the label sits beside the box, in the same height: not below it)
	}
	
	public void setText(String t) {
		lbl = Text.std.render(t, java.awt.Color.WHITE);
		sz = new Coord(box.sz().x + lbl.sz().x, box.sz().y);
	}

	public boolean mousedown(Coord c, int button) {
		if (button != 1 || c.y < CLICK_TOP)
			return (false);
		a = !a;
		changed(a);
		return (true);
	}

	public void draw(GOut g) {
		if (Window.panel(this)) { drawpanel(g); return; }
		g.image(lbl.tex(), new Coord(box.sz().x, box.sz().y - lbl.sz().y));
		g.image(box, Coord.z);
		if (a)
			g.image(mark, Coord.z);
		super.draw(g);
	}

	/** In a panel window (Window.panel): a small dark box with a gold frame, as the chat panel's parts (the user, 2026-12-29). */
	private void drawpanel(GOut g) {
		int bx = 6, by = 18;
		g.chcolor(0, 0, 0, 150);
		g.frect(new Coord(bx, by), new Coord(12, 12));
		g.chcolor(ChatPanel.GOLD);
		g.rect(new Coord(bx, by), new Coord(13, 13));
		if (a) {
			if (this instanceof RadioGroup.RadioButton) {
				g.frect(new Coord(bx + 3, by + 3), new Coord(6, 6));
			} else {
				g.line(new Coord(bx + 2, by + 6), new Coord(bx + 5, by + 9), 2);
				g.line(new Coord(bx + 5, by + 9), new Coord(bx + 10, by + 2), 2);
			}
		}
		g.chcolor();
		g.image(lbl.tex(), new Coord(box.sz().x, box.sz().y - lbl.sz().y));
		super.draw(g);
	}

	public void changed(boolean val) {
		wdgmsg("ch", a);
	}
}
