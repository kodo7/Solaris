package haven;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/**
 * The chat, as a panel of its own in the style of Hafen's and Hurricane's chat (the user,
 * 2026-12-28), in place of the old chat in the bar at the bottom of the screen (SlenHud) and the
 * old "New Style Chat" option (ChatHWPanel, no longer used):
 *
 *   look       a dark, see-through panel with a thin gold border; "Chat" in its top strip.
 *   channels   a list on the left (Area Chat, Global, Village, Party, each private chat ...): a click
 *              shows that channel. One with lines not yet seen shows how urgent they are in its name's
 *              colour (blue, orange, red: SlenHud.urgcols, as Hafen's).
 *   lines      on the right (ChatLog, wrapped again as it is resized), and the typing line under them
 *              (ChatHW).
 *   moving     drag its top strip; resize from the grip in its bottom right corner. Where it is and
 *              its size are kept in the window settings (chatpanel_pos, chatpanel_sz).
 *   hiding     the button in its top strip, or Shift + Space (Space as the "Enable Space Hearthing"
 *              option has it: SlenHud): it shrinks to a small "Chat" button in the bottom left corner,
 *              glowing in the colour of the most urgent unseen line; a click shows it again.
 *
 * It holds the chat tabs the server makes (HWindow: ChatHW and the Messages log, Logwindow), as the old
 * chat did (IHWindowParent): nothing changed on the server.
 */
public class ChatPanel extends Widget implements IHWindowParent {
	public static final Color BG = new Color(12, 12, 10, 175), SELBG = new Color(40, 40, 40, 170), LISTBG = new Color(0, 0, 0, 70);
	public static final Color GOLD = new Color(225, 200, 100), BORDER = new Color(150, 125, 70, 220), TEXT = new Color(235, 232, 220);
	static final int GRIP = 12;

	/** Inside its frame (the client's window frame, Window.wbox) by this much. */
	static int pad() { return (Math.max(4, Window.wbox.tloff().x + 1)); }

	/**
	 * Its background, as the client's windows have theirs (Window.draw; Options > Theme): with Use Custom
	 * Theme, the theme's colour (Config.uiColor, its see-through too); without, the original game's
	 * texture. Then the client's window frame round it (the user, 2026-12-28: it follows the theme).
	 */
	static void drawbg(GOut g, Coord sz) {
		if (Config.customTheme) {
			g.chcolor(Config.uiColor);
			g.frect(Coord.z, sz);
			g.chcolor();
		} else {
			Coord bgc = new Coord();
			for (bgc.y = 3; bgc.y < sz.y - 6; bgc.y += Window.bg.sz().y)
				for (bgc.x = 3; bgc.x < sz.x - 6; bgc.x += Window.bg.sz().x)
					g.image(Window.bg, bgc, new Coord(3, 3), sz.add(-6, -6));
		}
	}

	static void drawframe(GOut g, Coord sz) {
		Window.wbox.draw(g, Coord.z, sz);
	}

	// ---- its sizes, all from the chat text size (Config.chatFontSize: Options > General): every text in it scales

	static int fs() { return (Config.chatFontSize); }
	/** The top strip, a row of the channel list, the channel list's width. */
	static int topH() { return (fs() + 6); }
	static int rowH() { return (fs() + 5); }
	static int selW() { return (fs() * 9); }
	/** The narrowest it may be: room for the list and some lines. */
	static int minw() { return (Math.max(MINSZ.x, selW() + 200)); }

	private static final java.util.Map<String, Text.Foundry> fonts = new java.util.HashMap<String, Text.Foundry>();
	/** A font at a size, made once. */
	static Text.Foundry font(String family, int style, int size, Color col) {
		String k = family + "/" + style + "/" + size + "/" + col.getRGB();
		synchronized (fonts) {
			Text.Foundry f = fonts.get(k);
			if (f == null) fonts.put(k, f = new Text.Foundry(new Font(family, style, size), col));
			return (f);
		}
	}
	private static Text cap; private static int capsz;
	/** "Chat", in the top strip and on the button while it is hidden. */
	static Text cap() {
		if ((cap == null) || (capsz != fs())) { cap = font("Serif", Font.BOLD, fs(), GOLD).render("Chat"); capsz = fs(); }
		return (cap);
	}
	/** The channel list's names (white: tinted with chcolor). */
	static Text.Foundry listf() { return (font("SansSerif", Font.PLAIN, Math.max(9, fs() - 1), Color.WHITE)); }
	/** The text size the channels were last laid out at. */
	int laidout = -1;
	static final Coord MINSZ = new Coord(300, 110);
	static final Coord DEFSZ = new Coord(520, 200);

