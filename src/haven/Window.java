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
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;


public class Window extends Widget implements DTarget {
	static Tex cl = Resource.loadtex("gfx/hud/cleft");
	/** The original game's window background (Custom Theme off): the dark green texture, tiled, as in Ender. */
	static Tex bg = Resource.loadtex("gfx/hud/default/bgtex");
	static Tex cm = Resource.loadtex("gfx/hud/cmain");
	static Tex cr = Resource.loadtex("gfx/hud/cright");
	private final static Set<String> storePosSet = new HashSet<String>();
	protected static BufferedImage[] cbtni = new BufferedImage[] {
			Resource.loadimg("gfx/hud/cbtn"),
			Resource.loadimg("gfx/hud/cbtnd"),
			Resource.loadimg("gfx/hud/cbtnh") };
	protected static BufferedImage[] fbtni = new BufferedImage[] {
			Resource.loadimg("gfx/hud/fbtn"),
			Resource.loadimg("gfx/hud/fbtnd"),
			Resource.loadimg("gfx/hud/fbtnh") };
	static final BufferedImage grip = Resource.loadimg("gfx/hud/gripbr");
	static Color cc = Color.YELLOW;
	static Text.Foundry cf = new Text.Foundry(new Font("Serif", Font.PLAIN, 12));
	static IBox wbox;
	boolean dt = false;
	public boolean justclose = false;
	public Text cap;
	boolean dm = false;
	public Coord atl, asz, wsz;
	public Coord tlo, rbo;
	public Coord mrgn = new Coord(13, 13);
	static final Coord gzsz = new Coord(16,17);
	public Coord doff;
	public Coord oldSize;
	public IButton cbtn;
	public IButton fbtn;
	public boolean folded;
	public boolean gripbtn;
	ArrayList<Widget> wfolded;
	protected Coord ssz;
	protected boolean draw_cap = true;
	/* Window animations (Config.windowAnims; the user, 2026-11-27): it grows and fades in over ANIM_MS
	 * as it opens, and shrinks and fades away as it closes, as in the Hurricane client. */
	static final double ANIM_MS = 100;
	private long born = System.currentTimeMillis();

