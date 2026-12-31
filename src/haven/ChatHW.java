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
import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


/**
 * A chat channel (the server's "slenchat": Area Chat, Global, Village, Party, a private chat ...) in
 * the chat panel (ChatPanel; the user, 2026-12-28, as Hafen's chat): its lines (ChatLog) and the typing
 * line under them (Entry). The server's colours were chosen for the old parchment, so here each is made
 * light enough to read on the dark panel (readable): black (what people say) becomes the panel's text
 * colour, the private chat's dark red and blue (yours and theirs) a soft red and a light blue, as
 * Hafen's. In a line that starts with a speaker's name ("Name: ..."), the name has a colour of its own,
 * the same for that name every time (as Hafen's), and your own lines are a light blue.
 */
public class ChatHW extends HWindow {
	Entry in;
	ChatLog out;
	static final Collection<Integer> todarken = new ArrayList<Integer>();
	/** A line said by someone: their name, then ": " (the server's lines in Area Chat, Global, Village, Party). */
	static final Pattern speaker = Pattern.compile("^([^:\\$]{1,24}): (.*)$", Pattern.DOTALL);
	/** Your own lines, as Hafen's. */
	static final Color MINE = new Color(192, 192, 255);
	/** The typing line's height, from the chat text size. */
	static int entryH() { return (Config.chatFontSize + 8); }

	/** The typing line: dark, with light text, as the panel. */
	static class Entry extends TextEntry {
		static Text.Foundry efnd() { return (ChatPanel.font("SansSerif", java.awt.Font.PLAIN, Config.chatFontSize, ChatPanel.TEXT)); }
		int tfs = -1;
		Entry(Coord c, Coord sz, Widget parent) { super(c, sz, parent, ""); }

		public void draw(GOut g) {
			if (buf == null) return;
			g.chcolor(0, 0, 0, 120);
			g.frect(Coord.z, sz);
			g.chcolor();
			String dtext = buf.line;
			if ((tcache == null) || !tcache.text.equals(dtext) || (tfs != Config.chatFontSize)) {
				tcache = efnd().render(dtext);
				tfs = Config.chatFontSize;
			}
			int cx = tcache.advance(Math.min(buf.point, dtext.length()));	// a bot may change the text meanwhile
			int w = sz.x - 6;
			sx = Math.min(sx, Math.max(0, tcache.advance(dtext.length()) - (w - 1)));	// scroll back if the text got shorter
			if (cx < sx) sx = cx;
			if (cx > sx + (w - 1)) sx = cx - (w - 1);
			GOut tg = g.reclip(new Coord(3, (sz.y - tcache.sz().y) / 2), new Coord(w, sz.y));
			if (buf.allsel) drawsel(tg, SELDARK, w, tcache.sz().y);
			tg.image(tcache.tex(), new Coord(-sx, 0));
			if (hasfocus && ((System.currentTimeMillis() % 1000) > 500)) {
				tg.chcolor(ChatPanel.TEXT);
				int lx = cx - sx + 1;
				tg.line(new Coord(lx, 1), new Coord(lx, tcache.sz().y - 1), 1);
				tg.chcolor();
			}
			g.chcolor(hasfocus ? ChatPanel.BORDER : new Color(90, 80, 60, 200));
			g.rect(Coord.z, sz.add(1, 1));
			g.chcolor();
		}
	}

	/** A colour the server chose for the parchment, made light enough to read on the dark panel. */
	static Color readable(Color col) {
		if (col == null) return (ChatPanel.TEXT);
		float[] hsb = Color.RGBtoHSB(col.getRed(), col.getGreen(), col.getBlue(), null);
		if (hsb[1] < 0.15f && hsb[2] < 0.5f) return (ChatPanel.TEXT);		// black, dark grey: the text colour
		if (hsb[2] >= 0.85f && hsb[1] <= 0.6f) return (col);			// light already
		return (new Color(Color.HSBtoRGB(hsb[0], Math.min(hsb[1], 0.5f), 1.0f)));	// dark red -> soft red, dark blue -> light blue ...
	}

	/** A name's own colour: the same every time (Hafen gives each a colour as they first speak; this needs no memory). */
	static Color namecol(String name) {
		float h = ((name.hashCode() & 0x7fffffff) % 997) / 997f;
		return (new Color(Color.HSBtoRGB(h, 0.45f, 1.0f)));
	}

