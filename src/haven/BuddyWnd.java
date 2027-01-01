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
import java.awt.event.KeyEvent;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The Kin window: our own things on the left, the kin in the middle and, while one is selected, that one on the right. */
public class BuddyWnd extends Window {
	/** What there is once per account. */
	static class Mine {
		BuddyWnd instance;
	}

	public static BuddyWnd getInstance() {
		return Account.here().own(Mine.class).instance;
	}

	private static final int COL = 190, GAP = 10;		// the width of the left and middle column, and between columns
	private static final int LISTX = COL + GAP, KINX = LISTX + COL + GAP;
	private static final int HEIGHT = 449, ROW = 20;
	private static final Coord PORTRAIT = AvaRender.sz.add(Window.wbox.bisz()).add(Avaview.unborder.mul(2).inv());
	private static final long MENU_WAIT = 2000;		// ms for the actions of a right clicked kin to come
	private static final long EMPTY_WAIT = 500;		// ms after "i-clear" without "i-set" before the column closes

	private List<Buddy> buddies = new ArrayList<Buddy>();
	public Map<Integer, Buddy> idmap = new ConcurrentHashMap<Integer, Buddy>();	// scripts walk through it
	private BuddyList bl;
	private TextEntry search, charpass, opass;
	private Info info = new Info();
	private KinPanel panel = null;				// the right column, while a kin is selected
	private int dismissed = -1;					// closed by the player: its "i-set" does not open it again
	private long emptied;						// when the last "i-clear" came
	private boolean wasch = false, avach = false;
	private Coord slidFrom, slidTo;				// widening pushed the window from here to there
	private int menuFor = -1;					// the right clicked kin whose actions are on their way
	private Coord menuAt;
	private long menuAsked;
	private KinMenu menu = null;
	public static final Tex online = Resource.loadtex("gfx/hud/online");
	public static final Tex offline = Resource.loadtex("gfx/hud/offline");
	public static final Color[] gc = new Color[] { new Color(255, 255, 255),
			new Color(64, 255, 64), new Color(255, 64, 64),
			new Color(96, 160, 255), new Color(0, 255, 255),
			new Color(255, 255, 0), new Color(211, 64, 255),
			new Color(255, 128, 16), };
	private Comparator<Buddy> bcmp;
	private Comparator<Buddy> alphacmp = new Comparator<Buddy>() {
		private Collator c = Collator.getInstance();

		public int compare(Buddy a, Buddy b) {
			return (c.compare(a.name.text, b.name.text));
		}
	};
	private Comparator<Buddy> groupcmp = new Comparator<Buddy>() {
		public int compare(Buddy a, Buddy b) {
			if (a.group == b.group)
				return (alphacmp.compare(a, b));
			else
				return (a.group - b.group);
		}
	};
	private Comparator<Buddy> statuscmp = new Comparator<Buddy>() {
		public int compare(Buddy a, Buddy b) {
			if (a.online == b.online)
				return (alphacmp.compare(a, b));
			else
				return (b.online - a.online);
		}
	};