	public static ChatPanel instance;
	final List<HWindow> wnds = new ArrayList<HWindow>();
	HWindow awnd;
	boolean hidden = false;
	int woff = 0;
	/** Dragging it (dm) or resizing it (rsm) from doff. */
	boolean dm = false, rsm = false;
	Coord doff;
	final ShowButton showbtn;
	final IButton hidebtn;

	public ChatPanel(Widget parent) {
		super(Coord.z, DEFSZ, parent);
		ui.chat = instance = this;
		Coord psz = screen();
		Coord dc = new Coord(5, psz.y - DEFSZ.y - 5);
		synchronized (Config.window_props) {
			sz = new Coord(Config.window_props.getProperty("chatpanel_sz", DEFSZ.toString()));
			c = new Coord(Config.window_props.getProperty("chatpanel_pos", dc.toString()));
		}
		sz = new Coord(Math.max(sz.x, minw()), Math.max(sz.y, MINSZ.y));
		hidebtn = new IButton(Coord.z, this, Resource.loadimg("gfx/hud/fbtn"), Resource.loadimg("gfx/hud/fbtnd"), Resource.loadimg("gfx/hud/fbtnh")) {
			public void click() { sethidden(true); }
		};
		hidebtn.tooltip = "Hide the chat (Shift + Space)";
		showbtn = new ShowButton(parent);
		showbtn.visible = false;
		hidden = "true".equals(Config.window_props.getProperty("chatpanel_hidden", "false"));
		layout();
		if (hidden) sethidden(true);
	}

	// ------------------------------------------------------------ layout

	/** Where the channel's lines go: right of the list, under the top strip. */
	Coord wndc() { return (new Coord(selW() + pad() * 2, topH() + pad())); }
	Coord wndsz() { return (new Coord(sz.x - selW() - pad() * 3, sz.y - topH() - pad() * 2)); }

	void layout() {
		keepOnScreen();
		hidebtn.c = new Coord(sz.x - hidebtn.sz.x - pad(), pad() / 2 + (topH() - hidebtn.sz.y) / 2);
		fit();
		listrows();
	}

	/** The game window's inside, as it is now (the root widget keeps the size the window first had: SlenHud uses this too). */
	static Coord screen() {
		java.awt.Dimension d = MainFrame.innerSize;
		return ((d == null) ? new Coord(800, 600) : new Coord(d.width, d.height));
	}

	void keepOnScreen() {
		if (parent == null) return;
		Coord psz = screen();
		if (c.x > psz.x - 40) c.x = psz.x - 40;
		if (c.y > psz.y - topH()) c.y = psz.y - topH();
		if (c.x < 40 - sz.x) c.x = 40 - sz.x;
		if (c.y < 0) c.y = 0;
	}

	int rows() { return (Math.max(1, (sz.y - topH() - pad() * 2) / rowH())); }

	void listrows() {
		int n = rows();
		if (woff > wnds.size() - n) woff = wnds.size() - n;
		if (woff < 0) woff = 0;
	}

	void save() {
		Config.setWindowOpt("chatpanel_pos", c.toString());
		Config.setWindowOpt("chatpanel_sz", sz.toString());
	}

	// ------------------------------------------------------------ hiding

	public void sethidden(boolean h) {
		hidden = h;
		visible = !h;
		showbtn.visible = h;
		if (!h && (awnd != null)) {
			updurgency(awnd, -1);
			raise();
		}
		Config.setWindowOpt("chatpanel_hidden", h ? "true" : "false");
	}

	public void toggle() { sethidden(!hidden); }

	/** The small "Chat" button in the bottom left corner while the panel is hidden. */
	class ShowButton extends Widget {
		ShowButton(Widget parent) { super(Coord.z, new Coord(cap().sz().x + 16, topH() + 4), parent); }

		public void draw(GOut g) {
			sz = new Coord(cap().sz().x + 8 + pad() * 2, topH() + pad() * 2);
			c = new Coord(5, screen().y - sz.y - 5);
			int u = maxurgency();
			drawbg(g, sz);
			if (SlenHud.urgcols[u] != null) {
				Color uc = SlenHud.urgcols[u];
				g.chcolor(uc.getRed(), uc.getGreen(), uc.getBlue(), 110);
				g.frect(Coord.z, sz);
				g.chcolor();
			}
			drawframe(g, sz);
			g.image(cap().tex(), new Coord((sz.x - cap().sz().x) / 2, (sz.y - cap().sz().y) / 2));
		}