	static String colmarkup(Color c, String quoted) {
		return ("$col[" + c.getRed() + "," + c.getGreen() + "," + c.getBlue() + "]{" + quoted + "}");
	}

	static String quote(String s) {
		s = RichText.Parser.quote(s);
		return (Config.use_smileys ? Config.mksmiley(s) : s);
	}
	static final Pattern hlpatt = Pattern.compile("@\\$\\[(\\d+)\\]");

	static {
		Widget.addtype("slenchat", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				String t = (String) args[0];
				boolean cl = false;
				if (args.length > 1)
					cl = (Integer) args[1] != 0;
				return (new ChatHW(parent, t, cl));
			}
		});
		todarken.add(Color.GREEN.getRGB());
		todarken.add(Color.CYAN.getRGB());
		todarken.add(Color.YELLOW.getRGB());
	}

	public ChatHW(Widget parent, String title, boolean closable) {
		super((Widget) UI.getInstance().chat, title, closable);
		in = new Entry(new Coord(0, sz.y - entryH()), new Coord(sz.x, entryH()), this);
		in.canactivate = true;
		out = new ChatLog(Coord.z, new Coord(sz.x, sz.y - entryH() - 3), this);

		if (cbtn != null) {
			cbtn.raise();
			if (title.equals("Area Chat"))
				cbtn.hide();
		}
		setsz(sz);
	}

	public void setsz(Coord s) {
		super.setsz(s);
		if ((in == null) || (out == null))
			return;			// (being made: the chat panel sizes it again once it is)
		in.c = new Coord(0, sz.y - entryH());
		in.sz = new Coord(sz.x, entryH());
		out.sz = new Coord(sz.x, sz.y - entryH() - 3);
	}

	@Override
	public void setfocus(Widget w) {
		if (w == this) {
			w = in;
		}
		if (w == null)
			return;
		super.setfocus(w);
	}

	public void sendmsg(String msg) {
		wdgmsg("msg", msg);
	}
	
	boolean newmsg = false;
	String lastString = "";
	
	public boolean hasNewMessage() {
		return newmsg;
	}
	
	public String getLastMessage() {
		newmsg = false;
		return lastString;
	}
	
	public void closeChat() {
		if (cbtn != null)
			cbtn.click();
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "log") {
			Color col = null;
			if (args.length > 1)
				col = (Color) args[1];
			if (args.length > 2)
				makeurgent((Integer) args[2]);
			String str = (String) args[0];
			lastString = str;
			newmsg = true;
			String strO = str;
			int id = 0;
			try {
				if(Config.objectBlink){
				Matcher m = hlpatt.matcher(str);
				if (m.find()) {
					try{
					id = Integer.parseInt(m.group(1));
					} catch(NumberFormatException e) {
						id = 0;
					}
				}
				}
			} catch (IllegalStateException e) {
			}
			Gob gob;
			if (id > 0) {
				if ((gob = ui.sess.glob.oc.getgob(id)) != null) {
					gob.highlight = new Gob.HlFx(System.currentTimeMillis());
				}
			} else {
				if (str == strO)
					strO = null;
				String ts = Config.timestamp ? colmarkup(new Color(150, 150, 140), quote(Utils.timestamp())) : "";
				Color base = readable(col);
				Matcher sp = speaker.matcher(str);
				boolean said = (col == null) || (base == ChatPanel.TEXT);	// (what people say: black on the old parchment)
				if (said && sp.matches()) {
					String name = sp.group(1);
					boolean mine = name.equals(Account.here().charName);
					Color nc = mine ? MINE : namecol(name);
					out.appendMarkup(ts + colmarkup(nc, quote(name)) + colmarkup(mine ? MINE : base, quote(": " + sp.group(2))), base);
				} else {
					out.appendMarkup(ts + colmarkup(base, quote(str)), base);
				}
			}
		} else if (msg == "focusme") {
			shp.setawnd(this, true);
			setfocus(in);
		} else {
			super.uimsg(msg, args);
		}
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == in) {
			if (msg == "activate") {
				wdgmsg("msg", args[0]);
				in.settext("");
				return;
			}
		}
		super.wdgmsg(sender, msg, args);
	}

	public boolean mousewheel(Coord c, int amount) {
		return (out.mousewheel(c, amount));
	}
}
