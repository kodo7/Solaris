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

import haven.CharWnd.Study;

import java.util.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.InputEvent;

import union.JSBotUtils;

public class UI {
	
	final Account account;
	public RootWidget root;
	public SlenHud slenhud;
	public MenuGrid menugrid;
	public Speedget speedget;
	public Study wnd_study;
	public MapView mapview;
	public MinimapPanel minimappanel;
	public MiniMap minimap = null;
	public FlowerMenu popupMenu = null;
	public Equipory equip;
	final Hands hands;
	final FirstOption firstOption;
	final AutoStore autoStore;
	final AutoFill autoFill;
	final StartChoice startChoice;
	public Makewindow make_window;
	CraftWindow craftwnd;
	/** The recipe last asked for, until the server's crafting widget comes. */
	Resource craftRecipe;
	public CharWnd wnd_char;
	public Fightview fight;
	
	private Widget keygrab, mousegrab;
	public Map<Integer, Widget> widgets = new TreeMap<Integer, Widget>();
	public Map<Widget, Integer> rwidgets = new HashMap<Widget, Integer>();
	private Receiver rcvr;
	public Coord mc = new Coord(0, 0), lcc = Coord.z; // There was an epic bug with uninitialized "mc"
	public Session sess;
	public IHWindowParent chat;
	
	public MapView mainview;
	/** Loontick's helper library, used by his pathfinder (addons.PathWalker). */
	public addons.HavenUtil m_util;
	
	public boolean modshift, modctrl, modmeta, modsuper;
	long lastevent = System.currentTimeMillis();
	public Widget mouseon;
	/** The item whose tooltip is on the screen, or null. */
	public Item hoverItem;
	public FSMan fsm;
	public Console cons = new WidgetConsole();
	private Collection<AfterDraw> afterdraws = null;

	public interface Receiver {
		public void rcvmsg(int widget, String msg, Object... args);
	}

	public interface AfterDraw {
		public void draw(GOut g);
	}

	private class WidgetConsole extends Console {
		{
			setcmd("q", new Command() {
				public void run(Console cons, String[] args) {
					HackThread.tg().interrupt();
				}
			});
			setcmd("lo", new Command() {
				public void run(Console cons, String[] args) {
					sess.close();
				}
			});
			setcmd("fs", new Command() {
				public void run(Console cons, String[] args) {
					if ((args.length >= 2) && (fsm != null)) {
						if (Utils.atoi(args[1]) != 0)
							fsm.setfs();
						else
							fsm.setwnd();
					}
				}
			});
		}

		private void findcmds(Map<String, Command> map, Widget wdg) {
			if (wdg instanceof Directory) {
				Map<String, Command> cmds = ((Directory) wdg).findcmds();
				synchronized (cmds) {
					map.putAll(cmds);
				}
			}
			for (Widget ch = wdg.child; ch != null; ch = ch.next)
				findcmds(map, ch);
		}

		public Map<String, Command> findcmds() {
			Map<String, Command> ret = super.findcmds();
			findcmds(ret, root);
			return (ret);
		}
	}

	@SuppressWarnings("serial")
	public static class UIException extends RuntimeException {
		public String mname;
		public Object[] args;

		public UIException(String message, String mname, Object... args) {
			super(message);
			this.mname = mname;
			this.args = args;
		}
	}

	public UI(Coord sz, Session sess) {
		account = Account.here();
		account.ui = this;
		hands = new Hands(this);
		firstOption = new FirstOption(this);
		autoStore = new AutoStore(this);
		autoFill = new AutoFill(this);
		startChoice = new StartChoice(this);
		root = new RootWidget(this, sz);
		widgets.put(0, root);
		rwidgets.put(root, 0);
		this.sess = sess;
		m_util = new addons.HavenUtil(this);
	}

	/** The one of the account this thread works for. (Scripts write UI.instance for it.) */
	public static UI getInstance() {
		return Account.here().ui;
	}

	public void setreceiver(Receiver rcvr) {
		this.rcvr = rcvr;
	}

	public void bind(Widget w, int id) {
		widgets.put(id, w);
		rwidgets.put(w, id);
	}

	public void drawafter(AfterDraw ad) {
		synchronized (afterdraws) {
			afterdraws.add(ad);
		}
	}

	public void draw(GOut g) {
		afterdraws = new LinkedList<AfterDraw>();
		root.draw(g);
		synchronized (afterdraws) {
			for (AfterDraw ad : afterdraws) {
				ad.draw(g);
			}
		}
		afterdraws = null;
	}

