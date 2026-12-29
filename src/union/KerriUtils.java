package union;

import static haven.MCache.tileSize;
import haven.Config;
import haven.Coord;
import haven.GOut;
import haven.Gob;
import haven.IButton;
import haven.Resource;
import haven.UI;
import haven.INIFile.Pair;
import haven.Tex;
import haven.TexI;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;

public class KerriUtils {
	
	public static ArrayList<Integer> iObj = new ArrayList<Integer>(); //ignored objects list
	
	//clears object ignoring lis
	public static void clearOL() {
		iObj.clear();
	}
	
	//adds new object for ignoring
	public static void addOL(Gob obj) {
		if(obj != null) { 
			Integer newId = Integer.valueOf(obj.id);
			if(!iObj.contains(newId))
				iObj.add(newId);
			}
	}
	
	//minimap panel button curio
	public static void makeButtonSC() {
		new IButton(new Coord(140, 8), UI.getInstance().minimappanel,
				Resource.loadimg("gfx/hud/buttons/curiosityu"), Resource.loadimg("gfx/hud/buttons/curiosityd")) {
			//я в душе не ибу правильно ли это, я в яву не могу
			//оверрайд так через жопу подстанавливается автоматически, не ругайте меня, это хотябы вроде работает
			@Override
			public void setPushed(boolean pushed) {
				super.setPushed(Config.show_minimap_profits);
			}
			public void click() {
				Config.show_minimap_profits = !Config.show_minimap_profits;
				setPushed(Config.show_minimap_profits);
				UI.getInstance().slenhud.error("Show objects on minimap: "+Boolean.toString(Config.show_minimap_profits));
				Config.saveOptions();
			}
		}.tooltip = "Show different shit on minimap";
	}

	//minimap panel button other players
	public static void makeButtonOP() {
		new IButton(new Coord(160, 8), UI.getInstance().minimappanel, Resource.loadimg("gfx/hud/buttons/humanu"),
				Resource.loadimg("gfx/hud/buttons/humand")) {
			@Override
			public void setPushed(boolean pushed) {
				super.setPushed(Config.show_minimap_players);
			}
			public void click() {
				Config.show_minimap_players = !Config.show_minimap_players;
				setPushed(Config.show_minimap_players);
				UI.getInstance().slenhud.error("Show hearthlings on minimap: "+Boolean.toString(Config.show_minimap_players));
				Config.saveOptions();
			}
		}.tooltip = "Show other players on minimap";
	}
	
	//minimap panel button vision radius
	public static void makeButtonVR() {
		new IButton(new Coord(180, 8), UI.getInstance().minimappanel, Resource.loadimg("gfx/hud/buttons/radiusu"),
				Resource.loadimg("gfx/hud/buttons/radiusd")) {
			@Override
			public void setPushed(boolean pushed) {
				super.setPushed(Config.show_minimap_radius);
			}
			public void click() {

				Config.show_minimap_radius = !Config.show_minimap_radius;
				setPushed(Config.show_minimap_radius);
				UI.getInstance().slenhud.error("Show vision rect: "+Boolean.toString(Config.show_minimap_radius));
				Config.saveOptions();
			}
		}.tooltip = "Show vision radius on minimap";
	}
	
	//minimap panel buton object health
	public static void makeButtonOH() {
		new IButton(new Coord(200, 8), UI.getInstance().minimappanel, Resource.loadimg("gfx/hud/buttons/healthu"),
				Resource.loadimg("gfx/hud/buttons/healthd")) {
			@Override
			public void setPushed(boolean pushed) {
				super.setPushed(Config.show_gob_health);
			}
			public void click() {
				Config.show_gob_health = !Config.show_gob_health;
				setPushed(Config.show_gob_health);
				UI.getInstance().slenhud.error("Show objects health: "+Boolean.toString(Config.show_gob_health));
				Config.saveOptions();
			}
		}.tooltip = "Show objects health";
	}

	public static void drawPlayersAtMinimap(GOut g, Coord tc, Coord hsz) {
		if (UI.getInstance().minimap == null) return;
		synchronized (UI.getInstance().minimap.players) {
			for (Pair<Coord, Color> arg : UI.getInstance().minimap.players) {
				Coord ptc = arg.fst.div(tileSize).add(tc.inv()).add(hsz.div(2));

				int circleRadiusOuter = 5;
				int circleRadiusInner = 4;	// (a thin black ring round it, so a white dot shows on light ground)

				g.chcolor(Color.BLACK);
				g.fellipse(ptc, new Coord(circleRadiusOuter, circleRadiusOuter));
				g.chcolor(arg.snd);
				g.fellipse(ptc, new Coord(circleRadiusInner, circleRadiusInner));
				g.chcolor();
			}
		}
	}

	//draw profits at minimap
	/*
	 * The order minimap icons and dots are drawn in: further down the map last, so on top (as the
	 * world draws objects), then left to right. The lists they come from have no order of their own
	 * and are made afresh every frame, so overlapping icons used to swap places and flicker.
	 */
	private static final java.util.Comparator<Coord> BY_PLACE = new java.util.Comparator<Coord>() {
		public int compare(Coord a, Coord b) { return a.y != b.y ? (a.y < b.y ? -1 : 1) : (a.x < b.x ? -1 : (a.x > b.x ? 1 : 0)); }
	};

