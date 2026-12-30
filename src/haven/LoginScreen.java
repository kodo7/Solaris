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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

import union.APXUtils;
import union.APXUtils.AccountInfo;

/**
 * The login screen. Drawn as the chat panel is (the user, 2026-12-29: "less clunky buttons and
 * more smooth windows"): the login box is a dark see-through panel, "Log In", bottom right, with
 * flat text boxes, a small Save Login tick and a flat Log In button; the saved logins are a
 * panel of their own, "Saved Logins", top left: click a name to log in, x to forget it.
 *
 * The picture behind keeps its own size, in the middle of the window, with black around it (a
 * narrower window cuts its sides), and the panels keep clear of the faces, the names and
 * "Trevhaven" in it (the user, 2026-12-30).
 */
public class LoginScreen extends Widget {
	Login cur;
	Text error;
	static Text.Foundry textf, textfs;
	Tex bg = Resource.loadtex("gfx/loginscr");
	Tex logo = Resource.loadtex("gfx/logo");
	Text progress = null;
	/** Between a panel and the edge of the picture or of the window. */
	static final int MARGIN = 6;
	/** The Log In panel with a username and a password. */
	static final int PWBOX_HEIGHT = 196;
	/** The panels' small grey labels, their text, and their titles. */
	static final Text.Foundry dimf = new Text.Foundry(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 11), new Color(160, 155, 140));
	static final Text.Foundry rowf = new Text.Foundry(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 12), ChatPanel.TEXT);
	static final Text.Foundry rowg = new Text.Foundry(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 12), ChatPanel.GOLD);
	static final Tex LOGIN_TITLE = Window.PANEL_TITLE.render("Log In").tex(), SAVED_TITLE = Window.PANEL_TITLE.render("Saved Logins").tex();

	static {
		textf = new Text.Foundry(new java.awt.Font("Sans", java.awt.Font.PLAIN, 16));
		textfs = new Text.Foundry(new java.awt.Font("Sans", java.awt.Font.PLAIN, 14));
	}

	/* Login saving */
	/** What there is once per account. */
	static class Mine {
		LoginScreen instance;
	}

	/** The Saved Logins panel (none if nothing is saved). */
	Saved saved;

	static Comparator<AccountInfo> comparator = new Comparator<AccountInfo>() {
	    public int compare(AccountInfo c1, AccountInfo c2) {
	        return c1.login.compareToIgnoreCase(c2.login);
	    }
	};

	/** The Saved Logins panel, made again (after a login is saved or forgotten). */
	public static void spawnLoginButtons() {
		final LoginScreen instance = Account.here().own(Mine.class).instance;
		if (instance == null) return;
		if (instance.saved != null) {
			instance.saved.unlink();
			instance.saved.destroy();
			instance.saved = null;
		}
		List<AccountInfo> accList = new ArrayList<AccountInfo>(APXUtils.accounts.values());
		if (accList.isEmpty()) return;
		Collections.sort(accList, comparator);
		instance.saved = instance.new Saved(accList);
	}

	/** The saved logins, as a list on a panel: a name logs in, its x forgets it. */
	class Saved extends Widget implements Window.Panelled {
		/* No bigger: wider reaches "Dodoe" (top left), an eighth row "Trevhaven" (top right). */
		static final int WIDTH = 168, ROW = 24, SHOWN = 7, TOP = 32;
		final List<AccountInfo> accs;
		final List<Text> names, golds;
		final Tex x = dimf.render("x").tex(), hint = dimf.render("Click a name to log in.").tex();
		int hover = -1, from = 0;
		boolean hoverX;

		Saved(List<AccountInfo> accs) { this(accs, render(accs, rowf), render(accs, rowg)); }

		/** (Its names are made before it is: it is drawn as soon as it is made, from another thread. A crash on logging out, 2026-12-29.) */
		private Saved(List<AccountInfo> accs, List<Text> names, List<Text> golds) {
			super(Coord.z, new Coord(WIDTH, TOP + Math.min(SHOWN, accs.size()) * ROW + 26), LoginScreen.this);
			this.accs = accs;
			this.names = names;
			this.golds = golds;
		}

		public void draw(GOut g) {
			Window.drawPanelBox(g, Coord.z, sz, SAVED_TITLE);
			if (accs == null || golds == null) return;			// (not filled in yet)
			for (int i = 0; i < SHOWN && i + from < golds.size(); i++) {
				int y = TOP + i * ROW, n = i + from;
				g.chcolor(n == hover ? ChatPanel.SELBG : new Color(255, 255, 255, 18));
				g.frect(new Coord(8, y), new Coord(sz.x - 16, ROW - 4));
				g.chcolor();
				Tex name = (n == hover ? golds : names).get(n).tex();
				g.reclip(new Coord(16, y + 3), new Coord(sz.x - 42, name.sz().y)).image(name, Coord.z);	// (a long one stops short of the x)
				if (n == hover && hoverX) g.chcolor(ChatPanel.GOLD);
				g.image(x, new Coord(sz.x - 22, y + 3));
				g.chcolor();
			}
			g.image(hint, new Coord(8, sz.y - 18));
		}

		private int row(Coord c) {
			if (accs == null || c.x < 8 || c.x > sz.x - 8 || c.y < TOP) return (-1);
			int i = (c.y - TOP) / ROW;
			return ((i < SHOWN && i + from < accs.size() && (c.y - TOP) % ROW < ROW - 4) ? i + from : -1);
		}

		public void mousemove(Coord c) {
			hover = row(c);
			hoverX = c.x >= sz.x - 28;
		}

		public boolean mousedown(Coord c, int button) {
			int n = row(c);
			if (n < 0 || button != 1) return (super.mousedown(c, button));
			AccountInfo info = accs.get(n);
			if (c.x >= sz.x - 28) {				// x: forgotten
				APXUtils._sa_delete_account(info.login);
				LoginScreen.spawnLoginButtons();
			} else {
				LoginScreen.this.wdgmsg("forget");
				LoginScreen.this.wdgmsg(LoginScreen.this, "login", new Object[] { info.login, info.password, false });
			}
			return (true);
		}

		public boolean mousewheel(Coord c, int amount) {
			if (accs != null) from = Math.max(0, Math.min(accs.size() - SHOWN, from + amount));
			return (true);
		}
	}
	/** Each saved login's name, in this font. */
	static List<Text> render(List<AccountInfo> accs, Text.Foundry f) {
		List<Text> l = new ArrayList<Text>();
		for (AccountInfo a : accs) l.add(f.render(a.login));
		return (l);
	}
	/* End of login saving */

	public LoginScreen(Widget parent) {
		super(Coord.z, MainFrame.getInnerSize(), parent);	// (the whole window: a panel outside of it gets no clicks)
		setfocustab(true);
		parent.setfocus(this);
		Account.here().own(Mine.class).instance = this;
		spawnLoginButtons();
	}

	//may fails.
	public static boolean login(String charname) {
		LoginScreen instance = Account.here().own(Mine.class).instance;
		if (instance == null) return false;
		Iterator<APXUtils.AccountInfo> iterator = APXUtils.accounts.values().iterator();
		while (iterator.hasNext()) {
			APXUtils.AccountInfo info = iterator.next();
			if (info.login.equals(charname)) {
				instance.wdgmsg("forget");
				instance.wdgmsg(instance, "login", new Object[] { info.login, info.password, false });
				return true;
			}
		}
		return false;
	}

	/** The login box: a panel, "Log In", bottom right. */
	private static abstract class Login extends Widget implements Window.Panelled {
		private Login(Coord c, Coord sz, Widget parent) {
			super(c, sz, parent);
		}

		abstract Object[] data();

		abstract boolean enter();

		public void draw(GOut g) {
			Window.drawPanelBox(g, Coord.z, sz, LOGIN_TITLE);
			super.draw(g);
		}
	}

	/** A small tick box with its words, drawn as the panel's parts. */
	static class Tick extends Widget {
		boolean a;
		final Tex label;

		Tick(Coord c, Widget parent, String text, boolean a) {
			super(c, new Coord(120, 14), parent);
			this.a = a;
			label = rowf.render(text).tex();
		}

		public void draw(GOut g) {
			g.chcolor(0, 0, 0, 150);
			g.frect(new Coord(0, 1), new Coord(12, 12));
			g.chcolor(ChatPanel.GOLD);
			g.rect(new Coord(0, 1), new Coord(13, 13));
			if (a) {
				g.line(new Coord(2, 7), new Coord(5, 10), 2);
				g.line(new Coord(5, 10), new Coord(10, 3), 2);
			}
			g.chcolor();
			g.image(label, new Coord(20, 0));
		}

		public boolean mousedown(Coord c, int button) {
			if (button != 1) return (false);
			a = !a;
			return (true);
		}
	}

	private class Pwbox extends Login {
		TextEntry user, pass;
		Tick savepass;
		Button loginb;
		final Tex ul = dimf.render("Username").tex(), pl = dimf.render("Password").tex();

		private Pwbox(String username, boolean save) {
			super(Coord.z, new Coord(220, PWBOX_HEIGHT), LoginScreen.this);
			setfocustab(true);
			user = new TextEntry(new Coord(14, 50), new Coord(192, 18), this, username);
			pass = new TextEntry(new Coord(14, 98), new Coord(192, 18), this, "");
			pass.pw = true;
			savepass = new Tick(new Coord(14, 130), this, "Save Login", save);
			loginb = new Button(new Coord(14, 160), 192, this, "Log In");
			if (user.text.equals(""))
				setfocus(user);
			else
				setfocus(pass);
		}

		public void draw(GOut g) {
			super.draw(g);
			g.image(ul, new Coord(14, 34));
			g.image(pl, new Coord(14, 82));
		}

		public void wdgmsg(Widget sender, String name, Object... args) {
			if (sender == loginb) submit();
		}

		Object[] data() {
			Object[] data = new Object[] { user.text, pass.text, savepass.a };
			APXUtils._sa_add_data(data);
			return data;
		}

		boolean enter() {
			if (user.text.equals("")) {
				setfocus(user);
				return (false);
			} else if (pass.text.equals("")) {
				setfocus(pass);
				return (false);
			} else {
				return (true);
			}
		}
	}

	private class Tokenbox extends Login {
		Tex label;
		Button loginb, forget;

		private Tokenbox(String username) {
			super(Coord.z, new Coord(220, 124), LoginScreen.this);
			label = rowf.render("Identity is saved for " + username).tex();
			loginb = new Button(new Coord(14, 64), 192, this, "Log In");
			forget = new Button(new Coord(14, 92), 192, this, "Forget Me");
		}

		Object[] data() {
			return (new Object[0]);
		}

		boolean enter() {
			return (true);
		}

		public void wdgmsg(Widget sender, String name, Object... args) {
			if (sender == forget) {
				LoginScreen.this.wdgmsg("forget");
				return;
			}
			if (sender == loginb) { submit(); return; }
			super.wdgmsg(sender, name, args);
		}

		public void draw(GOut g) {
			super.draw(g);
			g.image(label, new Coord(14, 36));
		}
	}

	/** Log In pressed (or Enter): sent if the box has what it needs. */
	private void submit() {
		if ((cur != null) && cur.enter())
			wdgmsg("login", cur.data());
	}

	private void mklogin() {
		synchronized (ui) {
			progress(null);
		}
	}

	private void error(String error) {
		synchronized (ui) {
			if (this.error != null)
				this.error = null;
			if (error != null)
				this.error = textf.render(error, new Color(255, 110, 100));
		}
	}

	private void progress(String p) {
		synchronized (ui) {
			if (progress != null)
				progress = null;
			if (p != null)
				progress = textf.render(p, java.awt.Color.WHITE);
		}
	}

	private void clear() {
		if (cur != null) {
			ui.destroy(cur);
			cur = null;
		}
		progress(null);
	}

	public void uimsg(String msg, Object... args) {
		synchronized (ui) {
			if (msg == "passwd") {
				clear();
				cur = new Pwbox((String) args[0], (Boolean) args[1]);
				mklogin();
			} else if (msg == "token") {
				clear();
				cur = new Tokenbox((String) args[0]);
				mklogin();
			} else if (msg == "error") {
				error((String) args[0]);
			} else if (msg == "prg") {
				error(null);
				clear();
				progress((String) args[0]);
			}
		}
	}

	public void draw(GOut g) {
		if (bg == null) return;			// (still being made, on another thread)
		sz = MainFrame.getInnerSize();
		Coord mid = MainFrame.getCenterPoint();
		Coord pic = mid.sub(bg.sz().div(2));
		// the bottom right of the picture, or of what of it is in the window
		Coord corner = new Coord(Math.min(pic.x + bg.sz().x, sz.x), pic.y + bg.sz().y).sub(MARGIN, MARGIN);
		layout(pic, corner);
		g.image(bg, pic);
		g.image(logo, mid.add(20, -85).sub(logo.sz().div(2)));   // (where Ender puts it)
		super.draw(g);
		if (error != null) {			// (above the Log In panel)
			int top = corner.y - ((cur != null) ? cur.sz.y : PWBOX_HEIGHT);
			boxed(g, error, new Coord(Math.max(MARGIN * 2, corner.x - 6 - error.sz().x), top - 7 - error.sz().y));
		}
		if (progress != null)
			boxed(g, progress, mid.add(20 - (progress.sz().x / 2), 50));
	}

	/** The panels' places: in the picture's corners, and inside of the window. */
	private void layout(Coord pic, Coord corner) {
		if (cur != null)
			cur.c = corner.sub(cur.sz);
		if (saved == null)
			return;
		if (pic.x < 0) {
			// the picture's left is cut off, so the window's left is over "Dodoe": top right instead
			saved.c = new Coord(sz.x - MARGIN - saved.sz.x, pic.y + MARGIN);
		} else {
			int x = pic.x + MARGIN, y = pic.y + MARGIN;
			if (x + saved.sz.x > AccountBar.HOME.x)		// (below the account portraits, where they start out)
				y = Math.max(y, AccountBar.HOME.y + AccountBar.size().y + MARGIN);
			saved.c = new Coord(x, y);
		}
	}

	/** A line of text on a dark box of its own, to be read over any picture. */
	private static void boxed(GOut g, Text t, Coord c) {
		Coord ul = c.sub(6, 3), bsz = t.sz().add(12, 6);
		g.chcolor(0, 0, 0, 200);
		g.frect(ul, bsz);
		g.chcolor(ChatPanel.BORDER);
		g.rect(ul, bsz.add(1, 1));
		g.chcolor();
		g.image(t.tex(), c);
	}

	public boolean type(char k, java.awt.event.KeyEvent ev) {
		if (k == 10) {
			submit();
			return (true);
		}
		return (super.type(k, ev));
	}
}
