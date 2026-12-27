package haven;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** A Scrollbar lying down, with min at the left end and max at the right one. */
public class HSlider extends Widget {
	private static final Tex chain = sideways(Resource.loadimg("gfx/hud/schain"));
	public int val;
	public final int min, max;
	private boolean drag = false;

	public HSlider(Coord c, int w, Widget parent, int min, int max, int val) {
		super(c, new Coord(w, Scrollbar.sflarp.sz().y), parent);
		this.min = min;
		this.max = max;
		this.val = val;
	}

	private static Tex sideways(BufferedImage img) {
		BufferedImage ret = TexI.mkbuf(new Coord(img.getHeight(), img.getWidth()));
		Graphics2D g = ret.createGraphics();
		g.translate(0, img.getWidth());
		g.rotate(-Math.PI / 2);
		g.drawImage(img, 0, 0, null);
		g.dispose();
		return (new TexI(ret));
	}

	public void draw(GOut g) {
		for (int x = 0; x < sz.x; x += chain.sz().x - 1)
			g.image(chain, new Coord(x, (sz.y - chain.sz().y) / 2));
		g.image(Scrollbar.sflarp, new Coord((sz.x - Scrollbar.sflarp.sz().x) * (val - min) / (max - min), 0));
	}

	public boolean mousedown(Coord c, int button) {
		if (button != 1)
			return (false);
		drag = true;
		ui.grabmouse(this);
		mousemove(c);
		return (true);
	}

	public void mousemove(Coord c) {
		if (drag) {
			int knob = Scrollbar.sflarp.sz().x;
			move(min + (int) Math.round((double) (c.x - knob / 2) / (sz.x - knob) * (max - min)));
		}
	}

	public boolean mouseup(Coord c, int button) {
		if ((button != 1) || !drag)
			return (false);
		drag = false;
		ui.grabmouse(null);
		return (true);
	}

	public boolean mousewheel(Coord c, int amount) {
		move(val - amount);		// wheel up is more
		return (true);
	}

	private void move(int to) {
		to = Utils.clip(to, min, max);
		if (to != val) {
			val = to;
			changed();
		}
	}

	public void changed() {
	}
}
