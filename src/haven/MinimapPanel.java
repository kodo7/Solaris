package haven;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

public class MinimapPanel extends Window {

	static final BufferedImage grip = Resource.loadimg("gfx/hud/gripbr");
	static final Coord gzsz = new Coord(16,17);
	static final Coord minsz = new Coord(164, 125);
	static final Coord bigsz = new Coord(465, 375);		// the large map, until it is resized
	private static final BufferedImage[] enlarge = sizeicon(false), restore = sizeicon(true);
	boolean rsm = false;
	MiniMap mm;
	IButton btncave;
	private final IButton btnmark;
	private final IButton btnsize;
	private final IButton btnfog;
	private boolean large;					// each of the two states has its own size and place
	private final BufferedImage markup = MapMarks.icon(false), markdown = MapMarks.icon(true);
	private final BufferedImage fogup = FogOfWar.icon(false), fogdown = FogOfWar.icon(true);

	/** Shows claims on the ground or not, as it was left (in windows.conf, for all accounts). */
	private class ClaimButton extends IButton {
		private final String key;
		private final int[] overlays;
		private boolean on = false;

		ClaimButton(Coord c, String pic, String tip, String key, int... overlays) {
			super(c, MinimapPanel.this, Resource.loadimg("gfx/hud/slen/" + pic), Resource.loadimg("gfx/hud/slen/" + pic + "d"));
			this.key = key;
			this.overlays = overlays;
			tooltip = tip;
			if (Boolean.parseBoolean(Config.window_props.getProperty(key)))
				toggle();
		}

		private void toggle() {
			BufferedImage tmp = down;
			down = up;
			up = tmp;
			hover = tmp;
			on = !on;
			if (on)
				ui.mapview.enol(overlays);
			else
				ui.mapview.disol(overlays);
			render();
		}

		public void click() {
			toggle();
			Config.setWindowOpt(key, on);
		}

		public Object tooltip(Coord c, boolean again) {	// (their pictures overlap: only over its own)
			return checkhit(c) ? super.tooltip(c, again) : null;
		}
	}

	public MinimapPanel(Coord c, Coord sz, Widget parent) {
		super(c, sz, parent, "Map");
		mrgn = Coord.z;
		fbtn.visible = true;
		cbtn.visible = false;
		new ClaimButton(new Coord(-3, -2), "dispauth", "Show Village Claims", "village_claims", 2, 3);
		new ClaimButton(new Coord(0, 4), "dispclaim", "Show Player Claims", "player_claims", 0, 1);

		ui.minimappanel = this;
		mm = new MiniMap(new Coord(0, 32), minsz, this, ui.mapview);

		new IButton(new Coord(43, 8), this, Resource.loadimg("gfx/hud/buttons/gridu"), Resource.loadimg("gfx/hud/buttons/gridd")) {
			public void click() {
				BufferedImage tmp = down;
				down = up;
				up = tmp;
				hover = tmp;
				mm.grid = !mm.grid;
			}
		}.tooltip = "Show minimap grid";

		new IButton(new Coord(62, 8), this, Resource.loadimg("gfx/hud/buttons/centeru"), Resource.loadimg("gfx/hud/buttons/centerd")) {
			public void click() {
				mm.recenter(true);
			}
		}.tooltip = "Focus minimap and character";

		btnmark = new IButton(new Coord(81, 8), this, markup, markdown) {
			public void click() {
				mm.mark(!mm.marking);
			}
		};
		btnmark.tooltip = "Place a marker: click here, then on the map";

		new IButton(new Coord(100, 8), this, MapIcons.icon(false), MapIcons.icon(true)) {
			public void click() {
				MapIcons.toggle(ui, MinimapPanel.this);
			}
		}.tooltip = "Choose the icons on the map";

		new IButton(new Coord(119, 12), this, Resource.loadimg("gfx/hud/charsh/plusup"), Resource.loadimg("gfx/hud/charsh/plusdown")) {
			public void click() {
				mm.setScale(mm.scale+1);
			}
		};

		new IButton(new Coord(132, 12), this, Resource.loadimg("gfx/hud/charsh/minusup"), Resource.loadimg("gfx/hud/charsh/minusdown")) {
			public void click() {
				mm.setScale(mm.scale-1);
			}
		};

		btncave = new IButton(new Coord(146, 11), this, Resource.loadimg("gfx/hud/buttons/saveu"), Resource.loadimg("gfx/hud/buttons/saved")) {
			public void click() {
				mm.saveCaveMaps();
			}
		};

		// shares the save button's place: that shows underground and indoors, where there is no fog
		btnfog = new IButton(new Coord(146, 8), this, fogup, fogdown) {
			public void click() {
				Config.minimap_fog = !Config.minimap_fog;
				Config.saveOptions();
			}
		};
		btnfog.tooltip = "Show fog of war";

		// in the title strip, next to the fold button: the button row is full
		btnsize = new IButton(Coord.z, this, enlarge[0], enlarge[1], enlarge[2]) {
			public void click() {
				togglesize();
			}

			public Object tooltip(Coord c, boolean again) {
				KeyBinding.Key key = KeyBinding.get("minimapSize").key();
				String tip = large ? "Small map" : "Large map";
				return key.equals(KeyBinding.Key.NONE) ? tip : tip + " (" + key + ")";
			}
		};

		large = Boolean.parseBoolean(Config.window_props.getProperty("minimap_large"));
		loadpos();

	}

