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
import java.awt.Font;

import addons.PathWalker;

public class FlowerMenu extends Widget {
	public static Color pink = new Color(255, 0, 128);
	public static IBox pbox;
	/** The original game's petal background (Custom Theme off), as in Ender. */
	public static Tex pbg = Resource.loadtex("gfx/hud/default/bgtex");
	static Color ptc = Color.WHITE;			// the text of all options but these three
	static final Color ptcSteal = new Color(255, 50, 50), ptcInvite = new Color(0, 200, 50),
			ptcMemorize = new Color(252, 186, 3);
	static Text.Foundry ptf = new Text.Foundry(new Font("SansSerif",
			Font.PLAIN, 12));
	static int ph = 30;
	private static final int off = 3;		// from the click to the top left corner of the options
	Petal[] menuOptions;
	/** The object this menu was opened on (for the pathfinder's Ctrl+pick). */
	Gob target;
	Anim anim;
	private int quiet = -2;			// what to answer right away (-1: close it) without showing it; -2: show it
	volatile int taken = -2;		// what was answered (-1: closed), -2: nothing yet

	static {
		Widget.addtype("sm", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				if ((c.x == -1) && (c.y == -1))
					c = parent.ui.lcc;
				String[] opts = new String[args.length];
				for (int i = 0; i < args.length; i++)
					opts[i] = (String) args[i];
				return (new FlowerMenu(c, parent, opts));
			}
		});
		pbox = new IBox("gfx/hud", "tl", "tr", "bl", "br", "extvl", "extvr",
				"extht", "exthb");
	}

	public class Petal extends Widget {
		public String name;
		public int num;
		Tex text;
		private Color colour;
		double a = 1;

		public Petal(String name, int num) {
			super(Coord.z, Coord.z, FlowerMenu.this);
			this.name = name;
			this.num = num;
			Color col = ptc;
			if (name.equals("Steal")) col = ptcSteal;
			else if (name.equals("Invite")) col = ptcInvite;
			else if (name.equals("Memorize")) col = ptcMemorize;
			colour = col;
			// only what is drawn has the number: bots and auto-select go by the name
			text = new TexI(Utils.outline2(ptf.render((num + 1) + ". " + name, col).img, Color.BLACK));
			sz = new Coord(text.sz().x + 25, ph);
		}

		Text ptext, pgold;
		boolean hover;

		public void mousemove(Coord c) {
			hover = c.isect(Coord.z, sz);
			super.mousemove(c);
		}

		public void draw(GOut g) {
			if (Config.panelTheme) {		// flat and dark with a gold edge, light words (the user, 2026-12-29)
				if (ptext == null) {
					String label = (num + 1) + ". " + name;
					ptext = ptf.render(label, colour == ptc ? ChatPanel.TEXT : colour);
					pgold = ptf.render(label, ChatPanel.GOLD);
				}
				int al = (int) (255 * a);
				Window.themeBg(g, Coord.z, sz, a);			// (the theme's colour or texture, as every panel)
				if (hover) { g.chcolor(255, 255, 255, (int) (30 * a)); g.frect(Coord.z, sz); }
				if (hover) g.chcolor(225, 200, 100, al); else g.chcolor(150, 125, 70, (int) (220 * a));
				g.rect(Coord.z, sz.add(1, 1));
				g.chcolor(255, 255, 255, al);
				Text t = hover ? pgold : ptext;
				g.image(t.tex(), sz.div(2).add(t.sz().div(2).inv()));
				g.chcolor();
				return;
			}
			int alpha = (int) (255 * a);
			if (Config.customTheme) {
				Color bg = Config.uiColor;
				g.chcolor(bg.getRed(), bg.getGreen(), bg.getBlue(), (int) (bg.getAlpha() * a));
				g.frect(Coord.z, sz);
				g.chcolor(255, 255, 255, alpha);
			} else {
				// The original game's look (as in Ender): the texture, fading in with the petal
				g.chcolor(new Color(255, 255, 255, (int) (255 * a)));
				g.image(pbg, new Coord(3, 3), new Coord(3, 3), sz.add(new Coord(-6, -6)));
			}
			pbox.draw(g, Coord.z, sz);
			g.image(text, sz.div(2).add(text.sz().div(2).inv()));
		}

		public boolean mousedown(Coord c, int button) {
			if (!pathfind(num))
				wdgmsg(FlowerMenu.this, "cl", num);
			return (true);
		}
	}

	public abstract class Anim {
		long st = System.currentTimeMillis();
		int ms = 250;
		double s = 0.0;

		public void tick() {
			int dt = (int) (System.currentTimeMillis() - st);
			int animlength = (Config.fastFlowerAnim) ? 0 : ms;
			if (dt < animlength)
				s = (double) dt / animlength;
			else
				s = 1;
			if (dt >= animlength)
				end();
			tick2();
		}

		public void end() {
			anim = null;
		}

		public abstract void tick2();
	}

	public class Opening extends Anim {
		public void tick2() {
			for (Petal p : menuOptions)
				p.a = s;
		}
	}

	public class Chosen extends Anim {
		Petal chosen;

		Chosen(Petal c) {
			ms = 750;
			chosen = c;
		}

		public void tick2() {
			for (Petal p : menuOptions) {
				if (p == chosen) {
					if (s > 0.6)
						p.a = 1 - ((s - 0.6) / 0.4);
				} else {
					if (s > 0.3)
						p.a = 0;
					else
						p.a = 1 - (s / 0.3);
				}
			}
		}

		public void end() {
			ui.destroy(FlowerMenu.this);
		}
	}

	public class Cancel extends Anim {
		public void tick2() {
			for (Petal p : menuOptions)
				p.a = 1 - s;
		}

		public void end() {
			ui.destroy(FlowerMenu.this);
		}
	}

	/** One under the other, as wide as the widest, opening at the click but kept inside the game window. */
	private void organize() {
		int w = 0;
		for (Petal p : menuOptions)
			w = Math.max(w, p.sz.x);
		for (Petal p : menuOptions) {
			p.sz.x = w;
			p.c = new Coord(off, off + p.num * ph);
		}
		Coord max = MainFrame.getInnerSize().sub(off + w, off + menuOptions.length * ph);
		c = new Coord(Math.max(0, Math.min(c.x, max.x)), Math.max(0, Math.min(c.y, max.y)));	// not in place: c is ui.lcc
	}

	/**
	 * False: a menu of the client's own, which only the player answers. Nothing is taken from it automatically, and
	 * it is not ui.popupMenu, so scripts and errands do not take it for a menu of the game.
	 */
	protected boolean gameMenu() {
		return true;
	}

	public FlowerMenu(Coord c, Widget parent, String... options) {
		super(c, Coord.z, parent);
		menuOptions = new Petal[options.length];
		for (int i = 0; i < options.length; i++)
			menuOptions[i] = new Petal(options[i], i);
		organize();
		if (gameMenu()) {
			quiet = Drink.choice(options);
			if (quiet == -2) quiet = RepeatOption.choice(options);
			if (quiet == -2) quiet = automatic(options);
			if (quiet != -2) {
				visible = false;
				return;
			}
		}
		ui.grabmouse(this);
		ui.grabkeys(this);
		anim = new Opening();
		if (gameMenu()) {
			gobpos(c);
			ui.popupMenu = this; // sets after it ready
		}
	}

	/** The option the player always wants (see Options, Controls), or -2. Bots choose for themselves. */
	private int automatic(String[] options) {
		boolean first = ui.firstOption.take();		// Ctrl was held at the click, what is held now does not matter
		if (ui.modshift && !first || Errand.scriptRuns()) return -2;
		Errand e = Errand.current();
		if (e != null && e.ownMenus()) return -2;
		int take = first || Config.autoMenu && options.length == 1 ? 0 : -2;
		for (String want : Config.autoOptions.split(",")) {
			for (int i = 0; take == -2 && i < options.length; i++)
				if (want.trim().length() > 0 && options[i].trim().equalsIgnoreCase(want.trim())) take = i;
		}
		if (take != -2 && e != null) e.answered = true;
		return take;
	}

	public void binded() {
		if (quiet != -2) wdgmsg("cl", quiet);
	}

	/** Every answer passes here: a petal, a number key, Esc, a click beside it, a bot. */
	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == this && msg.equals("cl")) taken = (Integer) args[0];
		super.wdgmsg(sender, msg, args);
	}

	/** Finds the object under the menu's spot (the pathfinder's Ctrl+pick walks to it). */
	void gobpos(Coord c) {
		if (ui.mainview == null) return;
		Coord at = ui.mainview.toview(c);
		// null in an aura circle: that click was not for a hidden object's box under it
		target = (ui.mainview.auraatpos(at) == null) ? ui.mainview.gobatpos(at) : null;
	}

	/**
	 * Loontick's pathfinder: holding Ctrl while picking an option (with the Pathfinder
	 * button OFF) walks to the object around obstacles, then picks it.
	 */
	boolean pathfind(int opt) {
		if (ui.modflags() != 2 || Config.pathfinder || target == null || ui.mainview == null) return false;

		if (ui.mainview.walk != null) ui.mainview.walk.stopPF();
		ui.m_util.wait(60);

		ui.mainview.startWalk(new PathWalker(ui.m_util, target));
		ui.mainview.walk.setFlower(this, opt);
		ui.mainview.walk.start();

		return true;
	}

	public boolean mousedown(Coord c, int button) {
		if (anim != null)
			return (true);
		if (!super.mousedown(c, button))
			wdgmsg("cl", -1);
		return (true);
	}

	public void SelectOpt(String OptName) {
		for (int i = 0; i < menuOptions.length; i++) {
			if (menuOptions[i].name.equals(OptName)) {
				wdgmsg(this, "cl", menuOptions[i].num);
				break;
			}
		}
	}

	public boolean haveOpt(String name) {
		for (int i = 0; i < menuOptions.length; i++) {
			if (menuOptions[i].name.equals(name))
				return true;
		}
		return false;
	}
	
	public void closeMenu() {
		wdgmsg("cl", -1);
	}

	public void uimsg(String msg, Object... args) {
		if (quiet != -2) {
			synchronized (ui) {
				if (msg == "cancel" || msg == "act") ui.destroy(this);
			}
			return;
		}
		if (msg == "cancel") {
			anim = new Cancel();
			ui.grabmouse(null);
			ui.grabkeys(null);
		} else if (msg == "act") {
			anim = new Chosen(menuOptions[(Integer) args[0]]);
			ui.grabmouse(null);
			ui.grabkeys(null);
		}
	}

	public void draw(GOut g) {
		if (anim != null)
			anim.tick();
		super.draw(g);
	}
	
	

	@Override
	public void unlink() {
		super.unlink();
		if (UI.getInstance().popupMenu == this) UI.getInstance().popupMenu = null;
	}

	public boolean type(char key, java.awt.event.KeyEvent ev) {
		if ((key >= '0') && (key <= '9')) {
			int opt = (key == '0') ? 9 : (key - '1');
			if (opt >= menuOptions.length)
				return true;
			wdgmsg("cl", opt);
			ui.grabkeys(null);
			return (true);
		} else if (key == 27) {
			wdgmsg("cl", -1);
			ui.grabkeys(null);
			return (true);
		}
		return (false);
	}
}
