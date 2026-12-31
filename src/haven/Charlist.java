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

/**
 * The character list, drawn as the chat panel is (the user, 2026-12-29): one panel, "Your
 * Characters", a dark card for each character (portrait, name, a flat Play button), and the
 * server's New Character button at its foot. Up and Down in the title bar (or the mouse wheel)
 * when there are more than fit. Log Out, in the window's bottom left corner, comes and goes with it.
 */
public class Charlist extends Widget implements Window.Panelled {
    public static final int W = 330, TOP = 32, CARD = 96, GAP = 8, PAD = 10, FOOT = 40;
    /** The space it sits in, on the 600 tall picture: from under the logo (gfx/logo2, 187 tall) to the bottom. It is centred in it. */
    public static final int LOGO_BOTTOM = 187, SPACE = 600 - LOGO_BOTTOM;
    /** Where that space starts (its y when made: RemoteUI puts it there). */
    private final int spaceTop;
    private final LogOutCorner logout;
    static final Tex TITLE = Window.PANEL_TITLE.render("Your Characters").tex();
    public int height, y;
    public Button sau, sad;
    public List<Char> chars = new ArrayList<Char>();
	/** What there is once per account. */
	static class Mine {
		Charlist instance;
	}

	public static Charlist getInstance() {
		return Account.here().own(Mine.class).instance;
	}
    /** The card under the mouse (its place in the list), or -1. */
    int hover = -1;

    public static class Char {
	static Text.Foundry tf = new Text.Foundry(new java.awt.Font("Serif", java.awt.Font.PLAIN, 18), ChatPanel.TEXT);
	static Text.Foundry tg = new Text.Foundry(new java.awt.Font("Serif", java.awt.Font.PLAIN, 18), ChatPanel.GOLD);
	String name;
	Text nt, ng;
	Avaview ava;
	Button plb;

	public Char(String name) {
	    this.name = name;
	    nt = tf.render(name);
	    ng = tg.render(name);
	}
    }

    static {
	Widget.addtype("charlist", new WidgetFactory() {
		public Widget create(Coord c, Widget parent, Object[] args) {
		    return(new Charlist(c, parent, (Integer)args[0]));
		}
	    });
    }

    /** As tall as the cards shown need (at least one, at most 'height'), so it never runs past the screen. */
    private static int tall(int cards, int height) { return(TOP + Math.max(1, Math.min(cards, height)) * (CARD + GAP) + FOOT); }

    public Charlist(Coord c, Widget parent, int height) {
	super(c, new Coord(W, tall(0, height)), parent);
	this.height = height;
	spaceTop = c.y;
	centre();
	y = 0;
	sau = new Button(new Coord(W - 2 * 46 - 4, 3), 44, this, "Up") {
		public void click() {
		    scroll(-1);
		}
	    };
	sad = new Button(new Coord(W - 46 - 4, 3), 44, this, "Down") {
		public void click() {
		    scroll(1);
		}
	    };
	sau.visible = sad.visible = false;
	logout = new LogOutCorner(parent);
	Account.here().own(Mine.class).instance = this;
    }

    /** Centred in the space under the logo, as tall as it is now (the user, 2026-12-29), but never down onto Log Out. */
    private void centre() {
	int y = spaceTop + Math.max(0, (SPACE - sz.y) / 2);
	this.c = new Coord(this.c.x, Math.min(y, LogOutCorner.top() - 4 - sz.y));
    }

    public void scroll(int amount) {
	y += amount;
	synchronized(chars) {
	    if(y > chars.size() - height)
		y = chars.size() - height;
	}
	if(y < 0)
	    y = 0;
    }

    private int cardY(int i) { return(TOP + i * (CARD + GAP)); }