	@Override
	protected boolean remembersPos() {
		return false;
	}

	/** The fold button's face with a square in place of its dash, or two squares for the way back. */
	private static BufferedImage[] sizeicon(boolean back) {
		BufferedImage[] ret = new BufferedImage[fbtni.length];
		for (int i = 0; i < ret.length; i++) {
			ret[i] = new BufferedImage(fbtni[i].getWidth(), fbtni[i].getHeight(), BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = ret[i].createGraphics();
			g.drawImage(fbtni[i], 0, 0, null);
			Color face = new Color(fbtni[i].getRGB(8, 9));
			Color ink = (i == 1) ? Color.LIGHT_GRAY : Color.WHITE;
			int y = (i == 1) ? 4 : 3;			// pressed in, as the dash is
			g.setColor(face);
			g.fillRect(5, 2, 9, 9);
			g.setColor(ink);
			if (back) {
				g.drawRect(8, y, 4, 4);
				g.setColor(face);
				g.fillRect(6, y + 2, 5, 5);
				g.setColor(ink);
				g.drawRect(6, y + 2, 4, 4);
			} else {
				g.drawRect(6, y, 6, 6);
				g.drawLine(6, y + 1, 12, y + 1);
			}
			g.dispose();
		}
		return ret;
	}

	private String prop(String name) {
		return large ? name + "_large" : name;
	}

	/** Gives the panel the size and place of the state it is in. */
	private void loadpos(){
		synchronized (Config.window_props) {
			mm.sz = new Coord(Config.window_props.getProperty(prop("minimap_sz"), (large ? bigsz : minsz).toString()));
			mm.sz.x = Math.max(minsz.x, mm.sz.x);		// the row of buttons needs that much
			pack();
			Coord def = new Coord(MainFrame.getInnerSize().x - sz.x, 7);
			c = new Coord(Config.window_props.getProperty(prop("minimap_pos"), def.toString()));
		}
		c = inside(c);		// the saved position may be outside by now
		if (large)
			fit();
		BufferedImage[] face = large ? restore : enlarge;
		btnsize.up = face[0];
		btnsize.down = face[1];
		btnsize.hover = face[2];
		btnsize.render();
	}

	private void savepos() {
		Config.setWindowOpt(prop("minimap_pos"), c.toString());
	}

	private void savesz() {
		Config.setWindowOpt(prop("minimap_sz"), mm.sz.toString());
	}

	/** Small map to large, or back. Not while folded, nor while the mouse has hold of the panel. */
	public void togglesize() {
		if (folded || dm || rsm)
			return;
		Coord at = c, was = sz;
		large = !large;
		Config.setWindowOpt("minimap_large", large);
		boolean first = large && Config.window_props.getProperty("minimap_sz_large") == null;
		loadpos();
		if (first) {		// it grows out of the screen corner that the small one is nearest
			Coord scr = MainFrame.getInnerSize();
			c = new Coord((2 * at.x + was.x > scr.x) ? at.x + was.x - sz.x : at.x,
					(2 * at.y + was.y > scr.y) ? at.y + was.y - sz.y : at.y);
			fit();
			savepos();
			savesz();
		}
	}

	/** Brings all of the panel into the game window, which may be smaller than when it was saved. */
	private void fit() {
		Coord scr = MainFrame.getInnerSize();
		Coord over = sz.sub(scr);
		if (over.x > 0 || over.y > 0) {
			mm.sz = new Coord(Math.max(minsz.x, mm.sz.x - Math.max(0, over.x)), Math.max(minsz.y, mm.sz.y - Math.max(0, over.y)));
			pack();
		}
		c = new Coord(Utils.clip(c.x, 0, scr.x - sz.x), Utils.clip(c.y, 0, scr.y - sz.y));
	}

	public void pack() {
		btnsize.c = Coord.z;		// it keeps to the right edge, so it must not count for the width
		super.pack();
	}

	protected void placecbtn() {
		fbtn.c = new Coord(wsz.x - 3 - Utils.imgsz(cbtni[0]).x, 3).add(mrgn.inv().add(wbox.tloff().inv()));
		if (btnsize != null)	// null while Window's constructor runs
			btnsize.c = new Coord(fbtn.c.x - 1 - btnsize.sz.x, fbtn.c.y);
	}

	public void draw(GOut g) {
		if (folded)
			mm.marking = false;
		BufferedImage now = mm.marking ? markdown : markup;
		if (btnmark.up != now) {				// stays pressed until the marker is placed
			btnmark.up = btnmark.hover = now;
			btnmark.render();
		}
		now = Config.minimap_fog ? fogdown : fogup;
		if (btnfog.up != now) {				// pressed while the fog is on, however it was switched
			btnfog.up = btnfog.hover = now;
			btnfog.render();
		}
		super.draw(g);
		btncave.visible = !folded && mm.isCave();
		btnfog.visible = !folded && !btncave.visible;
		if(!folded)
			g.image(grip, sz.sub(gzsz));
	}

	public boolean mousedown(Coord c, int button) {
		if(folded) {
			return super.mousedown(c, button);
		}
		parent.setfocus(this);
		raise();
		if (button == 1) {
			ui.grabmouse(this);
			doff = c;
			if(c.isect(sz.sub(gzsz), gzsz)) {
				rsm = true;
				return true;
			}
		}
		return super.mousedown(c, button);
	}

	public boolean mouseup(Coord c, int button) {
		if(moved){
			savepos();		// also after resizing: a large map pushed into the window stays where it is seen
		}
		if (rsm){
			ui.grabmouse(null);
			rsm = false;
			moved = false;
			savesz();
		} else {
			super.mouseup(c, button);
		}
		return (true);
	}

	public void mousemove(Coord c) {
		if (rsm){
			Coord d = c.sub(doff);
			Coord was = mm.sz;
			mm.sz = mm.sz.add(d);
			mm.sz.x = Math.max(minsz.x, mm.sz.x);
			mm.sz.y = Math.max(minsz.y, mm.sz.y);
			moved |= !mm.sz.equals(was);
			doff = c;
			pack();
		} else {
			super.mousemove(c);
		}
	}

	public boolean type(char key, java.awt.event.KeyEvent ev) {
		if(key == 27) {
			wdgmsg(fbtn, "click");
			return(true);
		}
		return(super.type(key, ev));
	}

}
