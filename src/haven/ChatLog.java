package haven;

import java.awt.Color;
import java.awt.font.TextAttribute;
import java.util.ArrayList;
import java.util.List;

/**
 * The lines of one chat channel in the chat panel (ChatPanel), in the style of Hafen's chat: light
 * text on the panel's dark background, wrapped again whenever the panel is resized, and a thin
 * scrollbar on the right. Scrolled to the bottom, new lines keep it at the bottom; scrolled up to read
 * older lines, it stays where it is (the user, 2026-12-28). Each line is kept as RichText markup, so a
 * speaker's name can have its own colour (ChatHW).
 */
public class ChatLog extends Widget {
	static final RichText.Foundry fnd = new RichText.Foundry(TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 12, TextAttribute.FOREGROUND, ChatPanel.TEXT);
	/** At most this many lines are kept. */
	static final int MAX = 300;
	static final int MARGIN = 3, BAR = 6;

	static class Line {
		final String markup;
		final Color col;
		Text text;
		Line(String markup, Color col) { this.markup = markup; this.col = col; }
	}

	final List<Line> lines = new ArrayList<Line>();
	/** How far the lines run (maxy), and how far down the bottom of what shows is (cury); cury == maxy: at the bottom. */
	int maxy, cury;
	int renderedw = -1, renderedfs = -1;
	boolean sdrag = false;

	public ChatLog(Coord c, Coord sz, Widget parent) {
		super(c, sz, parent);
	}

	/** The width a line wraps at. */
	int wrapw() { return (Math.max(20, sz.x - (MARGIN * 2) - BAR - 2)); }

	/** A line of plain text, in a colour (null: the panel's text colour). */
	public void append(String line, Color col) {
		line = RichText.Parser.quote(line);
		if (Config.use_smileys)
			line = Config.mksmiley(line);
		appendMarkup(line, col);
	}

	public void append(String line) { append(line, null); }

	/** A line already in RichText markup (quoted by the caller). */
	public void appendMarkup(String markup, Color col) {
		Line l = new Line(markup, (col == null) ? ChatPanel.TEXT : col);
		rewrap();					// (at the size now: the lines before are re-done first if it changed)
		render(l);
		boolean bottom = (cury == maxy);
		synchronized (lines) {
			lines.add(l);
			if (lines.size() > MAX) {
				Line old = lines.remove(0);
				maxy -= old.text.sz().y;
				cury -= old.text.sz().y;
			}
		}
		maxy += l.text.sz().y;
		if (bottom)
			cury = maxy;
		clamp();
	}

	private void render(Line l) {
		try {
			l.text = fnd.render(l.markup, wrapw(), TextAttribute.FOREGROUND, l.col, TextAttribute.SIZE, Config.chatFontSize);
		} catch (RuntimeException e) {	// (markup the parser cannot read: shown as it is)
			l.text = fnd.render(RichText.Parser.quote(l.markup), wrapw(), TextAttribute.FOREGROUND, l.col, TextAttribute.SIZE, Config.chatFontSize);
		}
	}

	/** Its size changed: every line is wrapped again at the new width, keeping the same place from the bottom. */
	void rewrap() {
		if ((renderedw == wrapw()) && (renderedfs == Config.chatFontSize))
			return;
		renderedw = wrapw();
		renderedfs = Config.chatFontSize;			// (the text size changed too: Options > General)
		int frombottom = maxy - cury;
		int y = 0;
		synchronized (lines) {
			for (Line l : lines) {
				render(l);
				y += l.text.sz().y;
			}
		}
		maxy = y;
		cury = maxy - frombottom;
		clamp();
	}

	private void clamp() {
		if (cury > maxy) cury = maxy;
		if (cury < Math.min(sz.y, maxy)) cury = Math.min(sz.y, maxy);
	}

	public void draw(GOut g) {
		rewrap();
		int y = sz.y - cury;
		synchronized (lines) {
			for (Line l : lines) {
				int h = l.text.sz().y;
				if ((y + h > 0) && (y < sz.y))
					g.image(l.text.tex(), new Coord(MARGIN, y));
				y += h;
			}
		}
		if (maxy > sz.y) {			// a thin scrollbar, as Hafen's
			int x = sz.x - BAR - 1;
			g.chcolor(255, 255, 255, 24);
			g.frect(new Coord(x, 0), new Coord(BAR, sz.y));
			int th = Math.max(16, (sz.y * sz.y) / maxy);
			double a = (double) (cury - sz.y) / (double) (maxy - sz.y);
			int ty = (int) ((sz.y - th) * a);
			g.chcolor(ChatPanel.GOLD.getRed(), ChatPanel.GOLD.getGreen(), ChatPanel.GOLD.getBlue(), 160);
			g.frect(new Coord(x, ty), new Coord(BAR, th));
			g.chcolor();
		}
	}

	public boolean mousewheel(Coord c, int amount) {
		cury += amount * (Config.chatFontSize + 8);
		clamp();
		return (true);
	}

	public boolean mousedown(Coord c, int button) {
		if ((button == 1) && (maxy > sz.y) && (c.x >= sz.x - BAR - 3)) {
			sdrag = true;
			ui.grabmouse(this);
			mousemove(c);
			return (true);
		}
		return (false);
	}

	public void mousemove(Coord c) {
		if (sdrag) {
			double a = (double) c.y / (double) sz.y;
			if (a < 0) a = 0;
			if (a > 1) a = 1;
			cury = (int) (a * (maxy - sz.y)) + sz.y;
			clamp();
		}
	}

	public boolean mouseup(Coord c, int button) {
		if ((button == 1) && sdrag) {
			sdrag = false;
			ui.grabmouse(null);
			return (true);
		}
		return (false);
	}
}
