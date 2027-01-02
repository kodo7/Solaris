package haven;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * The looks of the HUD bars: a glass panel, on it a meter's or the aim's icon and bar with the numbers, or the
 * figures of the speed bar. They are drawn anew for every size, as scaled textures are jagged.
 */
final class HudArt {
	private static final Font FONT = font();
	private static final Color GOLD = new Color(228, 170, 36), CHOSEN = new Color(120, 230, 120);
	private static final Color AIM_LOW = new Color(206, 44, 32), AIM_MID = new Color(222, 176, 28), AIM_FULL = new Color(52, 162, 48);
	private static final int SPACE = 2;		// between the cells of the speed bar

	private HudArt() {
	}

	/** kind is the last part of the meter's resource name; lit is for one that the mouse is over. */
	static BufferedImage meter(Coord sz, String kind, List<IMeter.Meter> meters, String text, boolean lit) {
		Color main = meters.isEmpty() ? Color.GRAY : meters.get(meters.size() - 1).c;
		Color[] cols = new Color[meters.size()];
		double[] fills = new double[cols.length];
		int i = 0;
		for (IMeter.Meter m : meters) {
			cols[i] = m.c;
			fills[i++] = (barWidth(sz) * Utils.clip(m.value, 0, 100)) / 100.0;
		}
		return bar(sz, kind, main, cols, fills, text, lit);
	}

	/** How well we aim, 0 to 1: red, over yellow, to green. */
	static BufferedImage aim(Coord sz, double part, boolean lit) {
		int px = aimFill(sz, part);
		double at = (2.0 * px) / barWidth(sz);
		Color col = (at < 1) ? mix(AIM_LOW, AIM_MID, at) : mix(AIM_MID, AIM_FULL, at - 1);
		return bar(sz, "aim", col, new Color[] { col }, new double[] { px }, aimPercent(part) + "%", lit);
	}

	/** Do these two look the same at this size? */
	static boolean sameAim(Coord sz, double a, double b) {
		return (aimFill(sz, a) == aimFill(sz, b)) && (aimPercent(a) == aimPercent(b));
	}

	private static int aimFill(Coord sz, double part) {
		return (int) Math.round(barWidth(sz) * part);
	}

	/** Rounded down, so that 100% is a perfect aim. */
	private static int aimPercent(double part) {
		return (int) ((part * 100) + 1e-6);
	}

	private static int barPad(int h) {
		return Math.max(2, Math.round(h / 7f));
	}

	/** Where the part that fills starts, right of the icon. */
	private static int barLeft(Coord sz) {
		return (sz.y - barPad(sz.y)) + 4;
	}

	private static int barWidth(Coord sz) {
		return sz.x - barLeft(sz) - barPad(sz.y);
	}

	/** An icon and a bar with a text, filled in these colors over each other, each for so many pixels. */
	private static BufferedImage bar(Coord sz, String kind, Color main, Color[] cols, double[] fills, String text, boolean lit) {
		BufferedImage img = TexI.mkbuf(sz);
		Graphics2D g = graphics(img);
		int w = sz.x, h = sz.y, pad = barPad(h), bh = h - (2 * pad);

		panel(g, w, h, pad + 7, lit);
		icon(g, kind, pad + 2, pad + (bh * 0.1), bh * 0.8, mix(main, Color.WHITE, 0.25));
		int bx = barLeft(sz), bw = barWidth(sz);
		Shape track = round(bx, pad, bw, bh, bh / 2.5);
		g.setColor(new Color(0, 0, 0, 150));
		g.fill(track);
		for (int i = 0; i < cols.length; i++)
			fill(g, track, bx, pad, bw, bh, cols[i], fills[i]);
		text(g, text, bx, pad, bw, bh);

		if (lit)
			grip(g, w, h);
		g.dispose();
		return img;
	}