		public boolean mousedown(Coord c, int button) {
			if (button == 1) sethidden(false);
			return (true);
		}

		public Object tooltip(Coord c, boolean again) { return ("Show the chat (Shift + Space)"); }
	}

	int maxurgency() {
		int max = 0;
		for (HWindow w : wnds) if (w.urgent > max) max = w.urgent;
		return (max);
	}

	// ------------------------------------------------------------ drawing

	/** Each channel fills the space right of the list (after it was made, and as the panel is resized). */
	void fit() {
		Coord wc = wndc(), ws = wndsz();
		boolean resized = (laidout != fs());			// (the text size changed: everything is laid out again)
		laidout = fs();
		for (HWindow w : wnds) {
			if (!w.c.equals(wc)) w.c = wc;
			if (resized || !w.sz.equals(ws)) w.setsz(ws);
		}
		int need = minw();
		for (HWindow w : wnds) if (w instanceof ComWin) need = Math.max(need, selW() + pad() * 3 + ComWin.WIDTH);	// (the combat window's bars need its old width)
		if (sz.x < need) { sz = new Coord(need, sz.y); wc = wndc(); ws = wndsz(); resized = true; for (HWindow w : wnds) w.setsz(ws); }
		if (resized && (sz.x < minw())) { sz = new Coord(minw(), sz.y); wc = wndc(); ws = wndsz(); for (HWindow w : wnds) w.setsz(ws); }
		if (resized) { hidebtn.c = new Coord(sz.x - hidebtn.sz.x - pad(), pad() / 2 + (topH() - hidebtn.sz.y) / 2); listrows(); }
	}

	public void draw(GOut g) {
		fit();
		drawbg(g, sz);
		g.chcolor(LISTBG);
		g.frect(new Coord(pad(), topH() + pad()), new Coord(selW(), sz.y - topH() - pad() * 2));
		g.chcolor();
		g.image(cap().tex(), new Coord(pad() + 2, pad() / 2 + (topH() - cap().sz().y) / 2));
		int n = rows();
		for (int i = 0; i < n; i++) {			// the channel list
			int wi = i + woff;
			if (wi >= wnds.size()) break;
			HWindow w = wnds.get(wi);
			Coord rc = new Coord(pad(), topH() + pad() + i * rowH());
			if (w == awnd) {
				g.chcolor(SELBG);
				g.frect(rc, new Coord(selW(), rowH()));
				g.chcolor();
			}
			Color col = (SlenHud.urgcols[w.urgent] != null) ? SlenHud.urgcols[w.urgent] : ((w == awnd) ? GOLD : TEXT);
			g.chcolor(col);
			g.image(rowtext(w), rc.add(5, 2));
			g.chcolor();
		}
		if (woff > 0) arrow(g, true);
		if (woff + n < wnds.size()) arrow(g, false);
		super.draw(g);
		drawframe(g, sz);
		g.chcolor(BORDER);
		g.line(new Coord(pad(), topH() + pad() / 2), new Coord(sz.x - pad(), topH() + pad() / 2), 1);
		for (int i = 0; i < 3; i++)			// the resize grip, inside the frame's corner
			g.line(new Coord(sz.x - pad() - 1 - i * 4, sz.y - pad()), new Coord(sz.x - pad(), sz.y - pad() - 1 - i * 4), 1);
		g.chcolor();
	}

	/** A small triangle at the top or bottom of the list: there are more channels that way (the mouse wheel over the list). */
	void arrow(GOut g, boolean up) {
		int x = pad() + selW() - 10, y = up ? topH() + pad() + 2 : sz.y - pad() - 6;
		g.chcolor(GOLD);
		for (int i = 0; i < 4; i++) {
			int yy = up ? y + i : y + 3 - i;
			g.line(new Coord(x + 3 - i, yy), new Coord(x + 4 + i, yy), 1);
		}
		g.chcolor();
	}

	private final java.util.Map<HWindow, Text> rowtexts = new java.util.HashMap<HWindow, Text>();

	private int rowfs = -1;

