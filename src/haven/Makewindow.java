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
import java.awt.Color;
import java.awt.Font;

/**
 * The Crafting window: its own window that can be dragged anywhere and closed with its X, opening
 * where it was last left (Window's stored positions; the first time, in the middle of the screen),
 * not a tab in the chat area as in the original game (the user, 2026-12-28; as Hafen). The server
 * still makes it inside the chat area: it is put on the screen itself here.
 */
public class Makewindow extends Window {
	public boolean is_ready = false;
	public String craft_name = "";
	List<Item> inputItems;
	List<Item> outputItems;
	Widget obtn, allbtn;
	/** The cap lines under the inputs (the server's "caps": softcap, hardcap). */
	Label softLabel, hardLabel;
	List<Widget> inputs;
	List<Widget> outputs;
	static Coord boff = new Coord(7, 9);
	public static final Text.Foundry nmf = new Text.Foundry(new Font("Serif",
			Font.PLAIN, 20));

	static {
		Widget.addtype("make", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				return (new Makewindow(parent.ui.root, (String) args[0]));
			}
		});
	}

	static final int TOP = 4;		// (a small gap above the inputs; the history row there is gone: the user, 2026-12-28)
	/** Its inside: the inputs, the cap lines, the result and the buttons, close together (as Hurricane's). */
	static final Coord SIZE = new Coord(430, TOP + 98);
	/** The rows: the inputs, the cap lines, the result (Hurricane's Makewindow: 0, 38 and 65). */
	static final int INPUTS = TOP, CAPS = TOP + 40, RESULT = TOP + 65;

	public Makewindow(Widget parent, String rcpnm) {
		super(parent.sz.div(2).add(SIZE.div(2).inv()), SIZE, parent, "Crafting");
		ui.make_window = this;
		Label nm = new Label(new Coord(10, INPUTS + 4), this, rcpnm, nmf);
		craft_name = rcpnm;
		nm.c = new Coord(SIZE.x - 10 - nm.sz.x, INPUTS + 4);
		Label iLabel = new Label(new Coord(10, INPUTS + 9), this, "Input:");
		softLabel = new Label(new Coord(10, CAPS), this, "");
		hardLabel = new Label(new Coord(220, CAPS), this, "");
		Label rLabel = new Label(new Coord(10, RESULT + 9), this, "Result:");
		obtn = new Button(new Coord(290, RESULT + 6), 60, this, "Craft");
		allbtn = new Button(new Coord(360, RESULT + 6), 60, this, "Craft All");
	}

	/** Closes it, as its X does (scripts: jsbot). */
	public void closeMe() { wdgmsg("close"); }

	@Override
	public void unlink(){
		super.unlink();
		if (UI.instance.make_window == this) UI.instance.make_window = null;   // (another recipe's window may already be the new one)
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "caps") {			// the server's cap lines: softcap, hardcap ("" for none)
			softLabel.settext((String) args[0]);
			hardLabel.settext(args.length > 1 ? (String) args[1] : "");
			return;
		}
		if (msg == "pop") {
			synchronized (this) {
				is_ready = true;
				final int xoff = 50;		// (Hurricane: 45; ours leaves room for "Result:")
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
		if (ch == '\n') {
			wdgmsg("make", ui.modctrl ? 1 : 0);
			return (true);
		}
		return (super.globtype(ch, ev));
	}
}