	/**
	 * Four cells, crawl to sprint, with the speed we move at lit. Those faster than max are dim. The chosen one is
	 * underlined while it is not the one we move at.
	 */
	static BufferedImage speed(Coord sz, int cur, int max, int chosen, boolean lit) {
		BufferedImage img = TexI.mkbuf(sz);
		Graphics2D g = graphics(img);
		int w = sz.x, h = sz.y, pad = speedPad(h), ch = h - (2 * pad);

		panel(g, w, h, pad + 7, lit);
		for (int i = 0; i < 4; i++) {
			int x = cellStart(sz, i), cw = cellStart(sz, i + 1) - SPACE - x;
			Shape cell = round(x, pad, cw, ch, ch / 2.5);
			if (i == cur) {
				g.setPaint(new GradientPaint(0, pad, mix(GOLD, Color.WHITE, 0.18), 0, pad + ch, mix(GOLD, Color.BLACK, 0.25)));
				g.fill(cell);
				Area top = new Area(cell);
				top.intersect(new Area(new Rectangle2D.Double(x, pad, cw, ch * 0.45)));
				g.setColor(new Color(255, 255, 255, 36));
				g.fill(top);
			} else {
				g.setColor(new Color(0, 0, 0, (i > max) ? 70 : 150));
				g.fill(cell);
			}
			Color ink = (i == cur) ? Color.WHITE : (i > max) ? new Color(255, 255, 255, 60) : new Color(225, 230, 238, 215);
			double s = Math.min(ch * 0.92, cw);
			figure(g, i, x + ((cw - s) / 2), pad + ((ch - s) / 2), s, ink);
			if ((i == chosen) && (i != cur)) {
				double th = Math.max(2.5, h / 10.0);
				g.setColor(CHOSEN);
				g.fill(round(x + (cw * 0.2), (pad + ch) - th, cw * 0.6, th, th));
			}
		}
		if (lit)
			grip(g, w, h);
		g.dispose();
		return img;
	}

	/** The speed whose cell this x of a speed bar of this size is in. */
	static int speedAt(Coord sz, int x) {
		int i = 3;
		while ((i > 0) && (x < cellStart(sz, i) - (SPACE / 2)))
			i--;
		return i;
	}

	private static int speedPad(int h) {
		return Math.max(2, Math.round(h / 9f));
	}

	private static int cellStart(Coord sz, int i) {
		int pad = speedPad(sz.y);
		return pad + Math.round((i * ((sz.x - (2 * pad)) + SPACE)) / 4f);
	}

	private static Graphics2D graphics(BufferedImage img) {
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		return g;
	}

	private static void panel(Graphics2D g, int w, int h, int arc, boolean lit) {
		g.setColor(new Color(14, 17, 22, 205));
		g.fill(round(0, 0, w, h, arc));
		g.setColor(new Color(255, 255, 255, lit ? 130 : 36));
		g.draw(round(0.5, 0.5, w - 1, h - 1, arc));
	}

