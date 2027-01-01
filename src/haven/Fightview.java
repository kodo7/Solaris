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

public class Fightview extends Widget {
	static Tex bg = Resource.loadtex("gfx/hud/bosq");
	static int height = 5;
	static int ymarg = 5;
	static Coord avasz = new Coord(27, 27);
	static Coord cavac = new Coord(MainFrame.innerSize.width - 100, 10);
	static Coord cgivec = new Coord(MainFrame.innerSize.width - 135, 10);
	static Coord meterc = new Coord(MainFrame.centerPoint.x - 85, 10);
	LinkedList<Relation> lsrel = new LinkedList<Relation>();
	/** The enemies by the order they joined the fight (lsrel moves the current one to the front): Ctrl+Tab goes through them in this order (the user, 2026-12-26). */
	private final List<Integer> joined = new ArrayList<Integer>();
	public Relation current = null;
	public Indir<Resource> maneuver, current_attack, next_attack;
	public long next_attack_time = -1;
	public int off, def;
	private GiveButton curgive;
	private Avaview curava;
	private Widget comwdg, comwin;
	
	public boolean haveID(int id) {
		for (Relation rel : lsrel) {
			if (rel.ava.avagob == id) return true;
		}
		return false;
	}

	public class Relation {
		int gob_id;
		public int balance, intensity;
		public int offence, defence;
		public int initiative_points_self, initiative_points_other;
		public Avaview ava;
		GiveButton give;
		/** Its numbers' picture and the text it shows, made again only when they change (not every frame; the user, 2026-12-31). */
		private Tex stats;
		private String statsText;

		Tex stats(String str) {
			if (stats == null || !str.equals(statsText)) {
				if (stats != null) stats.dispose();
				stats = RichText.render(str, 0).tex();
				statsText = str;
			}
			return stats;
		}

		public Relation(int gobid) {
			this.gob_id = gobid;
			this.ava = new Avaview(Coord.z, Fightview.this, gobid, avasz);
			this.give = new GiveButton(Coord.z, Fightview.this, 0, new Coord(
					15, 15));
		}

		public Tex name() {
			Gob gob = ui.sess.glob.oc.getgob(gob_id);
			if (gob != null) {
				KinInfo k = gob.getattr(KinInfo.class);
				if (k != null) {
					return k.rendered();
				}
			}
			return null;
		}
		
		public Color color(){
			Gob gob = ui.sess.glob.oc.getgob(gob_id);
			if(gob != null){
				KinInfo k = gob.getattr(KinInfo.class);
				if(k != null){
					return BuddyWnd.gc[k.group];
				}
			}
			return Color.WHITE;
		}

		public void give(int state) {
			if (this == current)
				curgive.state = state;
			this.give.state = state;
		}

		public void show(boolean state) {
			ava.visible = state;
			give.visible = state;
		}

		public void remove() {
			ui.destroy(ava);
			ui.destroy(give);
			if (stats != null) { stats.dispose(); stats = null; }
		}
	}