	static {
		Widget.addtype("buddy", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				return (new BuddyWnd(c, parent));
			}
		});
	}

	public class Buddy { //from private to public
		int id;
		public Text name;
		int online;
		int group;
		private Text normed;		// the name that plain was made from
		private String plain;
		private int rank;			// how well it fits the search

		/* The name as the search compares it. */
		private String plain() {
			if (normed != name) {
				normed = name;
				plain = ActionSearch.norm(name.text);
			}
			return (plain);
		}
	}

	/** What can be done with a kin, by the flags of "i-act", in the order offered. */
	private enum Act {
		CHAT(2, "Private chat", "chat"),
		INVITE(8, "Invite to party", "inv"),
		DESCRIBE(16, "Describe to...", "desc"),
		ENDKIN(4, "End kinship", "rm"),
		FORGET(1, "Forget", "rm"),
		EXILE(32, "Exile", "exile");

		final int flag;
		final String label, msg;

		Act(int flag, String label, String msg) {
			this.flag = flag;
			this.label = label;
			this.msg = msg;
		}

		static List<Act> of(int flags) {
			List<Act> ret = new ArrayList<Act>();
			for (Act a : values())
				if ((flags & a.flag) != 0)
					ret.add(a);
			return (ret);
		}
	}

	/** What the server has told about the selected kin. Each "i-clear" starts it afresh. */
	private static class Info {
		int id = -1, group;
		String name;
		AvaRender ava;
		Text atime;
		List<Act> acts;
	}

	public String[] allBuddies() {
		String[] s = new String[buddies.size()];
		for(int i = 0; i < buddies.size(); i++)
			s[i] = buddies.get(i).name.text;
		return s;
	}

	public static class GroupSelector extends Widget {
		public int group;

		public GroupSelector(Coord c, Widget parent, int group) {
			super(c, new Coord((gc.length * 20) + 20, 20), parent);
			this.group = group;
		}

		public void draw(GOut g) {
			for (int i = 0; i < gc.length; i++) {
				if (i == group) {
					g.chcolor();
					g.frect(new Coord(i * 20, 0), new Coord(19, 19));
				}
				g.chcolor(gc[i]);
				g.frect(new Coord(2 + (i * 20), 2), new Coord(15, 15));
			}
			g.chcolor();
		}

		public boolean mousedown(Coord c, int button) {
			if ((c.y >= 2) && (c.y < 17)) {
				int g = (c.x - 2) / 20;
				if ((g >= 0) && (g < gc.length) && (c.x >= 2 + (g * 20))
						&& (c.x < 17 + (g * 20))) {
					changed(g);
					return (true);
				}
			}
			return (super.mousedown(c, button));
		}

		protected void changed(int group) {
			this.group = group;
		}
	}

	/** Is the right column showing a kin? */
	private boolean selected() {
		return (panel != null) && (info.id >= 0);
	}

	public String dumpCurrentSelectedInfo() {
		synchronized (ui) {
			return (selected() && (info.ava != null)) ? info.ava.Dump() : "";
		}
	}

	public String dumpCurrentSelectedName() {
		synchronized (ui) {
			return selected() ? panel.name.text : "";
		}
	}

	public void setHSText(String text) {
		opass.settext(text);
	}

	public void forgetCur() {
		synchronized (ui) {
			if (selected())
				wdgmsg("rm", info.id);
		}
	}

	public boolean buddyInfoChanged() {
		if (wasch && avach) {
			wasch = false;
			avach = false;
			return true;
		}
		return false;
	}

	public boolean buddyInfoCleared() {
		return buddyInfoChanged();
	}

	/** The right column. "i-set" fills it, the rest is drawn or added as it comes. */
	private class KinPanel extends Widget {
		private int id;
		private TextEntry name;
		private GroupSelector grp;
		private final List<Button> buttons = new ArrayList<Button>();

		KinPanel() {
			super(new Coord(KINX, 0), new Coord(PORTRAIT.x, HEIGHT), BuddyWnd.this);
		}

		void fill() {
			empty();
			id = info.id;
			name = new TextEntry(new Coord(10, PORTRAIT.y + 5), new Coord(sz.x - 20, 20), this, info.name) {
				public void activate(String text) {
					BuddyWnd.this.wdgmsg("nick", id, text);
				}
			};
			grp = new GroupSelector(new Coord((sz.x - gc.length * 20) / 2, PORTRAIT.y + 30), this, info.group) {
				protected void changed(int group) {
					super.changed(group);
					BuddyWnd.this.wdgmsg("grp", id, group);
				}
			};
			buttons();
		}

		void empty() {
			if (name != null)
				ui.destroy(name);
			if (grp != null)
				ui.destroy(grp);
			name = null;
			grp = null;
			for (Button b : buttons)
				ui.destroy(b);
			buttons.clear();
		}

		void buttons() {
			for (Button b : buttons)
				ui.destroy(b);
			buttons.clear();
			if (info.acts == null)
				return;
			int y = PORTRAIT.y + 75;
			for (final Act act : info.acts) {
				buttons.add(new Button(new Coord(10, y), sz.x - 20, this, act.label) {
					public void click() {
						BuddyWnd.this.wdgmsg(act.msg, id);
					}
				});
				y += 23;
			}
		}

		public void draw(GOut g) {
			g.chcolor(Color.BLACK);
			g.frect(Coord.z, sz);
			g.chcolor();
			// the whole figure, as in the equipment window: a bigger Avaview would only magnify the face
			GOut figure = g.reclip(Window.wbox.tloff().add(Avaview.unborder.inv()), AvaRender.sz);
			figure.image(Config.customTheme ? Equipory.bg : Equipory.defaultBg, Coord.z);
			if (info.ava != null)
				figure.image(info.ava, Coord.z);
			Window.wbox.draw(g, Coord.z, PORTRAIT);
			super.draw(g);
			if (info.atime != null)
				g.aimage(info.atime.tex(), new Coord(sz.x / 2, PORTRAIT.y + 57), 0.5, 0);
		}
	}

	/** The actions of a right clicked kin, as a menu at the click. */
	private class KinMenu extends FlowerMenu {
		private final int id;
		private final List<Act> acts;
		private boolean done = false;

		KinMenu(Coord c, int id, List<Act> acts) {
			super(c, BuddyWnd.this.ui.root, labels(acts));
			this.id = id;
			this.acts = acts;
		}

		protected boolean gameMenu() {
			return false;
		}

		public void wdgmsg(Widget sender, String msg, Object... args) {
			if ((sender != this) || !msg.equals("cl"))
				return;
			int n = (Integer) args[0];
			done = true;
			if (n >= 0) {
				BuddyWnd.this.wdgmsg(acts.get(n).msg, id);
				uimsg("act", n);
			} else {
				uimsg("cancel");
			}
		}

		public void draw(GOut g) {
			if (!done && !ui.grabbingmouse(this)) {
				ui.destroy(this);		// another menu has the mouse, nothing could click this one
				return;
			}
			super.draw(g);
		}

		public void destroy() {
			if (menu == this)
				menu = null;
			super.destroy();
		}
	}

	private static String[] labels(List<Act> acts) {
		String[] ret = new String[acts.size()];
		for (int i = 0; i < ret.length; i++)
			ret[i] = acts.get(i).label;
		return (ret);
	}

	private class BuddyList extends Widget {
		private final Scrollbar sb;
		private final int rows;
		private String query = "";
		Buddy sel = null;

		public BuddyList(Coord c, Coord sz, Widget parent) {
			super(c, sz, parent);
			rows = sz.y / ROW;
			sb = new Scrollbar(new Coord(sz.x, 0), sz.y, this, 0, 0);
		}

		/** The kin who fit what is in the search box, the closest first; equals stay in the order they are sorted in. */
		private List<Buddy> found() {
			String typed = search.text.toLowerCase();
			String q = ActionSearch.norm(typed);
			String[] words = q.split(" ");
			List<Buddy> ret = new ArrayList<Buddy>();
			synchronized (buddies) {
				for (Buddy b : buddies) {
					// only punctuation, as some put before names: then just as written
					if (q.isEmpty())
						b.rank = b.name.text.toLowerCase().contains(typed) ? 0 : -1;
					else
						b.rank = ActionSearch.rank(b.plain(), b.plain(), q, words);
					if (b.rank >= 0)
						ret.add(b);
				}
			}
			Collections.sort(ret, new Comparator<Buddy>() {
				public int compare(Buddy a, Buddy b) {
					return (a.rank - b.rank);
				}
			});
			if (!typed.equals(query)) {
				query = typed;
				sb.val = 0;
			}
			sb.max = Math.max(0, ret.size() - rows);
			sb.val = Math.min(sb.val, sb.max);
			return (ret);
		}

		public void draw(GOut g) {
			g.chcolor(Color.BLACK);
			g.frect(Coord.z, sz);
			g.chcolor();
			List<Buddy> list = found();
			if (list.isEmpty())
				g.atext(buddies.isEmpty() ? "You are alone in the world" : "No kin by that name", sz.div(2), 0.5, 0.5);
			for (int i = 0; (i < rows) && (i + sb.val < list.size()); i++) {
				Buddy b = list.get(i + sb.val);
				if (b == sel) {
					g.chcolor(96, 96, 96, 255);
					g.frect(new Coord(0, i * ROW), new Coord(sz.x, ROW));
					g.chcolor();
				}
				if (b.online == 1)
					g.image(online, new Coord(0, i * ROW));
				else if (b.online == 0)
					g.image(offline, new Coord(0, i * ROW));
				g.chcolor(gc[b.group]);
				g.aimage(b.name.tex(), new Coord(25, i * ROW + ROW / 2), 0, 0.5);
				g.chcolor();
			}
			super.draw(g);
		}

		public boolean mousewheel(Coord c, int amount) {
			sb.ch(amount);
			return (true);
		}

		public void select(Buddy b) {
			sel = b;
			if (b != null)
				BuddyWnd.this.wdgmsg("ch", b.id);
		}

		public boolean mousedown(Coord c, int button) {
			if (super.mousedown(c, button))
				return (true);
			List<Buddy> list = found();
			int i = (c.y / ROW) + sb.val;
			Buddy b = (i < list.size()) ? list.get(i) : null;
			if (button == 1) {
				if ((b == null) || ((b == sel) && selected() && (info.id == b.id)))
					deselect();
				else
					select(b);
				return (true);
			}
			if ((button == 3) && (b != null)) {
				askMenu(b);
				return (true);
			}
			return (false);
		}
	}

	/* Nothing is sent: an "i-set" for this kin is ignored until it is asked for again. */
	private void deselect() {
		menuFor = -1;
		dismissed = (bl.sel != null) ? bl.sel.id : info.id;
		bl.sel = null;
		closePanel();
	}

	/* The actions only come with the answer to "ch", the menu waits for them. */
	private void askMenu(Buddy b) {
		menuFor = b.id;
		menuAt = ui.lcc;		// every later click or scroll gives ui another one
		menuAsked = System.currentTimeMillis();
		bl.select(b);
	}

	private void tryMenu() {
		if ((menuFor < 0) || (info.id != menuFor) || (info.acts == null))
			return;
		menuFor = -1;
		if (visible && (ui.lcc == menuAt) && (System.currentTimeMillis() - menuAsked < MENU_WAIT)
				&& ui.grabbingmouse(null) && ui.grabbing(null) && (ui.popupMenu == null) && !info.acts.isEmpty())
			menu = new KinMenu(menuAt, info.id, info.acts);
	}

	private void closeMenu() {
		menuFor = -1;
		if (menu != null)
			ui.destroy(menu);
	}

	private void openPanel() {
		if (panel != null)
			return;
		panel = new KinPanel();
		pack();
		int over = c.x + sz.x - MainFrame.getInnerSize().x;
		if (over > 0) {
			slidFrom = c;
			c = slidTo = new Coord(Math.max(0, c.x - over), c.y);
		}
	}

	private void closePanel() {
		if (panel == null)
			return;
		panel.empty();
		ui.destroy(panel);
		panel = null;
		pack();
		if ((slidTo != null) && c.equals(slidTo))	// not if it has been dragged since
			c = slidFrom;
		slidFrom = slidTo = null;
	}

	public BuddyWnd(Coord c, Widget parent) {
		super(c, new Coord(LISTX + COL, HEIGHT), parent, "Kin");
		Account.here().own(Mine.class).instance = this;

		Label mine = new Label(Coord.z, this, "My Info");
		mine.c = new Coord((COL - mine.sz.x) / 2, 0);
		int mex = (COL - Avaview.dasz.x - Window.wbox.bisz().x + 2 * Avaview.unborder.x) / 2;
		new Avaview(new Coord(mex, 16), this, -1) {
			public void draw(GOut g) {
				avagob = (ui.mapview == null) ? -1 : ui.mapview.playergob;	// the map comes after this window
				super.draw(g);
			}

			protected boolean showsOwn() {
				return true;
			}
		};
		new Label(new Coord(0, 110), this, "My hearth secret:");
		charpass = new TextEntry(new Coord(0, 125), new Coord(COL, 20), this,
				"") {
			public void activate(String text) {
				BuddyWnd.this.wdgmsg("pwd", text);
			}
		};
		new Button(new Coord(0, 150), 60, this, "Set") {
			public void click() {
				sendpwd(charpass.text);
			}
		};
		new Button(new Coord(65, 150), 60, this, "Clear") {
			public void click() {
				sendpwd("");
			}
		};
		new Button(new Coord(130, 150), 60, this, "Random") {
			public void click() {
				sendpwd(randpwd());
			}
		};
		new Label(new Coord(0, 185), this, "Add kin by hearth secret:");
		opass = new TextEntry(new Coord(0, 200), new Coord(COL, 20), this, "") {
			public void activate(String text) {
				BuddyWnd.this.wdgmsg("bypwd", text);
				settext("");
			}
		};
		new Button(new Coord(0, 225), COL, this, "Add kin") {
			public void click() {
				BuddyWnd.this.wdgmsg("bypwd", opass.text);
				opass.settext("");
			}
		};

		search = new TextEntry(new Coord(LISTX, 0), new Coord(COL, 20), this, "") {
			private final Tex hint = fnd.render("Search", Color.GRAY).tex();

			public void draw(GOut g) {
				super.draw(g);
				if (text.length() == 0)
					g.image(hint, new Coord(3, 2));
			}
		};
		bl = new BuddyList(new Coord(LISTX, 25), new Coord(COL, 20 * ROW), this);
		new Button(new Coord(LISTX, HEIGHT - 19), 60, this, "Status") {
			public void click() {
				setcmp(statuscmp);
			}
		};
		new Button(new Coord(LISTX + 65, HEIGHT - 19), 60, this, "Group") {
			public void click() {
				setcmp(groupcmp);
			}
		};
		new Button(new Coord(LISTX + 130, HEIGHT - 19), 60, this, "Name") {
			public void click() {
				setcmp(alphacmp);
			}
		};
		String sort = Utils.getpref("buddysort", "");
		if (sort.equals("")) {
			bcmp = statuscmp;
		} else {
			if (sort.equals("alpha"))
				bcmp = alphacmp;
			if (sort.equals("group"))
				bcmp = groupcmp;
			if (sort.equals("status"))
				bcmp = statuscmp;
		}
		setfocus(search);
		pack();
		visible = false;
	}

	private String randpwd() {
		String charset = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
		StringBuilder buf = new StringBuilder();
		for (int i = 0; i < 8; i++)
			buf.append(charset.charAt((int) (Math.random() * charset.length())));
		return (buf.toString());
	}

	public void sendpwd(String pass) {
		wdgmsg("pwd", pass);
		charpass.settext(pass);
	}

	private void setcmp(Comparator<Buddy> cmp) {
		bcmp = cmp;
		String val = "";
		if (cmp == alphacmp)
			val = "alpha";
		if (cmp == groupcmp)
			val = "group";
		if (cmp == statuscmp)
			val = "status";
		Utils.setpref("buddysort", val);
		synchronized (buddies) {
			Collections.sort(buddies, bcmp);
		}
	}

	public void update(long dt) {
		if ((panel != null) && (info.id < 0) && (System.currentTimeMillis() - emptied > EMPTY_WAIT))
			closePanel();
		super.update(dt);
	}

	/* Hidden it takes no keys, they would go into its text fields unseen. */
	public boolean type(char key, KeyEvent ev) {
		return (visible && super.type(key, ev));
	}

	public boolean keydown(KeyEvent ev) {
		return (visible && super.keydown(ev));
	}

	public void hide() {
		closeMenu();
		super.hide();
	}

	public void destroy() {
		closeMenu();
		super.destroy();
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == cbtn) {
			hide();
			return;
		}
		if ((sender == this) && msg.equals("ch"))
			dismissed = -1;		// asked for again, here or by a script
		super.wdgmsg(sender, msg, args);
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "add") {
			Buddy b = new Buddy();
			b.id = (Integer) args[0];
			b.name = Text.render(((String) args[1]));
			b.online = (Integer) args[2];
			b.group = (Integer) args[3];
			synchronized (buddies) {
				buddies.add(b);
				idmap.put(b.id, b);
				Collections.sort(buddies, bcmp);
			}
		} else if (msg == "rm") {
			int id = (Integer) args[0];
			synchronized (ui) {
				synchronized (buddies) {
					Buddy b = idmap.remove(id);
					if (b != null) {
						buddies.remove(b);
						if (bl.sel == b)
							bl.sel = null;
					}
				}
				if (menuFor == id)
					menuFor = -1;
				if ((menu != null) && (menu.id == id))
					closeMenu();
				if (info.id == id) {
					info = new Info();
					closePanel();
				}
			}
		} else if (msg == "chst") {
			int id = (Integer) args[0];
			int online = (Integer) args[1];
			synchronized (buddies) {
				Buddy b = idmap.get(id);
				if (b != null) {
					b.online = online;
					String str = b.name.text + " is "
							+ ((online > 0) ? "online" : "offline") + " now";
					ui.cons.out.println(str);
					if(Config.onlineNotifier) ui.slenhud.error(str, gc[b.group]);
				}
			}
		} else if (msg == "chnm") {
			int id = (Integer) args[0];
			String name = (String) args[1];
			synchronized (buddies) {
				Buddy b = idmap.get(id);
				if (b != null)
					b.name = Text.render(name);
			}
			synchronized (ui) {
				if (selected() && (info.id == id))
					panel.name.settext(info.name = name);
			}
		} else if (msg == "chgrp") {
			int id = (Integer) args[0];
			int group = (Integer) args[1];
			synchronized (buddies) {
				Buddy b = idmap.get(id);
				if (b != null)
					b.group = group;
			}
			synchronized (ui) {
				if (selected() && (info.id == id))
					panel.grp.group = info.group = group;
			}
		} else if (msg == "sel") {
			int id = (Integer) args[0];
			synchronized (ui) {
				bl.select(idmap.get(id));
			}
		} else if (msg == "pwd") {
			charpass.settext((String) args[0]);
		} else if (msg.startsWith("i-")) {
			synchronized (ui) {
				kinmsg(msg, args);
			}
		} else {
			super.uimsg(msg, args);
		}
	}

	/* About the selected kin: "i-clear", then the rest, in which "i-set" says who it is. */
	private void kinmsg(String msg, Object... args) {
		if (msg == "i-clear") {
			info = new Info();
			emptied = System.currentTimeMillis();
			if (panel != null)
				panel.empty();		// the column stays for a moment, or the window would flicker
		} else if (msg == "i-set") {
			wasch = true;
			info.id = (Integer) args[0];
			info.name = (String) args[1];
			info.group = (Integer) args[2];
			if (info.id == dismissed) {
				closePanel();
			} else {
				openPanel();
				panel.fill();
				bl.sel = idmap.get(info.id);
			}
		} else if (msg == "i-ava") {
			avach = true;
			List<Indir<Resource>> rl = new LinkedList<Indir<Resource>>();
			for (Object o : args)
				rl.add(ui.sess.getres((Integer) o));
			info.ava = rl.isEmpty() ? null : new AvaRender(rl);
		} else if (msg == "i-atime") {
			info.atime = lastSeen((Integer) args[0]);
		} else if (msg == "i-act") {
			info.acts = Act.of((Integer) args[0]);
			if (selected())
				panel.buttons();
		}
		tryMenu();
	}

	private static Text lastSeen(int atime) {
		int am;
		String unit;
		if (atime > (604800 * 2)) {
			am = atime / 604800;
			unit = "week";
		} else if (atime > 86400) {
			am = atime / 86400;
			unit = "day";
		} else if (atime > 3600) {
			am = atime / 3600;
			unit = "hour";
		} else if (atime > 60) {
			am = atime / 60;
			unit = "minute";
		} else {
			am = atime;
			unit = "second";
		}
		return (Text.render("Last seen: " + am + " " + unit
				+ ((am > 1) ? "s" : "") + " ago"));
	}
}
