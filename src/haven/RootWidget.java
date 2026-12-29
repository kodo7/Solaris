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

import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;

import javax.media.opengl.GLException;

import com.sun.opengl.util.Screenshot;

public class RootWidget extends ConsoleHost {
	public static Resource defcurs = Resource.load("gfx/hud/curs/arw");
	Logout logout = null;
	Profile gprof;
	boolean afk = false;
	public static boolean screenshot = false;
	public static boolean names_ready = false;

	public RootWidget(UI ui, Coord sz) {
		super(ui, new Coord(0, 0), sz);
		setfocusctl(true);
		cursor = defcurs;
	}

	public boolean globtype(char key, KeyEvent ev) {
		if (!super.globtype(key, ev)) {
			if (Config.profile && (key == '`')) {
				new Profwnd(ui.slenhud, ui.mapview.prof, "MV prof");
			} else if (Config.profile && (key == '~')) {
				new Profwnd(ui.slenhud, gprof, "Glob prof");
			} else if (Config.profile && (key == '!')) {
				new Profwnd(ui.slenhud, ui.mapview.mask.prof, "ILM prof");
			} else if (key == ':' && KeyBinding.get("console").isDefault()) {
				entercmd();
			} else if (key != 0 && !KeyBinding.replaced(key)) {
				wdgmsg("gk", (int) key);
			}
		}
		return (true);
	}

	/** The server's messages to the whole screen: "rain", 1 raining or 0 not (the server's weather: Rain; the user, 2026-12-29). */
	public void uimsg(String msg, Object... args) {
		if (msg == "rain" || "rain".equals(msg)) {
			Rain.server = (args.length > 0) && (args[0] instanceof Integer) && ((Integer) args[0]) != 0;
		} else {
			super.uimsg(msg, args);
		}
	}

	public void draw(GOut g) {
		boolean screenshot = RootWidget.screenshot && !Account.hidden();
		if (screenshot && Config.sshot_noui) {
			visible = false;
		}
		super.draw(g);
		drawcmd(g, new Coord(20, 580));
		if (screenshot && (!Config.sshot_nonames || names_ready)) {
			visible = true;
			RootWidget.screenshot = false;
			try {
				Coord s = MainFrame.getInnerSize();
				String stamp = Utils.sessdate(System.currentTimeMillis());
				String ext = Config.sshot_compress ? ".jpg" : ".png";
				File f = new File("screenshots/SS_" + stamp + ext);
				f.mkdirs();
				Screenshot.writeToFile(f, s.x, s.y);
			} catch (GLException e) {
				e.printStackTrace();
			} catch (IOException e) {
				e.printStackTrace();
			}
		}

	}

	public void error(String msg) {
	}
}
