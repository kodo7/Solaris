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
import java.util.*;

public class Listbox extends Widget {
    public List<Option> opts;
    public int chosen;
	
    static {
	Widget.addtype("lb", new WidgetFactory() {
		public Widget create(Coord c, Widget parent, Object[] args) {
		    List<Option> opts = new LinkedList<Option>();
		    for(int i = 1; i < args.length; i += 2)
			opts.add(new Option((String)args[i], (String)args[i + 1]));
		    return(new Listbox(c, (Coord)args[0], parent, opts));
		}
	    });
    }

    public static class Option {
	public String name, disp;
	int y1, y2;
		
	public Option(String name, String disp) {
	    this.name = name;
	    this.disp = disp;
	}
    }
	
    /** The row under the mouse (panel windows only). */
    private int hover = -1;

    public void mousemove(Coord c) {
	hover = -1;
	if(c.isect(Coord.z, sz)) {
	    int i = 0;
	    for(Option o : opts) { if((c.y >= o.y1) && (c.y < o.y2)) { hover = i; break; } i++; }
	}
	super.mousemove(c);
    }

    public void uimsg(String msg, Object... args) {
	if(msg == "pick") {			// the server picked this one (the Developer Tools: kept, not the first)
	    int i = 0;
	    for(Option o : opts) { if(o.name.equals(args[0])) { chosen = i; break; } i++; }
	} else {
	    super.uimsg(msg, args);
	}
    }

    /** As the chat panel's list: a see-through dark ground, the picked row darker, the text light (Window.panel). */
    private void drawpanel(GOut g) {
	g.chcolor(ChatPanel.LISTBG);
	g.frect(Coord.z, sz);
	g.chcolor();
	int y = 0, i = 0;
	for(Option o : opts) {
	    Text t = Text.render(o.disp, (i == chosen) ? ChatPanel.GOLD : ChatPanel.TEXT);
	    o.y1 = y;
	    o.y2 = y + t.sz().y;
	    if(i == chosen || i == hover) {
		g.chcolor(i == chosen ? ChatPanel.SELBG : new Color(255, 255, 255, 18));
		g.frect(new Coord(0, y), new Coord(sz.x, t.sz().y));
		g.chcolor();
	    }
	    g.image(t.tex(), new Coord(3, y));
	    y = o.y2;
	    i++;
	}
	g.chcolor(ChatPanel.BORDER);
	g.rect(Coord.z, sz.add(1, 1));
	g.chcolor();
    }

    public void draw(GOut g) {
	if(Window.panel(this)) { drawpanel(g); return; }
	int y = 0, i = 0;
	for(Option o : opts) {
	    Color c;
	    if(i++ == chosen)
		c = new Color(255, 64, 64);	// the picked one: red
	    else
		c = Color.WHITE;		// the rest: white, like the other text
	    Text t = Text.render(o.disp, c);
	    o.y1 = y;
	    g.image(t.tex(), new Coord(0, y));
	    y += t.sz().y;
	    o.y2 = y;
	}
    }
	
    public Listbox(Coord c, Coord sz, Widget parent, List<Option> opts) {
	super(c, sz, parent);
	this.opts = opts;
	chosen = 0;
	setcanfocus(true);
    }
	
    static List<Option> makelist(Option[] opts) {
	List<Option> ol = new LinkedList<Option>();
	for(Option o : opts)
	    ol.add(o);
	return(ol);
    }
	
    public Listbox(Coord c, Coord sz, Widget parent, Option[] opts) {
	this(c, sz, parent, makelist(opts));
    }
	
    public void sendchosen() {
	wdgmsg("chose", opts.get(chosen).name);
    }
	
    public boolean mousedown(Coord c, int button) {
	parent.setfocus(this);
	int i = 0;
	for(Option o : opts) {
	    if((c.y >= o.y1) && (c.y <= o.y2))
		break;
	    i++;
	}
	if(i < opts.size()) {
	    chosen = i;
	    sendchosen();
	}
	return(true);
    }
	
    public boolean keydown(KeyEvent e) { 
	if((e.getKeyCode() == KeyEvent.VK_DOWN) && (chosen < opts.size() - 1)) {
	    chosen++;
	    sendchosen();
	} else if((e.getKeyCode() == KeyEvent.VK_UP) && (chosen > 0)) {
	    chosen--;
	    sendchosen();
	}
	return(true);
    }
}
