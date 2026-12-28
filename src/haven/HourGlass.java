package haven;

import java.awt.Color;

/** The progress bar of an action: a picture that the server steps from gfx/hud/prog/00 to /21. It is centred
 *  35% down the game window, with how far it is written on it. */
class HourGlass extends Img {
	private static final int LAST = 21;

	private String labelled;	// the picture the percentage was made for
	private Tex percent;

	HourGlass(Coord c, Tex img, Widget parent) {
		super(c, img, parent);
		place();
	}

	/* Instead of the server's position, which does not follow the size of the game window. */
	private void place() {
		Coord room = MainFrame.getInnerSize().sub(sz);
		c = new Coord(room.x / 2, (int) (room.y * 0.35)).sub(parent.rootpos());
	}

	public void update(long dt) {
		place();		// the game window may have been resized
		super.update(dt);
	}

	public void draw(GOut g) {
		super.draw(g);
		String name = textureName;
		if (!name.equals(labelled)) {
			int stage = Integer.parseInt(name.substring(name.lastIndexOf('/') + 1));
			if (percent != null)
				percent.dispose();
			percent = new TexI(Utils.outline2(Text.render((stage * 100 / LAST) + "%").img, Color.BLACK));
			labelled = name;
		}
		g.image(percent, new Coord((sz.x - percent.sz().x) / 2, 16 - percent.sz().y / 2));
	}

	/* Clicks on the bar are for what is under it. */
	public boolean mousedown(Coord c, int button) {
		return (false);
	}
}
