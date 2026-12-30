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

import union.JSBotUtils;
import union.KerriUtils;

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
			int code = ev.getKeyCode();
			boolean ctrl = ev.isControlDown();
			boolean alt = ev.isAltDown();
			boolean shift = ev.isShiftDown();
			String bind;
			if (Config.profile && (key == '`')) {
				new Profwnd(ui.slenhud, ui.mapview.prof, "MV prof");
			} else if (Config.profile && (key == '~')) {
				new Profwnd(ui.slenhud, gprof, "Glob prof");
			} else if (Config.profile && (key == '!')) {
				new Profwnd(ui.slenhud, ui.mapview.mask.prof, "ILM prof");
			} else if ((bind = KeyBinds.match(ev)) != null) {	// the shortcuts the player may change: Options > Controls (KeyBinds; the user, 2026-12-29)
				shortcut(bind);
			} else if (code == KeyEvent.VK_HOME) {
				ui.mapview.resetcam();
			} else if (key == ':') {
				entercmd();
			} else if (key != 0) {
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

	/** What one of the changeable shortcuts does (KeyBinds; their keys are the player's to choose). */
	private void shortcut(String name) {
		if (name.equals("nearest")) JSBotUtils.doClick(JSBotUtils.findNearestMapObject(110), 3, 0);
		else if (name.equals("render")) Config.render_enable = !Config.render_enable;
		else if (name.equals("tilecenter")) Config.assign_to_tile = !Config.assign_to_tile;
		else if (name.equals("xray")) Config.xray = !Config.xray;
		else if (name.equals("debug")) Config.showDebug = !Config.showDebug;
		else if (name.equals("hide")) {
			Config.hide = !Config.hide;
			Config.saveOptions();		// (remembered for next time: off by default, the user 2026-12-28)
		} else if (name.equals("search")) ActionSearch.toggle(ui);	// Search: craft and build by name (the user, 2026-12-28)
		else if (name.equals("recenter")) UI.instance.mapview.resetcam();
		else if (name.equals("drink")) { if (ui.slenhud != null) ui.slenhud.wdgmsg("drink"); }	// the server drinks from the first water in the inventory (the user, 2026-12-30)
		else if (name.equals("crawl")) ui.speedget.setspeed(0, true);
		else if (name.equals("walk")) ui.speedget.setspeed(1, true);
		else if (name.equals("run")) ui.speedget.setspeed(2, true);
		else if (name.equals("sprint")) ui.speedget.setspeed(3, true);
		else if (name.equals("menudebug")) {
			Config.mgridDebug = !Config.mgridDebug;
			System.out.println("Action debugging: "+Boolean.toString(Config.mgridDebug));
		} else if (name.equals("botdebug")) {
			JSBotUtils.showDebugToConsole = !JSBotUtils.showDebugToConsole;
			System.out.println("Debugging: "+Boolean.toString(JSBotUtils.showDebugToConsole));
		} else if (name.equals("botignore")) KerriUtils.clearOL();
		else if (name.equals("minimap")) ui.minimappanel.fbtn.click();
		else if (name.equals("logout")) JSBotUtils.logoutChar();
		else if (name.equals("avatar")) Config.showMyAvatar = !Config.showMyAvatar;
		else if (name.equals("grid")) Config.grid = !Config.grid;
		else if (name.equals("servergrid")) Config.serverGrid = !Config.serverGrid;
		else if (name.equals("nextenemy")) { if (ui.fight != null) ui.fight.cycleTarget(); }	// (the next enemy in a fight, the user 2026-12-26; never the inventory)
		else if (name.equals("kin")) BuddyWnd.instance.toggleShown();	// (through show/hide: it animates)
		else if (name.equals("charsheet")) { if (UI.instance.wnd_char != null) UI.instance.wnd_char.toggle(); }
		else if (name.equals("screenshot")) screenshot = true;
	}

	public void draw(GOut g) {
		if (screenshot && Config.sshot_noui) {
			visible = false;
		}
		super.draw(g);
		drawcmd(g, new Coord(20, 580));
		if (screenshot && (!Config.sshot_nonames || names_ready)) {
			visible = true;
			screenshot = false;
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