	static {
		Widget.addtype("wnd", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				if (args.length < 2)
					return (new Window(c, (Coord) args[0], parent, null));
				else
					return (new Window(c, (Coord) args[0], parent,
							(String) args[1]));
			}
		});
		wbox = new IBox("gfx/hud", "tl", "tr", "bl", "br", "extvl", "extvr",
				"extht", "exthb");
		storePosSet.add("Inventory");
		storePosSet.add("Cupboard");
		storePosSet.add("Equipment");
		storePosSet.add("Character Sheet");
		storePosSet.add("Kin");
		storePosSet.add("Study");
		storePosSet.add("Table");
		storePosSet.add("Crafting");                     // (its own window now: Makewindow)
		storePosSet.add("Search");                       // (ActionSearch)
	}

	protected void placecbtn() {
		cbtn.c = new Coord(wsz.x - 3 - Utils.imgsz(cbtni[0]).x, 3).add(mrgn
				.inv().add(wbox.tloff().inv()));
		fbtn.c = new Coord(cbtn.c.x - 1 - Utils.imgsz(fbtni[0]).x, cbtn.c.y);
	}

	public Window(Coord c, Coord sz, Widget parent, String cap, Coord tlo,
			Coord rbo) {
		super(c, new Coord(0, 0), parent);
		this.tlo = tlo;
		this.rbo = rbo;
		cbtn = new IButton(Coord.z, this, cbtni[0], cbtni[1], cbtni[2]);
		fbtn = new IButton(Coord.z, this, fbtni[0], fbtni[1], fbtni[2]);
		fbtn.hide();
		folded = false;
		wfolded = new ArrayList<Widget>();
		if (cap != null)
			this.cap = cf.render(cap, cc);
		ssz = new Coord(sz);
		sz = sz.add(tlo).add(rbo).add(wbox.bisz()).add(mrgn.mul(2));
		this.sz = sz;
		atl = new Coord(wbox.bl.sz().x, wbox.bt.sz().y).add(tlo);
		wsz = sz.add(tlo.inv()).add(rbo.inv());
		asz = new Coord(wsz.x - wbox.bl.sz().x - wbox.br.sz().x - mrgn.x, wsz.y
				- wbox.bt.sz().y - wbox.bb.sz().y - mrgn.y);
		placecbtn();
		setfocustab(true);
		parent.setfocus(this);
		loadpos();
	}

	public Window(Coord c, Coord sz, Widget parent, String cap) {
		this(c, sz, parent, cap, new Coord(0, 0), new Coord(0, 0));
	}

	public void cdraw(GOut g) {
	}

	/* How far it has opened (smoothly, as Hurricane does), 1 once it is fully there. */
	protected double appear() {
		if (!Config.windowAnims)
			return (1);
		double t = (System.currentTimeMillis() - born) / ANIM_MS;
		return ((t >= 1) ? 1 : smooth(Math.max(0, t)));
	}

	static double smooth(double t) {
		return (t * t * (3 - 2 * t));
	}

	public void show() {
		if (!visible)
			born = System.currentTimeMillis();	// (opened again: it grows in again)
		super.show();
	}

	/* Hidden (as the Kin window is, by its button): it shrinks away first, as when closed. */
	public void hide() {
		if (visible && Config.windowAnims && (parent != null) && (ui != null))
			new Ghost(this, false);
		super.hide();
	}

	/* Shows it if hidden, hides it if shown, animated either way. */
	public void toggleShown() {
		if (visible)
			hide();
		else
			show();
	}

	/* Closed: drawn a moment longer where it was, shrinking away (Ghost), unless animations are off. */
	public void destroy() {
		super.destroy();
		if (Config.windowAnims && visible && (parent != null) && (ui != null))
			new Ghost(this, true);
	}

	/* A closed window's last moment: it shrinks and fades away where it stood, and cannot be clicked. */
	static class Ghost extends Widget {
		final Window w;
		final long start = System.currentTimeMillis();
		final double from;
		final boolean closed;

		Ghost(Window w, boolean closed) {
			super(w.c, w.sz, w.parent);
			this.w = w;
			this.closed = closed;
			this.from = w.appear();	// (closed while still opening: from where it had got to)
		}

		public void draw(GOut g) {
			double t = (System.currentTimeMillis() - start) / ANIM_MS;
			if (t >= 1 || (!closed && w.visible)) {	// (done; or a hidden one shown again: it draws itself)
				unlink();
				return;
			}
			try {
				drawGrowing(w, g, smooth(1 - t) * from);
			} catch (RuntimeException e) {	// (something in it that cannot be drawn once closed: it just goes)
				unlink();
			}
		}

		public boolean mousedown(Coord c, int button) {
			return (false);
		}

		public boolean mouseup(Coord c, int button) {
			return (false);
		}
	}

	public void draw(GOut og) {
		GOut g = og.reclip(tlo, wsz);

		if (Config.customTheme) {
			// Fill the background with the custom color from Config
			g.chcolor(Config.uiColor); // Set the color
			g.frect(new Coord(0, 0), wsz); // Fill the entire area with the color
			g.chcolor(); // Reset the color
		} else {
			// The original game's look (as in Ender): the texture tiled inside the frame
			Coord bgc = new Coord();
			for (bgc.y = 3; bgc.y < wsz.y - 6; bgc.y += bg.sz().y) {
				for (bgc.x = 3; bgc.x < wsz.x - 6; bgc.x += bg.sz().x)
					g.image(bg, bgc, new Coord(3, 3), wsz.add(new Coord(-6, -6)));
			}
		}

		cdraw(og.reclip(xlate(Coord.z, true), sz));
		wbox.draw(g, Coord.z, wsz);

		if (cap != null && draw_cap) {
			GOut cg = og.reclip(new Coord(0, -7), sz.add(0, 7));
			int w = cap.tex().sz().x;
			int x0 = (folded) ? (mrgn.x + (w / 2)) : (sz.x / 2) - (w / 2);
			cg.image(cl, new Coord(x0 - cl.sz().x, 0));
			cg.image(cm, new Coord(x0, 0), new Coord(w, cm.sz().y));
			cg.image(cr, new Coord(x0 + w, 0));
			cg.image(cap.tex(), new Coord(x0, 0));
		}
		super.draw(og);
	}

	public void checkfold() {
		for (Widget wdg = child; wdg != null; wdg = wdg.next) {
			if ((wdg == cbtn) || (wdg == fbtn))
				continue;
			if (folded) {
				if (wdg.visible) {
					wdg.hide();
					wfolded.add(wdg);
				}
			} else if (wfolded.contains(wdg)) {
				wdg.show();
			}
		}
		Coord max = new Coord(ssz);
		if (folded) {
			max.y = 0;
		} else {
			wfolded.clear();
		}
		if(this.cap.text.equals("Menu")){
			if(folded) max.y = 18;
			else max = oldSize;
			recalcSize(max);}
		else
			recalcsz(max);
	}

	protected void recalcsz(Coord max) {
		sz = max.add(wbox.bsz().add(mrgn.mul(2)).add(tlo).add(rbo)).add(-1, -1);
		wsz = sz.sub(tlo).sub(rbo);
		if (folded)
			wsz.y = wsz.y / 2;
		asz = wsz.sub(wbox.bl.sz()).sub(wbox.br.sz()).sub(mrgn.mul(2));
	}
	
	public void recalcSize(Coord size){
		sz = size;
		ssz = sz;
		wsz = sz.sub(tlo).sub(rbo);
		asz = wsz.sub(wbox.bl.sz()).sub(wbox.br.sz()).sub(mrgn.mul(2));
	}

	public void pack() {
		boolean isrunestone = cap.text.equals("Runestone");
		Coord max = new Coord(0, 0);
		for (Widget wdg = child; wdg != null; wdg = wdg.next) {
			if ((wdg == cbtn) || (wdg == fbtn))
				continue;
			Coord br = wdg.c.add(wdg.sz);
			if (br.x > max.x)
				max.x = br.x;
			if (br.y > max.y)
				max.y = br.y;
		}
		ssz = max;
		checkfold();
		placecbtn();
	}

	/** Drawn as the chat panel is (the server's "style" "panel": its Developer Tools; the user, 2026-12-28): its buttons, lists, boxes and log flat and dark (see panel()). */
	public boolean panel = false;

	/** Is this widget in a window drawn as the chat panel? */
	public static boolean panel(Widget w) {
		for (Widget p = (w == null) ? null : w.parent; p != null; p = p.parent) {
			if (p instanceof Panelled)
				return (true);
			if (p instanceof Window)
				return (((Window) p).panel || Config.panelTheme);	// (every window's insides flat, Options > Interface; its frame stays the theme's, as the chat's: the user, 2026-12-29)
		}
		return (false);
	}

	/**
	 * A widget drawn as the chat panel is, though not a window (the login screen's boxes, the
	 * character list: the user, 2026-12-29): the buttons, text boxes and lists inside it take
	 * the panel's look.
	 */
	public interface Panelled { }

	static final Text.Foundry PANEL_TITLE = new Text.Foundry(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 12), ChatPanel.GOLD);

	/**
	 * A panel's background, as the theme says (Options > Interface; the user, 2026-12-29: it must follow
	 * the theme everywhere): with Use Custom Theme, the Window Color (Config.uiColor, its see-through
	 * too); without, the original game's texture. 'alpha' fades it (0 to 1: a right-click menu opening).
	 */
	public static void themeBg(GOut g, Coord ul, Coord sz, double alpha) {
		if (Config.customTheme) {
			Color c = Config.uiColor;
			g.chcolor(c.getRed(), c.getGreen(), c.getBlue(), (int) (c.getAlpha() * alpha));
			g.frect(ul, sz);
		} else {
			g.chcolor(255, 255, 255, (int) (255 * alpha));
			Coord bgc = new Coord();
			for (bgc.y = ul.y; bgc.y < ul.y + sz.y; bgc.y += bg.sz().y)
				for (bgc.x = ul.x; bgc.x < ul.x + sz.x; bgc.x += bg.sz().x)
					g.image(bg, bgc, ul, sz);
		}
		g.chcolor();
	}

	public static void themeBg(GOut g, Coord ul, Coord sz) { themeBg(g, ul, sz, 1); }

	/** One square of an inventory or a toolbar (sz: the picture's, 32 x 32), flat in the panel's look. */
	public static void drawSlot(GOut g, Coord p, Coord sz) {
		g.chcolor(0, 0, 0, 90);
		g.frect(p, sz);
		g.chcolor(90, 80, 60, 200);
		g.rect(p, sz);
		g.chcolor();
	}

	/** A panel box sz big at ul, as the chat panel: dark and see-through, the gold border, and a title bar if there is a title. */
	public static void drawPanelBox(GOut g, Coord ul, Coord sz, Tex title) {
		g.chcolor(0, 0, 0, 90);						// (a soft shadow)
		g.frect(ul.add(3, 4), sz);
		themeBg(g, ul, sz);
		if (title != null) {
			g.chcolor(0, 0, 0, 60);
			g.frect(ul.add(1, 1), new Coord(sz.x - 2, 22));
			g.chcolor(ChatPanel.BORDER);
			g.line(ul.add(1, 23), ul.add(sz.x - 1, 23), 1);
		}
		g.chcolor(ChatPanel.BORDER);
		g.rect(ul, sz.add(1, 1));
		g.chcolor();
		if (title != null)
			g.image(title, ul.add(10, 12 - title.sz().y / 2));
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "style") {
			panel = (args.length > 0) && "panel".equals(args[0]);
		} else if (msg == "pack") {
			pack();
		} else if (msg == "dt") {
			dt = (Integer) args[0] != 0;
		} else {
			super.uimsg(msg, args);
		}
	}

	public Coord xlate(Coord c, boolean in) {
		Coord ctl = wbox.tloff();
		if (in)
			return (c.add(ctl).add(tlo).add(mrgn));
		else
			return (c.add(ctl.inv()).add(tlo.inv()).add(mrgn.inv()));
	}

	public boolean mousedown(Coord c, int button) {
		parent.setfocus(this);
		raise();
		if (super.mousedown(c, button))
			return (true);
		if (!c.isect(tlo, sz.add(tlo.inv()).add(rbo.inv())))
			return (false);
		if (button == 1) {
			ui.grabmouse(this);
			dm = true;
			doff = c;
		}
		return (true);
	}

	public boolean mouseup(Coord c, int button) {
		if (dm) {
			ui.grabmouse(null);
			dm = false;
			storepos();
		} else {
			super.mouseup(c, button);
		}
		return (true);
	}

	public void mousemove(Coord c) {
		if (dm) {
			this.c = this.c.add(c.add(doff.inv()));
		} else {
			super.mousemove(c);
		}
	}

	private void storepos() {
		if (cap == null) {
			return;
		}
		String name = cap.text;
		if (storePosSet.contains(name)) {
			Config.setWindowOpt(name + "_pos", c.toString());
			return;
		}
	}

	private void loadpos() {
		if (cap == null) {
			return;
		}
		String name = cap.text;
		if (storePosSet.contains(name)) {
			c = new Coord(Config.window_props.getProperty(name + "_pos",
					c.toString()));
			return;
		}
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == cbtn) {
			if (justclose)
				ui.destroy(this);
			else
				wdgmsg("close");
		} else if (sender == fbtn) {
			folded = !folded;
			checkfold();
		} else {
			super.wdgmsg(sender, msg, args);
		}
	}

	public boolean type(char key, java.awt.event.KeyEvent ev) {
		if (key == 27) {
			if (justclose)
				ui.destroy(this);
			else
				wdgmsg("close");
			return (true);
		}
		return (super.type(key, ev));
	}

	public boolean drop(Coord cc, Coord ul) {
		if (dt) {
			wdgmsg("drop", cc);
			return (true);
		}
		return (false);
	}

	public boolean iteminteract(Coord cc, Coord ul) {
		return (false);
	}

	public Object tooltip(Coord c, boolean again) {
		Object ret = super.tooltip(c, again);
		if (ret != null)
			return (ret);
		else
			return ("");
	}
}