	public void newwidget(int id, String type, Coord c, int parent,
			Object... args) throws InterruptedException {
		WidgetFactory f;
		if (type.indexOf('/') >= 0) {
			int ver = -1, p;
			if ((p = type.indexOf(':')) > 0) {
				ver = Integer.parseInt(type.substring(p + 1));
				type = type.substring(0, p);
			}
			Resource res = Resource.load(type, ver);
			res.loadwaitint();
			f = res.layer(Resource.CodeEntry.class).get(WidgetFactory.class);
			if(type.contains("ui/barterbox")) f = Widget.gettype(type); // Loontick's own row (Shopbox): jBarterTransfer reads it
			else if(type.equals("ui/aim")) f = Widget.gettype(type); // ours can be moved (Aimbar)
		} else {
			f = Widget.gettype(type);
		}
		synchronized (this) {
			Widget pwdg = widgets.get(parent);
			if (pwdg == null)
				throw (new UIException("Null parent widget " + parent + " for "
						+ id, type, args));
			
			Widget wdg = f.create(c, pwdg, args);
			
			JSBotUtils.OnWidgetRecieve(wdg, id, type);
			bind(wdg, id);
			wdg.binded();
			autoStore.added(wdg);
			autoFill.added(wdg);
			if (wdg instanceof MapView) {
				mainview = mapview = (MapView) wdg;
			} 
		}
	}

	public void grabmouse(Widget wdg) {
		mousegrab = wdg;
	}

	public boolean grabbingmouse(Widget wdg) {
		return mousegrab == wdg;
	}

	public void grabkeys(Widget wdg) {
		keygrab = wdg;
	}

	public boolean grabbing(Widget wdg) {
		return keygrab == wdg;
	}

	private void removeid(Widget wdg) {
		if (rwidgets.containsKey(wdg)) {
			int id = rwidgets.get(wdg);
			widgets.remove(id);
			rwidgets.remove(wdg);
		}
		for (Widget child = wdg.child; child != null; child = child.next)
			removeid(child);
	}

	public void destroy(Widget wdg) {
		if (wdg instanceof MapView)
			((MapView) wdg).unhold();		// an item on the cursor gets the mouse back
		if ((mousegrab != null) && mousegrab.hasparent(wdg))
			mousegrab = null;
		if ((keygrab != null) && keygrab.hasparent(wdg))
			keygrab = null;
		wdg.destroy();
		wdg.unlink();
		removeid(wdg);
	}
	
	public Widget getWidget(int id) {
		synchronized (this) {
			if (widgets.containsKey(id)) {
				return widgets.get(id);
			}
		}
		return null;
	}
	
	public int getId(Widget wdg) {
		synchronized (this) {
			if (rwidgets.containsKey(wdg)) {
				return rwidgets.get(wdg);
			}
		}
		return -1;
	}

	public void destroy(int id) {
		synchronized (this) {
			if (widgets.containsKey(id)) {
				Widget wdg = widgets.get(id);
				JSBotUtils.OnWidgetRemove(wdg, id);
				destroy(wdg);
			}
		}
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		int id;
		synchronized (this) {
			if (!rwidgets.containsKey(sender)) return;
			if (sender == root && msg.equals("gk") && args.length > 0 && Integer.valueOf(9).equals(args[0]) && HiddenBag.show(this)) return;
			if (sender == root && msg.equals("gk") && args.length > 0 && Integer.valueOf(5).equals(args[0]) && hands.show()) return;
			id = rwidgets.get(sender);
		}
		if (msg.equals("act") && args.length == 2 && "theTrav".equals(args[0]) && "hearth".equals(args[1]) && mainview != null) {
			Gob me = sess == null ? null : sess.glob.oc.getgob(mainview.playergob);
			if (me != null) Account.here().travels(me.getr());
		}
		if (msg.equals("act") && mainview != null)
			mainview.overrule();		// e.g. travel to the hearth fire, which walking on would break off
		CraftWindow.sending(this, sender, msg, args);
		FepLog.sending(sender, msg, args);
		autoStore.sending(sender, msg);
		autoFill.sending(sender, msg, args);
		if (rcvr != null)
			rcvr.rcvmsg(id, msg, args);
	}

	public void uimsg(int id, String msg, Object... args) {
		Widget wdg;
		synchronized (this) {
			wdg = widgets.get(id);
		}
		if (wdg != null) {
			wdg.uimsg(msg.intern(), args);
			JSBotUtils.OnWidgetUpdate(wdg, id, msg.intern(), args);
		}
		else
			throw (new UIException("Uimsg to non-existent widget " + id, msg,
					args));
	}

	private void setmods(InputEvent ev) {
		int mod = ev.getModifiersEx();
		modshift = (mod & InputEvent.SHIFT_DOWN_MASK) != 0;
		modctrl = (mod & InputEvent.CTRL_DOWN_MASK) != 0;
		modmeta = (mod & (InputEvent.ALT_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK)) != 0;
	}

