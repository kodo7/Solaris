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
 * The look of a meter: a glass panel with an icon and a bar that carries the numbers. It is drawn anew for every
 * size, as scaled textures are jagged.
 */
final class MeterArt {
	private static final Font FONT = font();

	private MeterArt() {
	}

	/** kind is the last part of the meter's resource name; lit is for one that the mouse is over. */
	static BufferedImage draw(Coord sz, String kind, List<IMeter.Meter> meters, String text, boolean lit) {
		BufferedImage img = TexI.mkbuf(sz);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		int w = sz.x, h = sz.y, pad = Math.max(2, Math.round(h / 7f)), bh = h - (2 * pad);
		Color main = meters.isEmpty() ? Color.GRAY : meters.get(meters.size() - 1).c;

		g.setColor(new Color(14, 17, 22, 205));
		g.fill(round(0, 0, w, h, pad + 7));
		g.setColor(new Color(255, 255, 255, lit ? 130 : 36));
		g.draw(round(0.5, 0.5, w - 1, h - 1, pad + 7));

		icon(g, kind, pad + 2, pad + (bh * 0.1), bh * 0.8, mix(main, Color.WHITE, 0.25));
		int bx = pad + bh + 4, bw = w - bx - pad;
		Shape track = round(bx, pad, bw, bh, bh / 2.5);
		g.setColor(new Color(0, 0, 0, 150));
		g.fill(track);
		for (IMeter.Meter m : meters)
			fill(g, track, bx, pad, bw, bh, m);
		text(g, text, bx, pad, bw, bh);

		if (lit)
			grip(g, w, h);
		g.dispose();
		return img;
	}

	private static void fill(Graphics2D g, Shape track, int x, int y, int w, int h, IMeter.Meter m) {
		double fw = (w * Utils.clip(m.value, 0, 100)) / 100.0;
		if (fw <= 0)
			return;
		Area a = new Area(track);
		a.intersect(new Area(new Rectangle2D.Double(x, y, fw, h)));
		g.setPaint(new GradientPaint(0, y, mix(m.c, Color.WHITE, 0.18), 0, y + h, mix(m.c, Color.BLACK, 0.22)));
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

	/** Three slanted lines in the corner that sizes the meter. */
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
