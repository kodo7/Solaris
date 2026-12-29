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

import java.util.*;
import java.awt.Font;

/** The server's crafting widget. It lives in the CraftWindow, not under the parent the server names. */
public class Makewindow extends Widget {
	public volatile boolean is_ready = false;
	public String craft_name = "";
	List<Item> inputItems;
	List<Item> outputItems;
	Widget obtn, allbtn;
	/** The server's softcap and hardcap lines for this recipe ("" for none), or null if it has not sent them. */
	private volatile String[] caps;
	static final int INPUTS = 10, RESULT = 65;	// the rows of item squares
	List<Widget> inputs;
	List<Widget> outputs;
	boolean dead = false;
	/** Set by the window: what caps this recipe, or null if that is not known. */
	Softcaps.Cap softcap;
	static Coord boff = new Coord(7, 9);
	public static final Text.Foundry nmf = new Text.Foundry(new Font("Serif",
			Font.PLAIN, 20));

	static {
		Widget.addtype("make", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				return (new Makewindow(CraftWindow.of(parent.ui), (String) args[0]));
			}
		});
	}

	public Makewindow(CraftWindow parent, String rcpnm) {
		super(new Coord(0, CraftWindow.TABS_H), new Coord(CraftWindow.CONTENT), parent);
		ui.make_window = this;
		Label nm = new Label(new Coord(10, 10), this, rcpnm, nmf);
		craft_name = rcpnm;
		nm.c = new Coord(sz.x - 10 - nm.sz.x, 10);
		new Label(new Coord(10, 18), this, "Input:");
		new Label(new Coord(10, 73), this, "Result:");
		obtn = new Button(new Coord(290, 71), 60, this, "Craft");
		allbtn = new Button(new Coord(360, 71), 60, this, "Craft All");
		new CapLine();
		parent.added(this);
	}

	/** Between the ingredients and the results: the server's cap lines, else the wiki's softcap at the character's present stats. */
	private class CapLine extends Widget {
		private String said, saidHard;
		private Text text, hard;

		CapLine() {
			super(new Coord(10, 46), new Coord(410, 16), Makewindow.this);
		}

		@Override
		public void draw(GOut g) {
			String[] server = caps;
			String now = (server != null) ? server[0] : Softcaps.line(softcap, ui.sess.glob.cattr);
			if (!now.equals(said)) {
				said = now;
				text = Text.render(now);
			}
			g.image(text.tex(), Coord.z);
			if (server != null && !server[1].isEmpty()) {
				if (!server[1].equals(saidHard)) {
					saidHard = server[1];
					hard = Text.render(saidHard);
				}
				g.image(hard.tex(), new Coord(210, 0));
			}
		}

		@Override
		public Object tooltip(Coord c, boolean again) {
			return (caps == null && text != null && c.x < text.sz().x) ? Softcaps.explain(softcap) : null;
		}
	}

	@Override
	public void destroy() {
		super.destroy();
		dead = true;
		if (ui.make_window == this)		// not if the next one is here already
			ui.make_window = null;
		((CraftWindow) parent).removed(this);
	}

	public void closeMe() {
		wdgmsg("close");
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "caps") {			// the server's cap lines: softcap, hardcap ("" for none)
			caps = new String[] { (String) args[0], args.length > 1 ? (String) args[1] : "" };
			return;
		}
		if (msg == "pop") {
			synchronized (this) {
				final int xoff = 50;
				if (inputs != null) {
					for (Widget w : inputs)
						w.unlink();
					for (Widget w : outputs)
						w.unlink();
				}
				inputs = new LinkedList<Widget>();
				outputs = new LinkedList<Widget>();
				inputItems = new LinkedList<Item>();
				outputItems = new LinkedList<Item>();
				int i;
				Coord c = new Coord(xoff, INPUTS);
				for (i = 0; (Integer) args[i] >= 0; i += 2) {
					Widget box = new Inventory(c, new Coord(1, 1), this);
					inputs.add(box);
					c = c.add(new Coord(31, 0));
					inputItems.add(new Item(Coord.z, (Integer) args[i], -1, box, null,
							(Integer) args[i + 1]));
				}
				c = new Coord(xoff, RESULT);
				for (i++; (i < args.length) && ((Integer) args[i] >= 0); i += 2) {
					Widget box = new Inventory(c, new Coord(1, 1), this);
					outputs.add(box);
					c = c.add(new Coord(31, 0));
					outputItems.add(new Item(Coord.z, (Integer) args[i], -1, box, null,
							(Integer) args[i + 1]));
				}
				is_ready = true;
			}
		}
	}

	/** The recipe's input items (Loontick: the script command jGetCraftInput). */
	public synchronized List<Item> getInputItems() {
		if (inputItems != null) {
			return new LinkedList<Item>(inputItems);
		}

		return null;
	}

	/** The recipe's output items (Loontick: jGetCraftOutput). */
	public synchronized List<Item> getOutputItems() {
		if (outputItems != null) {
			return new LinkedList<Item>(outputItems);
		}

		return null;
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == obtn) {
			if (msg == "activate") {
				wdgmsg("make", 0);
			}
			return;
		}
		if (sender == allbtn) {
			if (msg == "activate") {
				wdgmsg("make", 1);
			}
			return;
		}
		if (sender instanceof Item)
			return;
		if (sender instanceof Inventory)
			return;
		super.wdgmsg(sender, msg, args);
	}

	public boolean globtype(char ch, java.awt.event.KeyEvent ev) {
		if (ch == '\n' && ui.make_window == this) {
			wdgmsg("make", ui.modctrl ? 1 : 0);
			return (true);
		}
		return (super.globtype(ch, ev));
	}
}