	private boolean swallow = false;
	/** The key-pressed that a text field has; its character may still be for a shortcut. */
	private KeyEvent typingPress = null;

	/** The character that belongs to the key being pressed is for nobody else. */
	public void swallow() {
		swallow = true;
	}

	public void type(KeyEvent ev) {
		setmods(ev);
		if (swallow)				// the character that belongs to that key
			return;
		if (keygrab == null) {
			if (!root.type(ev.getKeyChar(), ev)
					&& (typingPress == null || KeyBinding.press(this, typingPress, true) == null))
				root.globtype(ev.getKeyChar(), ev);
		} else {
			keygrab.type(ev.getKeyChar(), ev);
		}
	}

	public void keydown(KeyEvent ev) {
		setmods(ev);
		typingPress = null;
		swallow = keygrab == null && KeyBinding.first(this, ev) != null;
		if (swallow)
			return;
		if (keygrab == null && ev.getKeyCode() == KeyEvent.VK_ESCAPE && (minimappanel != null && minimappanel.mm != null && minimappanel.mm.mark(false) || Errand.halt())) {
			swallow = true;			// stopped walking or picking up; closes nothing
			return;
		}
		if (keygrab == null) {
			if (!root.keydown(ev)) {
				KeyBinding bound = KeyBinding.press(this, ev);	// first, so that a changed key wins over the built in ones
				if (bound != null) {
					swallow = bound.swallows();
				} else if (menugrid != null && KeyBinding.get("drink").isDefault() && Drink.isKey(ev)) {
					swallow = true;			// the key left of 1 on other layouts
					Drink.drink(this);
				} else {
					root.globtype((char) 0, ev);
				}
			} else {
				typingPress = ev;
			}
		} else {
			keygrab.keydown(ev);
		}
	}

	public void keyup(KeyEvent ev) {
		setmods(ev);
		PickNearest.release(ev);
		hands.release(ev);
		if (keygrab == null)
			root.keyup(ev);
		else
			keygrab.keyup(ev);
	}

	private Coord wdgxlate(Coord c, Widget wdg) {
		return (c.add(wdg.c.inv()).add(wdg.parent.rootpos().inv()));
	}

	public boolean dropthing(Widget w, Coord c, Object thing) {
		if (w instanceof DropTarget) {
			if (((DropTarget) w).dropthing(c, thing))
				return (true);
		}
		for (Widget wdg = w.lchild; wdg != null; wdg = wdg.prev) {
			if (!wdg.visible)
				continue;
			Coord cc = w.xlate(wdg.c, true);
			if (c.isect(cc, wdg.sz)) {
				if (dropthing(wdg, c.add(cc.inv()), thing))
					return (true);
			}
		}
		return (false);
	}

	long last_newwidget_time = 0;

	public void update(long dt) {
		if (mapview == null)
			last_newwidget_time = System.currentTimeMillis();
		root.update(dt);
		hands.tick();
		firstOption.tick();
		autoStore.tick();
		autoFill.tick();
		startChoice.tick();
	}

	public void mousedown(MouseEvent ev, Coord c, int button) {
		setmods(ev);
		lcc = mc = c;
		if (keygrab instanceof ConsoleHost)
			((ConsoleHost) keygrab).deselect();
		if (mousegrab == null)
			root.mousedown(c, button);
		else
			mousegrab.mousedown(wdgxlate(c, mousegrab), button);
	}

	public void mouseup(MouseEvent ev, Coord c, int button) {
		setmods(ev);
		mc = c;
		if (mousegrab == null)
			root.mouseup(c, button);
		else
			mousegrab.mouseup(wdgxlate(c, mousegrab), button);
	}

	public void mousemove(MouseEvent ev, Coord c) {
		setmods(ev);
		mc = c;
		if (mousegrab == null)
			root.mousemove(c);
		else
			mousegrab.mousemove(wdgxlate(c, mousegrab));
	}

	public void mousewheel(MouseEvent ev, Coord c, int amount) {
		setmods(ev);
		lcc = mc = c;
		if (mousegrab == null)
			root.mousewheel(c, amount);
		else
			mousegrab.mousewheel(wdgxlate(c, mousegrab), amount);
	}

	/** The wheel move over a container: turned around while Shift is held, if "Reverse Shift + Scroll" is on. */
	public int xferwheel(int amount) {
		return ((Config.reverseShiftScroll && modshift) ? -amount : amount);
	}

	public int modflags() {
		return ((modshift ? 1 : 0) | (modctrl ? 2 : 0) | (modmeta ? 4 : 0) | (modsuper ? 8
				: 0));
	}
}