	/** Figures on a field of 16 by 16: one that crawls, walks, runs or sprints. */
	private static void figure(Graphics2D g0, int speed, double x, double y, double s, Color col) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.translate(x, y);
		g.scale(s / 16, s / 16);
		g.setColor(col);
		double hx, hy;			// the head
		double[][] limbs;		// each a line through x, y, x, y, ...
		if (speed == 0) {
			hx = 13.6;
			hy = 7;
			limbs = new double[][] { { 10.4, 9.6, 5.8, 8.4 }, { 10.4, 9.8, 12.4, 12, 13.6, 14.8 }, { 10, 10, 9.4, 12.6, 10, 14.8 },
					{ 5.8, 8.6, 7, 14.4, 3.6, 14.8 }, { 5.8, 8.6, 3.6, 11.8, 0.8, 14.4 } };
		} else if (speed == 1) {
			hx = 8.6;
			hy = 2.4;
			limbs = new double[][] { { 8.1, 5.4, 7.7, 9.8 }, { 7.7, 9.8, 6.6, 12.4, 4.8, 15 }, { 7.7, 9.8, 9.8, 12, 10.2, 15 },
					{ 8.1, 6, 5.8, 8, 5.4, 10 }, { 8.1, 6, 9.9, 8.4, 12, 8.6 } };
		} else if (speed == 2) {
			hx = 10.8;
			hy = 2.6;
			limbs = new double[][] { { 9.2, 5.4, 7.4, 9.4 }, { 7.4, 9.4, 10.6, 11.2, 9.6, 14.8 }, { 7.4, 9.4, 5.8, 12.6, 2.4, 12.6 },
					{ 9, 5.8, 6, 5.6, 4.6, 8 }, { 9, 5.8, 10.6, 8.4, 13.4, 7.4 } };
		} else {			// with the wind behind it
			hx = 13.2;
			hy = 3.4;
			limbs = new double[][] { { 11, 5.4, 7.8, 9 }, { 7.8, 9, 10.6, 11.4, 9, 15 }, { 7.8, 9, 5, 11.2, 1.4, 10.4 },
					{ 10.4, 6, 7.4, 4.8, 5.8, 6.8 }, { 10.4, 6, 12, 9, 15, 8.2 }, { 0.6, 4.4, 3.4, 4.4 }, { 1.4, 7, 3, 7 } };
		}
		g.fill(new Ellipse2D.Double(hx - 2.1, hy - 2.1, 4.2, 4.2));
		GeneralPath p = new GeneralPath();
		for (double[] l : limbs) {
			p.moveTo((float) l[0], (float) l[1]);
			for (int i = 2; i < l.length; i += 2)
				p.lineTo((float) l[i], (float) l[i + 1]);
		}
		g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(p);
		g.dispose();
	}

	private static void fill(Graphics2D g, Shape track, int x, int y, int w, int h, Color c, double fw) {
		if (fw <= 0)
			return;
		Area a = new Area(track);
		a.intersect(new Area(new Rectangle2D.Double(x, y, fw, h)));
		g.setPaint(new GradientPaint(0, y, mix(c, Color.WHITE, 0.18), 0, y + h, mix(c, Color.BLACK, 0.22)));
		g.fill(a);
		a.intersect(new Area(new Rectangle2D.Double(x, y, w, h * 0.45)));
		g.setColor(new Color(255, 255, 255, 28));
		g.fill(a);
		if ((fw > 2) && (fw < w - 2)) {
			g.setColor(new Color(255, 255, 255, 110));
			g.fill(new Rectangle2D.Double((x + fw) - 1, y + 1, 1, h - 2));
		}
	}

	/** Centred on the bar, as big as the bar is high, smaller if it is too narrow for that. */
	private static void text(Graphics2D g, String s, int x, int y, int w, int h) {
		int px = Math.max(8, Math.round(h * 0.66f));
		g.setFont(FONT.deriveFont((float) px));
		while ((px > 8) && (g.getFontMetrics().stringWidth(s) > w - 6))
			g.setFont(FONT.deriveFont((float) --px));
		int tx = x + ((w - g.getFontMetrics().stringWidth(s)) / 2);
		double digits = g.getFont().createGlyphVector(g.getFontRenderContext(), "0").getVisualBounds().getHeight();
		int ty = y + (int) Math.round((h + digits) / 2);
		g.setColor(new Color(0, 0, 0, 90));
		g.drawString(s, tx - 1, ty);
		g.drawString(s, tx + 1, ty);
		g.drawString(s, tx, ty - 1);
		g.setColor(new Color(0, 0, 0, 190));
		g.drawString(s, tx, ty + 1);
		g.drawString(s, tx + 1, ty + 1);
		g.setColor(Color.WHITE);
		g.drawString(s, tx, ty);
	}

	/** Three slanted lines in the corner that sizes a bar. */
	private static void grip(Graphics2D g, int w, int h) {
		g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		for (int i = 3; i <= 9; i += 3) {
			g.setColor(new Color(0, 0, 0, 170));
			g.draw(new Line2D.Double(w - 3 - i, h - 1.5, w - 1.5, h - 3 - i));
			g.setColor(new Color(255, 255, 255, 230));
			g.draw(new Line2D.Double(w - 3 - i, h - 2.5, w - 2.5, h - 3 - i));
		}
	}

	/** The icons are drawn on a field of 16 by 16. */
	private static void icon(Graphics2D g0, String kind, double x, double y, double s, Color col) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.translate(x, y);
		g.scale(s / 16, s / 16);
		g.setColor(col);
		if (kind.equals("hp")) {
			GeneralPath p = new GeneralPath();
			p.moveTo(8, 15);
			p.curveTo(2, 11, 0, 8, 0, 5);
			p.curveTo(0, 2.2f, 2, 1, 4.2f, 1);
			p.curveTo(6, 1, 7.4f, 2.2f, 8, 3.6f);
			p.curveTo(8.6f, 2.2f, 10, 1, 11.8f, 1);
			p.curveTo(14, 1, 16, 2.2f, 16, 5);
			p.curveTo(16, 8, 14, 11, 8, 15);
			g.fill(p);
		} else if (kind.equals("nrj")) {		// a bolt
			g.fill(polygon(9.5, 0, 2, 9, 7, 9, 6, 16, 14, 6.5, 9, 6.5));
		} else if (kind.equals("hngr")) {		// a leg of meat
			Graphics2D meat = (Graphics2D) g.create();
			meat.rotate(Math.toRadians(-45), 10, 6);
			meat.fill(new Ellipse2D.Double(4, 1, 12, 10));
			meat.dispose();
			g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new Line2D.Double(3.2, 12.8, 7, 9));
			g.fill(new Ellipse2D.Double(0.2, 11, 3.6, 3.6));
			g.fill(new Ellipse2D.Double(2, 12.6, 3.6, 3.6));
		} else if (kind.equals("happy")) {
			g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new Ellipse2D.Double(1, 1, 14, 14));
			g.fill(new Ellipse2D.Double(4.4, 4.8, 2.2, 2.6));
			g.fill(new Ellipse2D.Double(9.4, 4.8, 2.2, 2.6));
			g.draw(new Arc2D.Double(4, 4, 8, 8, 200, 140, Arc2D.OPEN));
		} else if (kind.equals("auth")) {		// a crown
			g.fill(polygon(0.5, 3, 4.5, 8, 8, 1.5, 11.5, 8, 15.5, 3, 14, 12, 2, 12));
			g.fill(new Rectangle2D.Double(2, 13, 12, 2.2));
		} else if (kind.equals("karma")) {		// yin and yang
			g.setStroke(new BasicStroke(1.4f));
			g.draw(new Ellipse2D.Double(1, 1, 14, 14));
			Area half = new Area(new Arc2D.Double(1, 1, 14, 14, 90, 180, Arc2D.PIE));
			half.add(new Area(new Ellipse2D.Double(4.5, 8, 7, 7)));
			half.subtract(new Area(new Ellipse2D.Double(4.5, 1, 7, 7)));
			g.fill(half);
			g.fill(new Ellipse2D.Double(6.8, 3.3, 2.4, 2.4));
		} else if (kind.equals("aim")) {		// a target
			g.setStroke(new BasicStroke(1.8f));
			g.draw(new Ellipse2D.Double(1, 1, 14, 14));
			g.draw(new Ellipse2D.Double(4.4, 4.4, 7.2, 7.2));
			g.fill(new Ellipse2D.Double(6.6, 6.6, 2.8, 2.8));
		} else {					// a meter that we do not know
			g.fill(polygon(8, 1, 15, 8, 8, 15, 1, 8));
		}
		g.dispose();
	}

	private static Shape polygon(double... xy) {
		GeneralPath p = new GeneralPath();
		p.moveTo((float) xy[0], (float) xy[1]);
		for (int i = 2; i < xy.length; i += 2)
			p.lineTo((float) xy[i], (float) xy[i + 1]);
		p.closePath();
		return p;
	}

	private static Shape round(double x, double y, double w, double h, double arc) {
		return new RoundRectangle2D.Double(x, y, w, h, arc, arc);
	}

	private static Color mix(Color a, Color b, double f) {
		return new Color((int) (a.getRed() + ((b.getRed() - a.getRed()) * f)),
				(int) (a.getGreen() + ((b.getGreen() - a.getGreen()) * f)),
				(int) (a.getBlue() + ((b.getBlue() - a.getBlue()) * f)), a.getAlpha());
	}

	private static Font font() {
		Font f = new Font("Segoe UI Semibold", Font.PLAIN, 12);
		if (f.getFamily().equals(Font.DIALOG))		// not Windows
			f = new Font("SansSerif", Font.BOLD, 12);
		return f;
	}
}
