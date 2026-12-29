/*
 *  This file is part of the Haven & Hearth game client.
 *  Copyright (C) 2009 Fredrik Tolf <fredrik@dolda2000.com>, and
 *                     Björn Johannessen <johannessen.bjorn@gmail.com>
 *
 *  Redistribution and/or modification of this file is subject to the
 *  terms of the GNU Lesser General Public License, version 3, as
 *  published by the Free Software Foundation.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  Other parts of this source tree adhere to other copying
 *  rights. Please see the file `COPYING' in the root directory of the
 *  source tree for details.
 *
 *  A copy the GNU Lesser General Public License is distributed along
 *  with the source tree of which this file is a part in the file
 *  `doc/LPGL-3'. If it is missing for any reason, please see the Free
 *  Software Foundation's website at <http://www.fsf.org/>, or write
 *  to the Free Software Foundation, Inc., 59 Temple Place, Suite 330,
 *  Boston, MA 02111-1307 USA
 */

package haven;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Item extends Widget implements DTarget {
	static Coord shoff = new Coord(1, 3);
	static final Pattern patt = Pattern.compile("quality (\\d+) ",
			Pattern.CASE_INSENSITIVE);
	static final Pattern pattVal = Pattern.compile("\\(([0-9.]+)/([0-9.]+)",
			Pattern.CASE_INSENSITIVE);
	static Map<Integer, Tex> qmap;
	static Resource missing = Resource.load("gfx/invobjs/missing");
	static Color outcol = new Color(0, 0, 0, 255);
	public boolean isDragging = false;
	boolean fromHand = false;	// lifted by a hand key, not something that was picked up
	public int quality, q2;
	boolean hq;
	Coord doff;
	public String tooltip;
	public int num = -1;
	Indir<Resource> res;
	String curioStr = null;
	/* The Learning Ability the curiosity tooltip was worked out with: hovered with another, it is worked out again. */
	int curioExp = -1;
	Tex sh;
	Color olcol = null;
	// The liquid meters' colours: each liquid as it looks in its bucket picture (rennet, batter and ink:
	// their jar pictures), so the meter matches what is inside (our server: the user, 2026-12-14).
	static Color clrWater = new Color(0x31, 0x50, 0x96, 210);
	static Color clrWine = new Color(0x9c, 0x22, 0x31, 210);
	static Color clrHoney = new Color(0xde, 0x8f, 0x32, 210);
	static Color clrWort = new Color(0xb7, 0x5c, 0x23, 210);
	static final java.util.Map<String, Color> liquidColours = new java.util.HashMap<String, Color>();
	static {
		liquidColours.put("Water", clrWater);
		liquidColours.put("Seawater", new Color(0x62, 0xbe, 0xe6, 210));
		liquidColours.put("Milk", new Color(0xf2, 0xec, 0xc9, 210));
		liquidColours.put("Honey", clrHoney);
		liquidColours.put("Wine", clrWine);
		liquidColours.put("Grape Juice", new Color(0x94, 0x07, 0x36, 210));
		liquidColours.put("Vinegar", new Color(0x8d, 0x34, 0x2b, 210));
		liquidColours.put("Wort", clrWort);
		liquidColours.put("Weißbier", clrWort);
		liquidColours.put("Rennet", new Color(0xdf, 0xae, 0xa8, 210));
		liquidColours.put("Batter", new Color(0xc5, 0x88, 0x3d, 210));
		liquidColours.put("Ink", new Color(0x6b, 0x44, 0x99, 210));
	}

	/** The colour for what the tooltip says is inside ("Waterskin (1.5/3 l of Milk), quality 10"), or 'otherwise'. */
	Color liquidColour(Color otherwise) {
		try {
			int i = tooltip.indexOf(" l of ");
			if (i < 0) return otherwise;
			String rest = tooltip.substring(i + 6);
			int e = rest.indexOf(')');
			Color c = liquidColours.get((e >= 0 ? rest.substring(0, e) : rest).trim());
			return (c != null) ? c : otherwise;
		} catch (Exception e) { return otherwise; }
	}
	Tex mask = null;
	public int meter = 0;
	public double count_of_value = -1;
	public double count_of_maximum = -1;

	public static class ItemQualityComparator implements Comparator<Item> {
		int desc = -1;

		@Override
		public int compare(Item itema, Item itemb) {
			return desc * (itema.get_quality() - itemb.get_quality());
		}

		public ItemQualityComparator() {

		}

		public ItemQualityComparator(Boolean bdesc) {
			desc = (bdesc) ? 1 : -1;
		}
	}

	static {
		Widget.addtype("item", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				int res = (Integer) args[0];
				int q = (Integer) args[1];
				int num = -1;
				String tooltip = null;
				int ca = 3;
				Coord drag = null;
				if ((Integer) args[2] != 0)
					drag = (Coord) args[ca++];
				if (args.length > ca)
					tooltip = (String) args[ca++];
				if ((tooltip != null) && tooltip.equals(""))
					tooltip = null;
				if (args.length > ca)
					num = (Integer) args[ca++];
				Item item = new Item(c, res, q, parent, drag, num);
				item.settip(tooltip);
				return (item);
			}
		});
		missing.loadwait();
		qmap = new HashMap<Integer, Tex>();
	}

	public String GetResName() {
		if (res.get() != null)
			return res.get().name;
		else
			return "";
	}

	public int get_inner_quality() {
		return q2;
	}

	public int get_quality() {
		return (q2 > 0) ? q2 : quality;
	}

	public boolean isEatable() {
		String s = GetResName();
		if (s.indexOf("gfx/invobjs/bread") >= 0)
			return true;
		if (s.indexOf("gfx/invobjs/meat") >= 0)
			return true;
		if (s.indexOf("gfx/invobjs/mussel-boiled") >= 0)
			return true;
		return false;
	}

	public int coord_x() {
		return c.div(31).x;
	}

	public int coord_y() {
		return c.div(31).y;
	}

	public Coord coord() {
		return c.div(31);
	}

	public void settip(String t) {
		tooltip = t;
		q2 = -1;
		FEP = null;
		curioStr = null;
		if (tooltip != null) {
			try {
				Matcher m = patt.matcher(tooltip);
				while (m.find()) {
					q2 = Integer.parseInt(m.group(1));
				}
				Matcher valm = pattVal.matcher(tooltip);
				if (valm.find()) {
					count_of_value = Double.parseDouble(valm.group(1));
					count_of_maximum = Double.parseDouble(valm.group(2));
				}
			} catch (IllegalStateException e) {
				System.out.println(e.getMessage());
			}
		}
	}

	private void fixsize() {
		if (res.get() != null) {
			Tex tex = res.get().layer(Resource.imgc).tex();
			sz = tex.sz().add(shoff);
		} else {
			sz = new Coord(30, 30);
		}
	}

	public Coord size() {
		if (res.get() != null) {
			Tex tex = res.get().layer(Resource.imgc).tex();
			if(tex == null)
				return new Coord(1, 1);
			else
				return tex.sz().div(30);
		} else {
			return new Coord(1, 1);
		}
	}

	public void draw(GOut g) {
		final Resource ttres;
		if (res.get() == null) {
			sh = null;
			sz = new Coord(30, 30);
			g.image(missing.layer(Resource.imgc).tex(), Coord.z, sz);
			ttres = missing;
		} else {
			Tex tex = res.get().layer(Resource.imgc).tex();
			fixsize();
			if (isDragging) {
				g.chcolor(255, 255, 255, 128);
				g.image(tex, Coord.z);
				g.chcolor();
			} else {
				if (res.get().name.equals("gfx/invobjs/silkmoth")) {
					if (tooltip.contains("Female")) {
						g.chcolor(200, 100, 255, 255);
					} else if (tooltip.contains("Male")) {
						g.chcolor(100, 100, 255, 255);
					} else {
						g.chcolor();
					}
				}
				g.image(tex, Coord.z);
			}
			if (num >= 0) {
				g.aimage(getqtex(num), Coord.z, 0, 0);
			}
			if (meter > 0) {
				double a = ((double) meter) / 100.0;
				int r = (int) ((1 - a) * 255);
				int gr = (int) (a * 255);
				int b = 0;
				g.chcolor(r, gr, b, 255);
				g.frect(new Coord(sz.x - 5, (int) ((1 - a) * sz.y)), new Coord(
						5, (int) (a * sz.y)));
				g.chcolor();
			}
			int tq = (q2 > 0) ? q2 : quality;
			if (Config.showq && (tq > 0)) {
				tex = getqtex(tq);
				g.aimage(tex, sz.sub(1, 1), 1, 1);
			}
			ttres = res.get();
		}
		if (olcol != null) {
			Tex bg = ttres.layer(Resource.imgc).tex();
			if ((mask == null) && (bg instanceof TexI)) {
				mask = ((TexI) bg).mkmask();
			}
			if (mask != null) {
				g.chcolor(olcol);
				g.image(mask, Coord.z);
				g.chcolor();
			}
		}
		if(Config.flaskMeters){
			if (ttres.name.lastIndexOf("waterflask") > 0) {
				drawBar(g, 2, liquidColour(clrWater), 7);
			} else if (ttres.name.lastIndexOf("glass-winef") > 0) {
				drawBar(g, 0.2, liquidColour(clrWine), 7);
			} else if (ttres.name.lastIndexOf("bottle-winef") > 0) {
				drawBar(g, 0.6, liquidColour(clrWine), 7);
			} else if (ttres.name.lastIndexOf("bottle-wine-weißbier") > 0) {
				drawBar(g, 0.6, liquidColour(clrWort), 7);
			} else if (ttres.name.lastIndexOf("tankardf") > 0) {
				drawBar(g, 0.4, liquidColour(clrWine), 7);
			} else if (ttres.name.lastIndexOf("waterskin") > 0) {
				drawBar(g, 3, liquidColour(clrWater), 7);
			} else if (ttres.name.lastIndexOf("bucket-") > 0 || ttres.name.lastIndexOf("waterflask-") > 0) {
				Color clr;
				if (ttres.name.lastIndexOf("water") > 0)
					clr = clrWater;
				else if (ttres.name.lastIndexOf("wine") > 0 || ttres.name.lastIndexOf("vinegar") > 0 || ttres.name.lastIndexOf("grapejuice") > 0)
					clr = clrWine;
				else if (ttres.name.lastIndexOf("honey") > 0)
					clr = clrHoney;
				else if (ttres.name.lastIndexOf("wort") > 0 )
					clr = clrWort;
				else
					clr = Color.LIGHT_GRAY;

				drawBar(g, 10, liquidColour(clr), 10);
			}
		}
	}

	static Tex getqtex(int q){
		synchronized (qmap) {
			if(qmap.containsKey(q)){
				return qmap.get(q);
			} else {
				BufferedImage img = Text.render(Integer.toString(q)).img;
				img = Utils.outline2(img, outcol, true);
				Tex tex = new TexI(img);
				qmap.put(q, tex);
				return tex;
			}
		}
	}

	static Tex makesh(Resource res) {
		BufferedImage img = res.layer(Resource.imgc).img;
		Coord sz = Utils.imgsz(img);
		BufferedImage sh = new BufferedImage(sz.x, sz.y, BufferedImage.TYPE_INT_ARGB);
		for(int y = 0; y < sz.y; y++) {
			for(int x = 0; x < sz.x; x++) {
				long c = img.getRGB(x, y) & 0x00000000ffffffffL;
				int a = (int)((c & 0xff000000) >> 24);
				sh.setRGB(x, y, (a / 2) << 24);
			}
		}
		return(new TexI(sh));
	}

	/* The item's plain name for looking it up in fep.conf and curio.conf: the first line of
	 * the name the server sends (armour sends "Plate Armor" and then its armour class under
	 * it), or the picture's own name if the server sent none. */
	String lookupName() {
		if (this.tooltip != null) {
			int nl = this.tooltip.indexOf('\n');
			return nl < 0 ? this.tooltip : this.tooltip.substring(0, nl);
		}
		Resource res = this.res.get();
		if ((res != null) && (res.layer(Resource.tooltip) != null))
			return res.layer(Resource.tooltip).t;
		return null;
	}

	/* The character's Learning Ability now (100 if not known yet). */
	private int currentExp() {
		try {
			return ui.sess.glob.cattr.get("expmod").comp;
		} catch (Exception e) {
			return 100;
		}
	}

	/* Curiosity info for the tooltip (as the Ender client): its LP at this quality and the
	 * character's learning ability, its attention, and the study time left. */
	private void calcCurio() {
		String name = lookupName();
		if (name == null)
			return;
		Config.CuriosityStat cs = Config.CurioMap.get(name);
		if (cs == null)
			return;
		curio_stat = cs;
		if (curios == null) {
			curios = new ender.CurioInfo();
			curios.LP = (int) Math.round(cs.baseLP);
			curios.weight = cs.attention;
			curios.time = cs.studyTime;
		}
		int expmod = currentExp();
		curioExp = expmod;
		int lp = (int) (cs.baseLP * qmult * expmod / 100);
		int time = cs.studyTime * (100 - Math.max(0, meter)) / 100;
		if (cs.baseLP <= 0) {   // not a curio: how long it takes to make (Loontick's file)
			curioStr = String.format("\nTakes: %dh %2dm", cs.studyTime / 60, cs.studyTime % 60);
		} else {
			/* LP per hour of study, and that per point of attention (both over the whole study time) */
			double lph = cs.studyTime > 0 ? lp * 60.0 / cs.studyTime : 0;
			double lpwh = cs.attention > 0 ? lph / cs.attention : 0;
			curioStr = String.format("\nLP: %d, Weight: %d\nStudy time: %dh %2dm\nLP/Hr: %.1f, LP/Wt/Hr: %.1f", lp, cs.attention, time / 60, time % 60, lph, lpwh);
		}
		shorttip = longtip = null;
	}

	public String name() {
		if (this.tooltip != null)
			return (this.tooltip);
		Resource res = this.res.get();
		if ((res != null) && (res.layer(Resource.tooltip) != null)) {
			return res.layer(Resource.tooltip).t;
		}
		return null;
	}

	public double qmult;
	private String FEP = null;

	/** The name under which the item is in fep.conf, or null. */
	private String fepName() {
		String name = this.lookupName();
		if (name == null)
			return null;
		if (name.equals("Ring of Brodgar")) {
			String rn = this.GetResName();
			if (rn.equals("gfx/invobjs/bread-brodgar")) {
				name = "Ring of Brodgar (Baking)";
			} else if (rn.equals("gfx/invobjs/feast-rob")) {
				name = "Ring of Brodgar (Seafood)";
			}
		}
		return name.toLowerCase();
	}

	/** The name by which a food is remembered, or null if the item has no name yet. */
	String foodName() {
		return this.fepName();
	}

	/** What fep.conf says about the item, for quality 10, or null. */
	Map<String, Float> fepBase() {
		String name = this.fepName();
		return name == null ? null : (Map<String, Float>)Config.FEPMap.get(name);
	}

	private void calcFEP() {
		Map<String, Float> fep;
		String name = fepName();
		double weapon = 1;
		if(name == null){return;}
		boolean isItem = false;
		if((fep = Config.FEPMap.get(name)) != null){
			if(fep.containsKey("isItem")){
				isItem = true;
			}
			FEP = "\n";
			for(String key:fep.keySet()){
				double k = fep.get(key);
				float val = (float)(k*qmult);
				boolean hunger = false;
				if(key.equals("HUNGER")){
					val = fep.get(key);
					hunger = true;
				}
				if(key.equals("isItem")){continue;}

				// (weapons only: the "@" lines of fep.conf. A food's name may hold "sword" or "bow" too:
				// Roasted Swordfish showed its FEPs at the sword's damage formula; the user, 2026-12-28)
				if(isItem && (name.contains("sword") || name.contains("axe"))){
					int str = ui.sess.glob.cattr.get("str").comp;
					double marsh = 1 + (((double)ui.sess.glob.cattr.get("martial").comp * 4) / 100);
					weapon = Math.sqrt(Math.sqrt((double)quality * (double)str)/10) * marsh;
					val = (float)(weapon * k);
				}else if(isItem && (name.contains("bow") || name.contains("sling"))){
					double marsh = 1 + (((double)ui.sess.glob.cattr.get("martial").comp * 4) / 100);
					val = (float)(marsh * val);
				}

				if(isItem || hunger){
					val = (float) Math.floor(val);
					FEP += String.format("%s:%.0f ", key, val);
				} else {
					FEP += String.format("%s:%.1f ", key, val);
				}
			}
			shorttip = longtip = null;
		}
	}

	public String shorttip() {
		if(this.tooltip != null)
			return(this.tooltip);
		Resource res = this.res.get();
		if((res != null) && (res.layer(Resource.tooltip) != null)) {
			String tt = res.layer(Resource.tooltip).t;
			if(tt != null) {
				if(quality > 0) {
					tt = tt + ", quality " + quality;
					if(hq)
						tt = tt + "+";
				}
				return(tt);
			}
		}
		return(null);
	}

	long hoverstart;
	Text shorttip = null, longtip = null;

	/** The server's tooltip text (Loontick: the script command item.tooltip()). */
	public String tooltip() {
		return (this.tooltip);
	}

	public Object tooltip(Coord c, boolean again) {
		ui.hoverItem = this;
		long now = System.currentTimeMillis();
		if(!again)
			hoverstart = now;
		Resource res = this.res.get();
		Resource.Pagina pg = (res!=null)?res.layer(Resource.pagina):null;
		if (FEP == null)
			calcFEP();
		if ((curioStr == null) || ((curio_stat != null) && (curioExp != currentExp())))
			calcCurio();   /* (Learning Ability changed, a Pearl Necklace put on or off: the LP shown follows it) */
		if(((now - hoverstart) < 500)||(pg == null)) {
			if(shorttip == null) {
				String tt = shorttip();
				if(tt != null) {
					tt = RichText.Parser.quote(tt);
					if(meter > 0) {
						tt = tt + " (" + meter + "%)";
					}
					if(FEP != null){
						tt += FEP;
					}
					if(curioStr != null){
						tt += curioStr;
					}
					shorttip = RichText.render(tt, 200);
				}
			}
			return(shorttip);
		} else {
			if((longtip == null) && (res != null)) {
				String tip = shorttip();
				if(tip == null)
					return(null);
				String tt = RichText.Parser.quote(tip);
				if(meter > 0) {
					tt = tt + " (" + meter + "%)";
				}
				if(FEP != null){
					tt += FEP;
				}
				if(curioStr != null){
					tt += curioStr;
				}
				if(pg != null)
					tt += "\n\n" + pg.text;
				longtip = RichText.render(tt, 200);
			}
			return(longtip);
		}
	}
	
	public static String min2hours(int minutes) {
		String ret = "";
		int h = (int)(minutes / 60);
		int m = minutes - h * 60;
		if (h > 0) ret += h + "h ";
		ret += m + "min";
		return ret;
	}

	private String shrtTip() {
		String tt = shorttip();
		if (tt != null) {
			tt = RichText.Parser.quote(tt);
			if (meter > 0) {
				tt = tt + " (" + meter + "%)";
			}
			if (FEP != null) {
				tt += FEP;
			}
			if (curio_stat != null && qmult > 0) {
				if(UI.getInstance().wnd_char != null)
					tt += "\nLP: $col[205,205,0]{" + Math.round(curio_stat.baseLP * qmult * UI.getInstance().wnd_char.getExpMode()) + "}";
				if (meter > 0) {
					double time = (double)meter / 100;
					tt += " in " + min2hours(curio_stat.studyTime - (int)(curio_stat.studyTime * time));
				}
				tt += " Att: " + curio_stat.attention;
			}
		}
		return tt;
	}

	private String lngTip() {
		String tt = shrtTip();
		if (tt != null) {
			tt += "\nResource: " + GetResName();
		}
		return tt;
	}

	private void resettt() {
		shorttip = null;
		longtip = null;
	}

	private void decq(int q) {
		if (q < 0) {
			this.quality = q;
			hq = false;
		} else {
			int fl = (q & 0xff000000) >> 24;
			this.quality = (q & 0xffffff);
			hq = ((fl & 1) != 0);
		}
	}

	public Config.CuriosityStat curio_stat = null;
	/** The same curio numbers in the shape Loontick's scripts read (item.iscurio(), basecurioLP()...). */
	public ender.CurioInfo curios = null;

	public Item(Coord c, Indir<Resource> res, int q, Widget parent, Coord drag,
			int num) {
		super(c, Coord.z, parent);
		this.res = res;
		decq(q);
		fixsize();
		this.num = num;
		if (drag == null) {
			isDragging = false;
		} else {
			isDragging = true;
			doff = drag;
			this.c = ui.mc.add(doff.inv());
			if (!ui.hands.lifted(this))	// a leech going down leaves the mouse grab be (held walk, window drag)
				ui.grabmouse(this);
		}
		qmult = Math.sqrt((double) q / 10);
		calcFEP();
		calcCurio();
	}

	public Item(Coord c, int res, int q, Widget parent, Coord drag, int num) {
		this(c, parent.ui.sess.getres(res), q, parent, drag, num);
	}

	public Item(Coord c, Indir<Resource> res, int q, Widget parent, Coord drag) {
		this(c, res, q, parent, drag, -1);
	}

	public Item(Coord c, int res, int q, Widget parent, Coord drag) {
		this(c, parent.ui.sess.getres(res), q, parent, drag);
	}

	public boolean dropon(Widget w, Coord c) {
		for (Widget wdg = w.lchild; wdg != null; wdg = wdg.prev) {
			if (wdg == this || !wdg.visible)	// a hidden window must not catch what is clicked
				continue;
			Coord cc = w.xlate(wdg.c, true);
			if (c.isect(cc, (wdg.hsz == null) ? wdg.sz : wdg.hsz)) {
				if (dropon(wdg, c.add(cc.inv())))
					return (true);
			}
		}
		if (w instanceof DTarget) {
			if (((DTarget) w).drop(c, c.add(doff.inv())))
				return (true);
		}
		if (w instanceof DTarget2) {
			if (((DTarget2) w).drop(c, c.add(doff.inv()), this))
				return (true);
		}
		return (false);
	}

	public boolean interact(Widget w, Coord c) {
		for (Widget wdg = w.lchild; wdg != null; wdg = wdg.prev) {
			if (wdg == this || !wdg.visible)
				continue;
			Coord cc = w.xlate(wdg.c, true);
			if (c.isect(cc, (wdg.hsz == null) ? wdg.sz : wdg.hsz)) {
				if (interact(wdg, c.add(cc.inv())))
					return (true);
			}
		}
		if (w instanceof DTarget) {
			if (((DTarget) w).iteminteract(c, c.add(doff.inv())))
				return (true);
		}
		if (w instanceof DTarget2) {
			if (((DTarget2) w).iteminteract(c, this))
				return (true);
		}
		return (false);
	}

	public void chres(Indir<Resource> res, int q) {
		this.res = res;
		sh = null;
		decq(q);
	}

	public void uimsg(String name, Object... args) {
		if (name == "num") {
			num = (Integer) args[0];
		} else if (name == "chres") {
			chres(ui.sess.getres((Integer) args[0]), (Integer) args[1]);
			resettt();
		} else if (name == "color") {
			olcol = (Color) args[0];
		} else if (name == "tt") {
			if ((args.length > 0) && (((String) args[0]).length() > 0))
				settip((String) args[0]);
			else
				settip(null);
			resettt();
		} else if (name == "meter") {
			meter = (Integer) args[0];
			shorttip = null;
			longtip = null;
			curioStr = null;
		}
	}

	public boolean mousedown(Coord c, int button) {
		if (!isDragging) {
			// Loontick's item clicks: Shift = move, Ctrl = drop, Alt = move all of that kind best first,
			// Alt+Right = all of that kind worst first, Ctrl+Alt+Right = drop all of that kind.
			if(button == 1) {
				if(ui.modflags() == 1){
					wdgmsg("transfer", c);
				}else if(ui.modflags() == 2){
					wdgmsg("drop", c);
				}else if(ui.modflags() == 4){
					wdgmsg("transfer_such_all_ql", GetResName());
				}else{
					wdgmsg("take", c);
				}
				return(true);
			}else if(button == 3){
				RepeatOption.end();
				if(ui.modflags() == 4){
					wdgmsg("transfer_such_all_qldesc", GetResName());
				}else if(ui.modflags() == 6){
					wdgmsg("drop_such_all", GetResName());
				}else{
					ui.firstOption.click(false);
					if(RepeatOption.wants(ui, this))
						RepeatOption.watch(ui, this);
					wdgmsg("iact", c);
				}
				return(true);
			}
		} else {
			if (button == 1) {
				dropon(parent, c.add(this.c));
			} else if (button == 3) {
				ui.firstOption.forget();
				interact(parent, c.add(this.c));
			}
			return (true);
		}
		return (false);
	}

	public void mousemove(Coord c) {
		if (isDragging)
			this.c = this.c.add(c.add(doff.inv()));
	}

	public boolean drop(Coord cc, Coord ul) {
		return (false);
	}

	public boolean iteminteract(Coord cc, Coord ul) {
		wdgmsg("itemact", ui.modflags());
		return (true);
	}

	private void drawBar(GOut g, double capacity, Color clr, int width) {
		try {
			String valStr = tooltip.substring(tooltip.indexOf('(')+1, tooltip.indexOf('/'));
			double val = Double.parseDouble(valStr);
			int h = (int)(val/capacity*sz.y);
			g.chcolor(clr);
			int barH = h-shoff.y;
			g.frect(new Coord(0, sz.y-h), new Coord(width, barH < 0 ? 0 : barH));
			g.chcolor();
		} catch (Exception e) {} // fail silently.
	}
}
