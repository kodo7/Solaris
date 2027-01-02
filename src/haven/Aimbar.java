package haven;

import java.awt.image.BufferedImage;

/**
 * The bar that fills while we aim a bow or a sling. The server makes one each time and takes it away when the aiming
 * ends. Until the player moves it (see HudBar) it is in the middle of the window, under our character.
 */
public class Aimbar extends HudBar {
	private static final int FULL = 10000;			// what the server sends for a perfect aim
	private static final Coord OLDSZ = new Coord(51, 155);

	static {
		Widget.addtype("ui/aim", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				return (new Aimbar(c, parent));
			}
		});
	}

	private final Resource old = Resource.load("ui/aim");	// the pictures of the old bar
	private volatile int val;				// set by the network thread
	private int shown;					// the one that is drawn

	public Aimbar(Coord c, Widget parent) {
		super(c, parent);
		update(0);			// so that it is never drawn at the server's place first
	}

	String key() {
		return "aimbar";
	}

	/** Under the character, as an unlocked bar would catch the clicks meant for what is beneath it. */
	Coord spot() {
		Coord wnd = MainFrame.getInnerSize();
		return new Coord((wnd.x - DEFSZ.x) / 2, (wnd.y * 3) / 4).sub(parent.rootpos());
	}

	BufferedImage render(boolean lit) {
		shown = val;
		return HudArt.aim(sz, shown / (double) FULL, lit);
	}

	public void update(long dt) {
		super.update(dt);
		if (!HudArt.sameAim(sz, shown / (double) FULL, val / (double) FULL))
			stale = true;
	}

	Coord oldSize() {
		return OLDSZ;
	}

	/** The server's place is the middle of the old bar. It has nothing to do with the portrait. */
	Coord oldSpot() {
		return home.sub(OLDSZ.div(2));
	}

	void drawOld(GOut g) {
		if (old.loading)
			return;
		Resource.Image bg = null, fg = null;
		for (Resource.Image img : old.layers(Resource.imgc)) {
			if (img.id == 0)
				bg = img;
			else if (img.id == 1)
				fg = img;
		}
		if ((bg == null) || (fg == null))
			return;
		g.image(bg.tex(), bg.o);
		int off = ((FULL - val) * fg.sz.y) / FULL;		// it fills from the bottom up
		g.image(fg.tex(), fg.o, fg.o.add(0, off), fg.sz.add(0, -off));
	}

	public void uimsg(String msg, Object... args) {
		if (msg == "aim")
			val = Utils.clip((Integer) args[0], 0, FULL);
		else
			super.uimsg(msg, args);
	}
}