	static {
		Widget.addtype("frv", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				return (new Fightview(new Coord(MainFrame.innerSize.width - 10,
						c.y), parent));
			}
		});
	}

	public Fightview(Coord c, Widget parent) {
		super(c.add(-bg.sz().x, 0), new Coord(bg.sz().x, (bg.sz().y + ymarg)
				* height), parent);
		SlenHud s = ui.slenhud;
		ui.fight = this;
		curgive = new GiveButton(cgivec, ui.root, 0) {
			public void wdgmsg(String name, Object... args) {
				if (name == "click")
					Fightview.this.wdgmsg("give", current.gob_id, args[0]);
			}
		};
		curava = new Avaview(cavac, ui.root, -1) {
			public void wdgmsg(String name, Object... args) {
				if (name == "click")
					Fightview.this.wdgmsg("click", current.gob_id, args[0]);
			}
		};
		comwdg = new ComMeter(meterc, ui.root, this);
		comwin = new ComWin((ui.chat instanceof Widget) ? (Widget) ui.chat : s, this);	// (a channel in the chat panel, as it was a tab in the old chat: ChatPanel, the user 2026-12-28)
	}

	public void destroy() {
		if (ui.fight == this) ui.fight = null;	// the fight is over: scripts must not see it any more (jYouAggroedId etc.)
		ui.destroy(curgive);
		ui.destroy(curava);
		ui.destroy(comwdg);
		ui.destroy(comwin);
		for (Relation rel : lsrel) if (rel.stats != null) { rel.stats.dispose(); rel.stats = null; }	// (their cached numbers)
		super.destroy();
	}

	public void draw(GOut g) {
		curava.c.x = MainFrame.innerSize.width - 100;
		curgive.c.x = MainFrame.innerSize.width - 135;
		comwdg.c.x = MainFrame.centerPoint.x - 85;
		c.x = MainFrame.innerSize.width - 10 - bg.sz().x;
		int y = 0;
		for (Relation rel : lsrel) {
			if (rel == current) {
				rel.show(false);
				continue;
			}
			Color col = rel.color();
		   	rel.ava.color = col;
		   	g.chcolor(col);
			g.image(bg, new Coord(0, y));
			rel.ava.c = new Coord(25, ((bg.sz().y - rel.ava.sz.y) / 2) + y);
			rel.give.c = new Coord(5, 4 + y);
			rel.show(true);
			Tex name = rel.name();
			if (name != null) {
				g.image(name, new Coord(65, y - 2));
			}
			String str = String
					.format("$img[gfx/hud/combat/bal]%d/%d $img[gfx/hud/combat/ip]%d/%d\n",
							rel.balance, rel.intensity, rel.initiative_points_self, rel.initiative_points_other);
			str += "$img[gfx/hud/combat/off]" + ((int) rel.offence / 100);
			str += " $img[gfx/hud/combat/def]" + ((int) rel.defence / 100);
			g.image(rel.stats(str), new Coord(65, y + 10));
			y += bg.sz().y + ymarg;
		}
		super.draw(g);
	}

	@SuppressWarnings("serial")
	public static class Notfound extends RuntimeException {
		public final int id;

		public Notfound(int id) {
			super("No relation for Gob ID " + id + " found");
			this.id = id;
		}
	}

	private Relation getrel(int gobid) {
		for (Relation rel : lsrel) {
			if (rel.gob_id == gobid)
				return (rel);
		}
		throw (new Notfound(gobid));
	}

	/** The enemy after the current one, in the order they joined (back to the first after the last), or -1 with fewer than two (Ctrl+Tab). */
	public int nextTarget() {
		return nextIn(joined, current == null ? -1 : current.gob_id);
	}

	/** The one after 'cur' in 'order', wrapping round (the first if 'cur' is not in it), or -1 with fewer than two. */
	static int nextIn(List<Integer> order, int cur) {
		if (order.size() < 2)
			return -1;
		int i = order.indexOf(cur);
		return order.get((i + 1) % order.size());
	}

	/** Ctrl+Tab (RootWidget): makes the next enemy the target, as clicking their portrait does. True if there was one to switch to. */
	public boolean cycleTarget() {
		int next = nextTarget();
		if (next < 0)
			return false;
		wdgmsg("click", next, 1);
		return true;
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender instanceof Avaview) {
			for (Relation rel : lsrel) {
				if (rel.ava == sender) {
					wdgmsg("click", rel.gob_id, args[0]);
				}
			}
			return;
		}
		if (sender instanceof GiveButton) {
			for (Relation rel : lsrel) {
				if (rel.give == sender)
					wdgmsg("give", rel.gob_id, args[0]);
			}
			return;
		}
		super.wdgmsg(sender, msg, args);
	}

	private Indir<Resource> n2r(int num) {
		if (num < 0)
			return (null);
		return (ui.sess.getres(num));
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "new") {
			if (lsrel.isEmpty())
				Alerts.ring(Alerts.COMBAT);
			Relation rel = new Relation((Integer) args[0]);
			rel.balance = (Integer) args[1];
			rel.intensity = (Integer) args[2];
			rel.give((Integer) args[3]);
			rel.initiative_points_self = (Integer) args[4];
			rel.initiative_points_other = (Integer) args[5];
			rel.offence = (Integer) args[6];
			rel.defence = (Integer) args[7];
			lsrel.addFirst(rel);
			joined.add(rel.gob_id);
			return;
		} else if (msg == "del") {
			Relation rel = getrel((Integer) args[0]);
			rel.remove();
			lsrel.remove(rel);
			joined.remove(Integer.valueOf(rel.gob_id));
			return;
		} else if (msg == "upd") {
			Relation rel = getrel((Integer) args[0]);
			rel.balance = (Integer) args[1];
			rel.intensity = (Integer) args[2];
			rel.give((Integer) args[3]);
			rel.initiative_points_self = (Integer) args[4];
			rel.initiative_points_other = (Integer) args[5];
			return;
		} else if (msg == "updod") {
			Relation rel = getrel((Integer) args[0]);
			rel.offence = (Integer) args[1];
			rel.defence = (Integer) args[2];
			return;
		} else if (msg == "cur") {
			try {
				Relation rel = getrel((Integer) args[0]);
				lsrel.remove(rel);
				lsrel.addFirst(rel);
				current = rel;
				curgive.state = rel.give.state;
				curava.avagob = rel.gob_id;
				curava.color = rel.color();
			} catch (Notfound e) {
				current = null;
			}
			return;
		} else if (msg == "atkc") {
			next_attack_time = System.currentTimeMillis() + (((Integer) args[0]) * 60);
			return;
		} else if (msg == "blk") {
			maneuver = n2r((Integer) args[0]);
			return;
		} else if (msg == "atk") {
			current_attack = n2r((Integer) args[0]);
			next_attack = n2r((Integer) args[1]);
			return;
		} else if (msg == "offdef") {
			off = (Integer) args[0];
			def = (Integer) args[1];
			return;
		}
		super.uimsg(msg, args);
	}
	
	public void printInfo(int cd) {
		return;
	}
}
