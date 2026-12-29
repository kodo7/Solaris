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

/** The Messages channel in the chat panel (ChatPanel): the server's notices and the client's own console lines, no typing. */
public class Logwindow extends HWindow {
    ChatLog log;
	
    static {
	Widget.addtype("slenlog", new WidgetFactory() {
		public Widget create(Coord c, Widget parent, Object[] args) {
		    String t = (String)args[0];
		    boolean cl = false;
		    if(args.length > 1)
			cl = (Integer)args[1] != 0;
		    return(new Logwindow(parent, t, cl));
		}
	    });
    }
	
    public Logwindow(Widget parent, String title, boolean closable) {
	super((UI.instance.chat instanceof Widget) ? (Widget) UI.instance.chat : parent, title, closable);	// (in the chat panel, wherever the server made it)
	log = new ChatLog(Coord.z, sz, this);
    }

    public void setsz(Coord s) {
	super.setsz(s);
	if(log != null)
	    log.sz = s;
    }

    /** A line of the client's own (the console): in the panel's text colour. */
    public void append(String line) {
	log.append(line, null);
    }

    public boolean mousewheel(Coord c, int amount) {
	return(log.mousewheel(c, amount));
    }
	
    public void uimsg(String name, Object... args) {
	if(name == "log") {
	    Color col = (args.length > 1 && args[1] instanceof Color) ? ChatHW.readable((Color)args[1]) : null;
	    log.append((String)args[0], col);
	    if(args.length > 2)
		makeurgent((Integer)args[2]);	// (the server marks a new message: the tab turns red until it is looked at)
	} else {
	    super.uimsg(name, args);
	}
    }
}