	Tex rowtext(HWindow w) {
		Text t = rowtexts.get(w);
		if ((t == null) || !t.text.equals(w.title) || (rowfs != fs())) {
			if (rowfs != fs()) { rowtexts.clear(); rowfs = fs(); }
			t = listf().render(w.title);
			rowtexts.put(w, t);
		}
		return (t.tex());
	}

	// ------------------------------------------------------------ the mouse

	public boolean mousedown(Coord c, int button) {
		if (super.mousedown(c, button))
			return (true);
		if (button != 1)
			return (true);
		if (c.isect(new Coord(sz.x - GRIP, sz.y - GRIP), new Coord(GRIP, GRIP))) {
			rsm = true; doff = c; ui.grabmouse(this);
			return (true);
		}
		if (c.y < topH() + pad() / 2) {
			dm = true; doff = c; ui.grabmouse(this); raise();
			return (true);
		}
		if (c.isect(new Coord(pad(), topH() + pad()), new Coord(selW(), sz.y - topH() - pad() * 2))) {
			int wi = woff + (c.y - topH() - pad()) / rowH();
			if ((wi >= 0) && (wi < wnds.size())) setawnd(wnds.get(wi), true);
			return (true);
		}
		return (true);
	}

	public void mousemove(Coord c) {
		if (dm) {
			this.c = this.c.add(c.add(doff.inv()));
			keepOnScreen();
		} else if (rsm) {
			Coord d = c.add(doff.inv());
			doff = c;
			sz = new Coord(Math.max(minw(), sz.x + d.x), Math.max(MINSZ.y, sz.y + d.y));
			layout();
		} else {
			super.mousemove(c);
		}
	}

	public boolean mouseup(Coord c, int button) {
		if (dm || rsm) {
			dm = rsm = false;
			ui.grabmouse(null);
			save();
			return (true);
		}
		return (super.mouseup(c, button));
	}

	public boolean mousewheel(Coord c, int amount) {
		if (c.isect(new Coord(pad(), topH() + pad()), new Coord(selW(), sz.y - topH() - pad() * 2))) {
			woff += amount;
			listrows();
			return (true);
		}
		return (super.mousewheel(c, amount));
	}

	// ------------------------------------------------------------ the channels (IHWindowParent)

	public void addwnd(final HWindow wnd) {
		wnds.add(wnd);		// (its size is set as it is drawn: fit(); its own parts are not made yet)
		wnd.c = wndc();
		setawnd(wnd);
		listrows();
		if (wnd.title.equals("Messages")) {		// the client's own console lines go to the Messages channel too (as SlenHud did)
			ui.cons.out = new java.io.PrintWriter(new java.io.Writer() {
				StringBuilder buf = new StringBuilder();

				public void write(char[] src, int off, int len) {
					buf.append(src, off, len);
					int p;
					while ((p = buf.indexOf("\n")) >= 0) {
						((Logwindow) wnd).append((Config.timestamp ? Utils.timestamp() : "") + buf.substring(0, p));
						buf.delete(0, p + 1);
					}
				}

				public void close() { }

				public void flush() { }
			});
		}
	}

	public void remwnd(HWindow wnd) {
		if (wnd == awnd) {
			int i = wnds.indexOf(wnd);
			if (wnds.size() == 1)
				setawnd(null);
			else if (i < 0)
				setawnd(wnds.get(0));
			else if (i >= wnds.size() - 1)
				setawnd(wnds.get(i - 1));
			else
				setawnd(wnds.get(i + 1));
		}
		wnds.remove(wnd);
		rowtexts.remove(wnd);
		listrows();
	}

	public void updurgency(HWindow wnd, int level) {
		if ((wnd == awnd) && !hidden)
			level = -1;
		if (level == -1) {
			wnd.urgent = 0;
		} else if (wnd.urgent < level) {
			wnd.urgent = level;
		}
	}

	public void setawnd(HWindow wnd, boolean focus) {
		awnd = wnd;
		for (HWindow w : wnds)
			w.visible = false;
		if (wnd != null) {
			wnd.visible = true;
			updurgency(wnd, -1);
			int i = wnds.indexOf(wnd), n = rows();	// (scrolled into view in the list)
			if (i < woff) woff = i;
			if (i >= woff + n) woff = i - n + 1;
			listrows();
			if (focus) {
				if (hidden) sethidden(false);
				wnd.setfocus(wnd);
			}
		}
	}

	public void setawnd(HWindow wnd) { setawnd(wnd, false); }

	public HWindow getawnd() { return (awnd); }
}
