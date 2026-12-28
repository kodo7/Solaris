package haven;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The party on the minimap: a small cross in the member's colour with a dark outline, over everything else. For a
 * member who is further away an arrow at the edge of the map shows the direction.
 */
class PartyMarks {
	private static final int SIZE = 12, ARROW = 22, TURNS = 32;
	private static final Map<String, Tex> pictures = new HashMap<String, Tex>();

	static void draw(GOut g, MiniMap map, MapView mv) {
		List<Party.Member> all;
		synchronized (mv.glob.party.memb) {
			all = new ArrayList<Party.Member>(mv.glob.party.memb.values());
		}
		int size = (int) Math.round(SIZE * Math.max(1, map.getScale()));
		for (Party.Member m : all) {
			Coord c = m.getc();
			if (c == null) continue;
			Coord at = map.spot(c.div(MCache.tileSize));
			if (at.x >= 0 && at.y >= 0 && at.x < map.sz.x && at.y < map.sz.y) {
				g.aimage(picture(m.col, size, -1), at, 0.5, 0.5);
			} else if (m.gobid != mv.playergob) {
				Coord mid = map.sz.div(2);
				double a = Math.atan2(at.y - mid.y, at.x - mid.x);
				int turn = (int) Math.round(a / (2 * Math.PI) * TURNS + TURNS) % TURNS;
				g.aimage(picture(m.col, ARROW, turn), edge(mid, at, map.sz, ARROW / 2 + 1), 0.5, 0.5);
			}
		}
	}

	/** Where the line from mid to a point outside leaves the map, this far from its edge. */
	static Coord edge(Coord mid, Coord to, Coord sz, int margin) {
		double x = to.x - mid.x, y = to.y - mid.y;
		double k = Math.min(x == 0 ? 1e9 : Math.max(1, sz.x / 2 - margin) / Math.abs(x), y == 0 ? 1e9 : Math.max(1, sz.y / 2 - margin) / Math.abs(y));
		return new Coord(mid.x + (int) Math.round(x * k), mid.y + (int) Math.round(y * k));
	}

	/** turn: -1 the cross, from 0 an arrow in that direction (clockwise from the right). */
	private static Tex picture(Color col, int size, int turn) {
		String key = (col.getRGB() & 0xffffff) + " " + size + " " + turn;
		Tex t = pictures.get(key);
		if (t == null) pictures.put(key, t = new TexI(paint(col, size, turn)));
		return t;
	}

	static BufferedImage paint(Color col, int size, int turn) {
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		col = new Color(col.getRGB() & 0xffffff);
		if (turn < 0) {
			g.scale(size / 12.0, size / 12.0);
			cross(g, Color.BLACK, 4.6f);
			cross(g, col, 2.6f);
		} else {
			g.translate(size / 2.0, size / 2.0);
			g.scale(size / 20.0, size / 20.0);
			g.rotate(2 * Math.PI * turn / TURNS);
			arrow(g, col);
		}
		g.dispose();
		return img;
	}

	private static void arrow(Graphics2D g, Color col) {
		Path2D p = new Path2D.Double();
		p.moveTo(6.5, 0);
		p.lineTo(-5, -6);
		p.lineTo(-2.5, 0);
		p.lineTo(-5, 6);
		p.closePath();
		g.setColor(Color.BLACK);
		g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(p);
		g.setColor(Color.WHITE);
		g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(p);
		g.setColor(col);
		g.fill(p);
	}

	private static void cross(Graphics2D g, Color col, float width) {
		g.setColor(col);
		g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(new Line2D.Double(2.8, 2.8, 9.2, 9.2));
		g.draw(new Line2D.Double(9.2, 2.8, 2.8, 9.2));
	}
}