    public void draw(GOut g) {
	centre();		// (the window may have been resized)
	Window.drawPanelBox(g, Coord.z, sz, TITLE);
	synchronized(chars) {
	    for(Char c : chars) {
		c.ava.visible = false;
		c.plb.visible = false;
	    }
	    for(int i = 0; (i < height) && (i + this.y < chars.size()); i++) {
		Char c = chars.get(i + this.y);
		int cy = cardY(i);
		boolean on = (i + this.y) == hover;
		g.chcolor(on ? ChatPanel.SELBG : new Color(255, 255, 255, 14));
		g.frect(new Coord(PAD, cy), new Coord(W - 2 * PAD, CARD));
		g.chcolor(on ? ChatPanel.BORDER : new Color(90, 80, 60, 160));
		g.rect(new Coord(PAD, cy), new Coord(W - 2 * PAD + 1, CARD + 1));
		g.chcolor();
		c.ava.visible = true;
		c.plb.visible = true;
		int off = (CARD - c.ava.sz.y) / 2;
		c.ava.c = new Coord(PAD + off, cy + off);
		c.plb.c = new Coord(W - PAD - 8 - 76, cy + CARD - 8 - 19);
		g.image((on ? c.ng : c.nt).tex(), new Coord(PAD + off + c.ava.sz.x + 12, cy + 12));
	    }
	}
	for(Widget w = child; w != null; w = w.next) {		// the server's New Character button: at the foot, the panel's width
	    if((w instanceof Button) && !(w instanceof PlayButton) && (w != sau) && (w != sad)) {
		w.c = new Coord(PAD, sz.y - FOOT + 8);
		w.sz = new Coord(W - 2 * PAD, w.sz.y);
	    }
	}
	try{
	    super.draw(g);
	} catch (Exception e) {
	    System.out.println("qweqwe");
	}
    }

    /** A card's Play button (its own kind, so the New Character button is never taken for one: a Play
     *  button made just before its card was listed was once stretched to the panel's width, 2026-12-29). */
    static class PlayButton extends Button {
	PlayButton(Widget parent) { super(new Coord(0, 0), 76, parent, "Play"); }
    }

    /** Log Out. Beside the list, not in it (a widget gets no clicks outside of its parent), and
     *  Panelled, so that its button is flat as the list's are. */
    static class LogOutCorner extends Widget implements Window.Panelled {
	static final int WIDTH = 100, HEIGHT = 19, EDGE = 6;

	LogOutCorner(Widget parent) {
	    super(Coord.z, new Coord(WIDTH, HEIGHT), parent);
	    new Button(Coord.z, WIDTH, this, "Log Out") {
		public void click() {
		    ui.sess.close();
		}
	    };
	    place();
	}

	/** Its top, in the window as it is now. */
	static int top() { return(MainFrame.getInnerSize().y - EDGE - HEIGHT); }

	private void place() {
	    if(parent != ui.root)
		parent.sz = MainFrame.getInnerSize();	// (the server's screen: as big as the window, or clicks get lost)
	    c = new Coord(EDGE, top());
	}

	public void draw(GOut g) {
	    place();
	    super.draw(g);
	}
    }

    private boolean isPlay(Widget w) {
	synchronized(chars) {
	    for(Char c : chars) if(c.plb == w) return(true);
	}
	return(false);
    }

    public void mousemove(Coord c) {
	hover = -1;
	for(int i = 0; (i < height) && (i + this.y < chars.size()); i++) {
	    int cy = cardY(i);
	    if((c.x >= PAD) && (c.x < W - PAD) && (c.y >= cy) && (c.y < cy + CARD)) hover = i + this.y;
	}
	super.mousemove(c);
    }

    public boolean mousewheel(Coord c, int amount) {
	scroll(amount);
	return(true);
    }

    public static boolean choose_player(String name) {
    	Charlist instance = getInstance();
    	if (instance != null) {
    		Account.here().charName = name;
    		Account.here().title(name);
    		instance.wdgmsg("play", name);
    		return true;
    	}
    	return false;
    }

    public void wdgmsg(Widget sender, String msg, Object... args) {
	if(sender instanceof Button && isPlay(sender)) {
	    synchronized(chars) {
		for(Char c : chars) {
		    if(sender == c.plb) {
			Account.here().charName = c.name;
			ui.account.title(c.name);
			wdgmsg("play", c.name);
		    }
		}
	    }
	} else if(sender instanceof Avaview) {
	} else {
	    super.wdgmsg(sender, msg, args);		// (the New Character button: to the server, as its own)
	}
    }

    public void uimsg(String msg, Object... args) {
	if(msg == "add") {
	    Char c = new Char((String)args[0]);
	    List<Indir<Resource>> resl = new LinkedList<Indir<Resource>>();
	    for(int i = 1; i < args.length; i++)
		resl.add(ui.sess.getres((Integer)args[i]));
	    c.ava = new Avaview(new Coord(0, 0), this, resl);
	    c.ava.visible = false;
	    c.plb = new PlayButton(this);
	    c.plb.visible = false;
	    synchronized(chars) {
		chars.add(c);
		sz = new Coord(W, tall(chars.size(), height));
		centre();
		if(chars.size() > height)
		    sau.visible = sad.visible = true;
	    }
	}
    }

    @Override
    public void destroy() {
     ui.destroy(logout);		// (the server removes only its own widgets)
     Account.here().own(Mine.class).instance = null;
    }
}