	public static void drawProfitMinimap(GOut g, Coord tc, Coord hsz) {
		if(UI.getInstance().minimap == null) return;
		java.util.List<Pair<Coord, Color>> dots;
		synchronized (UI.getInstance().minimap.profits) {
			dots = new java.util.ArrayList<Pair<Coord, Color>>(UI.getInstance().minimap.profits);
		}
		java.util.Collections.sort(dots, new java.util.Comparator<Pair<Coord, Color>>() {	// (a fixed order: see BY_PLACE)
			public int compare(Pair<Coord, Color> a, Pair<Coord, Color> b) { return BY_PLACE.compare(a.fst, b.fst); }
		});
		{
			for (Pair<Coord, Color> arg : dots) {
				Coord ptc = arg.fst.div(tileSize).add(tc.inv())
						.add(hsz.div(2));
				g.chcolor(Color.BLACK);
				g.fellipse(ptc, new Coord(5, 5));
				g.chcolor(arg.snd);
				g.fellipse(ptc, new Coord(4, 4));
				g.chcolor();
			}
		}
	}
	
	/* Minimap icons, made the way Ender makes them: a 20x20 circle in the highlight colour with a
	 * dark-grey edge, and the picture smoothly shrunk to fit 16px in the middle. Made once, then reused. */
	private static final java.util.Map<String, Tex> mmicons = new java.util.HashMap<String, Tex>();
	private static final java.util.Set<String> mmnoicon = new java.util.HashSet<String>();

	public static Tex mmicon(String res, Color col) {
		String key = res + "#" + col.getRGB();
		Tex t = mmicons.get(key);
		if (t != null || mmnoicon.contains(key)) return t;
		try {
			BufferedImage img = Resource.loadimg(res);
			if (img == null) throw new RuntimeException("no picture: " + res);
			BufferedImage icn = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = icn.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setColor(col);
			g.fillOval(0, 0, 19, 19);
			g.setColor(Color.DARK_GRAY);
			g.drawOval(0, 0, 19, 19);
			int w = img.getWidth(), h = img.getHeight();
			double k = 16.0 / Math.max(16, Math.max(w, h));
			int iw = (int) (w * k), ih = (int) (h * k);
			g.drawImage(img, 10 - iw / 2, 10 - ih / 2, iw, ih, null);
			g.dispose();
			t = new TexI(icn);
			mmicons.put(key, t);
		} catch (Exception e) {
			mmnoicon.add(key);	// one with no picture gets a plain dot, and is not tried again every frame
		}
		return t;
	}

	//draw herbs and animals at minimap
	public static void drawHerbsMinimap(GOut g, Coord tc, Coord hsz) {
		if(UI.getInstance().minimap == null) return;
		java.util.List<Pair<Coord, String>> icons;
		synchronized (UI.getInstance().minimap.hherbs) {
			icons = new java.util.ArrayList<Pair<Coord, String>>(UI.getInstance().minimap.hherbs);
		}
		java.util.Collections.sort(icons, new java.util.Comparator<Pair<Coord, String>>() {	// (a fixed order: see BY_PLACE)
			public int compare(Pair<Coord, String> a, Pair<Coord, String> b) {
				int c = BY_PLACE.compare(a.fst, b.fst);
				return c != 0 ? c : a.snd.compareTo(b.snd);
			}
		});
		{
			for (Pair<Coord, String> arg : icons) {
				Coord ptc = arg.fst.div(tileSize).add(tc.inv())
						.add(hsz.div(2));
				Color col = UI.getInstance().minimap.hcolors.get(arg.snd);
				if (col == null) col = Color.GRAY;
				Tex t = mmicon(arg.snd, col);
				if (t != null) {
					g.aimage(t, ptc, 0.5, 0.5);
				} else {
					g.chcolor(Color.BLACK);
					g.fellipse(ptc, new Coord(5, 5));
					g.chcolor(col);
					g.fellipse(ptc, new Coord(4, 4));
					g.chcolor();
				}
			}
		}
	}

	//draw vision square
	public static void drawVisSquare(GOut g, Coord tc, Coord hsz) {
		if(JSBotUtils.my().playerID == -1)
			return;
		if(UI.getInstance().minimap == null) return;
		Coord current; 
		if(JSBotUtils.getPlayerSelf() == null)
			current = new Coord(0, 0);
		else {
			if(JSBotUtils.getPlayerSelf() == null)
				current = new Coord(0, 0);
			else
				current = JSBotUtils.getPlayerSelf().position();
		}
		Coord ptc = current.div(tileSize).add(tc.inv()).add(hsz.div(2));
		g.chcolor(255, 255, 255, 64);
		g.frect(ptc.sub(60, 60), new Coord(121, 121));		// what the server shows us: 60 tiles to each side and our own
		g.chcolor();
	}
	
	public static boolean isTresspass(int s) {
		if(s==52465)
			return true;
		return false;
	}
	public static boolean isTheft(int s) {
		if(s==53185)
			return true;
		return false;
	}
	public static boolean isVandalism(int s) {
		if(s==62977)
			return true;
		return false;
	}
	public static boolean isAssault(int s) {
		if(s==53057)
			return true;
		return false;
	}
	public static boolean isBattery(int s) {
		if(s==62529)
			return true;
		return false;
	}
	public static boolean isMurder(int s) {
		if(s==32961)
			return true;
		return false;
	}

}
