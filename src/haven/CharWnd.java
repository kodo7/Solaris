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

import haven.Text.Foundry;

import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.awt.font.TextAttribute;
import java.util.*;

public class CharWnd extends Window {
	Widget cattr, skill, belief;
	public Worship ancw;
	Label cost, skcost;
	Label explbl;
	int exp;
	int btime = 0;
	/** Loontick's belief auto-sliders: Shift/Ctrl/Alt-click a belief arrow to set a target; each time the belief timer runs out, one step is pushed. */
	Label sliders, slidersShift, slidersCtrl, slidersShiftCtrl, slidersAlt;
	ArrayList<sliderClass> autoSlide = new ArrayList<sliderClass>();
	SkillList psk, nsk;
	SkillInfo ski;
	/** What there is once per account. */
	public static class Mine {
		public ArrayList<SCapVal> sCaps = new ArrayList<SCapVal>();
		public FoodMeter foodm;
		public Study study;
		Map<String, Attr> attrs = new TreeMap<String, Attr>();
	}

	public static Mine my() {
		return Account.here().own(Mine.class);
	}
	public static final Tex missing = Resource.loadtex("gfx/invobjs/missing");
	public static final Tex foodmimg = Resource.loadtex("gfx/hud/charsh/foodm");
	public static final Color debuff = new Color(255, 128, 128);
	public static final Color buff = new Color(128, 255, 128);
	public static final RichText.Foundry skbodfnd = new RichText.Foundry(
			TextAttribute.FAMILY, "SansSerif", TextAttribute.SIZE, 9);
	public static final Tex btimeoff = Resource
			.loadtex("gfx/hud/charsh/shieldgray");
	public static final Tex btimeon = Resource.loadtex("gfx/hud/charsh/shield");
	public static final Tex nmeter = Resource
			.loadtex("gfx/hud/charsh/numenmeter");
	public static final Tex ancestors = Resource
			.loadtex("gfx/hud/charsh/ancestors");
	/** In windows.conf: was the mini study window open? It opens again at the next login. */
	private static final String STUDY_OPEN = "ministudy_open";

	public HashMap<String, Belief> beliefs = null;

	static {
		Widget.addtype("chr", new WidgetFactory() {
			public Widget create(Coord c, Widget parent, Object[] args) {
				int studyid = -1;
				if (args.length > 0)
					studyid = (Integer) args[0];
				return (new CharWnd(c, parent, studyid));
			}
		});
	}

	class Attr implements Observer {
		String nm;
		Glob.CAttr attr;

		Attr(String nm) {
			this.nm = nm;
			attr = ui.sess.glob.cattr.get(nm);
			my().attrs.put(nm, this);
			attr.addObserver(this);
		}

		public void update() {
		}

		public void update(Observable attrslen, Object uudata) {
			update();
		}

		private void destroy() {
			attr.deleteObserver(this);
		}
	}

	public class Belief extends Attr {
		boolean inv;
		Img flarper;
		int lx;
		final Tex slider = Resource.loadtex("gfx/hud/charsh/bslider");
		final Tex flarp = Resource.loadtex("gfx/hud/sflarp");
		final IButton lb, rb;
		final BufferedImage lbu = Resource.loadimg("gfx/hud/charsh/leftup");
		final BufferedImage lbd = Resource.loadimg("gfx/hud/charsh/leftdown");
		final BufferedImage lbg = Resource.loadimg("gfx/hud/charsh/leftgrey");
		final BufferedImage rbu = Resource.loadimg("gfx/hud/charsh/rightup");
		final BufferedImage rbd = Resource.loadimg("gfx/hud/charsh/rightdown");
		final BufferedImage rbg = Resource.loadimg("gfx/hud/charsh/rightgrey");

		Belief(String nm, String left, String right, boolean inv, int x, int y) {
			super(nm);
			this.inv = inv;
			lx = x;
			Label lbl = new Label(new Coord(x, y), belief, String.format(
					"%s / %s", Utils.titlecase(left), Utils.titlecase(right)));
			lbl.c = new Coord(72 + x - (lbl.sz.x / 2), y);
			y += 15;
			new Img(new Coord(x, y),
					Resource.loadtex("gfx/hud/charsh/" + left), belief);
			lb = new IButton(new Coord(x + 16, y), belief, lbu, lbd) {
				public void click() {
					buy(-1);
				}
			};
			new Img(new Coord(x + 32, y + 4), slider, belief);
			rb = new IButton(new Coord(x + 112, y), belief, rbu, rbd) {
				public void click() {
					buy(1);
				}
			};
			new Img(new Coord(x + 128, y), Resource.loadtex("gfx/hud/charsh/"
					+ right), belief);
			flarper = new Img(new Coord(0, y + 2), flarp, belief);
			update();
		}

		public int getval() {
			int val = attr.comp;
			if (inv)
				val = -val;
			return val;
		}

		public void buy(int ch) {
			if (inv)
				ch = -ch;
			if (ui.modflags() != 0) {	// (Loontick) Shift/Ctrl/Alt-click: an auto-slider target
				addSlider(ui.modflags(), nm, ch);
				return;
			}
			CharWnd.this.wdgmsg("believe", nm, ch);
		}

		public void update() {
			int val = attr.comp;
			if (inv)
				val = -val;
			flarper.c = new Coord((7 * (val + 5)) + 31 + lx, flarper.c.y);
			if (btime > 0) {
				lb.up = lbg;
				lb.down = lbg;
				rb.up = rbg;
				rb.down = rbg;
			} else {
				lb.up = lbu;
				lb.down = lbd;
				rb.up = rbu;
				rb.down = rbd;
			}
			lb.render();
			rb.render();
		}
	}

	class NAttr extends Attr {
		Label lbl, mod;

		NAttr(String nm, int x, int y) {
			super(nm);
			this.lbl = new Label(new Coord(x, y), cattr, "0");
			this.mod = new Label(new Coord(x + 30, y), cattr, "");
			update();
		}

		/** The base value, and next to it the value with bonuses if that differs. */
		void values(int base, int total) {
			lbl.settext(Integer.toString(base));
			lbl.setcolor(Color.WHITE);
			mod.settext((total == base) ? "" : Integer.toString(total));
			mod.setcolor((total > base) ? buff : debuff);
			String tip = null;
			if (total > base)
				tip = String.format("%d + %d", base, total - base);
			else if (total < base)
				tip = String.format("%d - %d", base, base - total);
			lbl.tooltip = mod.tooltip = tip;
		}

		public void update() {
			values(attr.base, attr.comp);
			if ((nm == "intel") && my().study != null) {
				my().study.setattnlimit(attr.comp);
			}
			for (int i = 0; i < my().sCaps.size(); i++) {
				SCapVal scap = my().sCaps.get(i);
				if (scap != null) {
					scap.update();
				}
			}
		}
	}

	private void updexp() {
		int cost = 0;
		for (Attr attr : my().attrs.values()) {
			if (attr instanceof SAttr)
				cost += ((SAttr) attr).cost;
		}
		this.cost.settext(Integer.toString(cost));
		this.explbl.settext(Integer.toString(exp));
		if (cost > exp)
			this.cost.setcolor(new Color(255, 128, 128));
		else
			this.cost.setcolor(new Color(255, 255, 255));
	}

	class SAttr extends NAttr {
		IButton minus, plus;
		int tvalb, tvalc;
		int cost;

		SAttr(String nm, int x, int y) {
			super(nm, x, y);
			tvalb = attr.base;
			tvalc = attr.comp;
			minus = new IButton(new Coord(x + 60, y), cattr,
					Resource.loadimg("gfx/hud/charsh/minusup"),
					Resource.loadimg("gfx/hud/charsh/minusdown")) {
				public void click() {
					dec();
					upd();
				}

				public boolean mousewheel(Coord c, int a) {
					if (a < 0)
						inc();
					else
						dec();
					upd();
					return (true);
				}
			};
			plus = new IButton(new Coord(x + 75, y), cattr,
					Resource.loadimg("gfx/hud/charsh/plusup"),
					Resource.loadimg("gfx/hud/charsh/plusdown")) {
				public void click() {
					inc();
					upd();
				}

				public boolean mousewheel(Coord c, int a) {
					if (a < 0)
						inc();
					else
						dec();
					upd();
					return (true);
				}
			};
		}

		void upd() {
			values(tvalb, tvalc);
			if (tvalb > attr.base) {
				Color raised = new Color(128, 128, 255);
				lbl.setcolor(raised);
				mod.setcolor(raised);
				lbl.tooltip = mod.tooltip = String.format("%d", attr.base);
			}
			updexp();
		}

		boolean inc() {
			int k;
			int n;
			if (ui.modctrl) {
				k = 2 * attr.base + 1;
				n = (int) ((Math.sqrt(k * k + 2 * exp / 25) - k) / 2);
				tvalb = attr.base + n;
				tvalc = attr.comp + n;
				cost = 50 * (k + n) * n;
			} else if (ui.modshift) {
				k = 2 * tvalb + 1;
				n = 10;
				tvalb += n;
				tvalc += n;
				cost += 50 * (k + n) * n;
			} else {
				tvalb++;
				tvalc++;
				cost += tvalb * 100;
			}
			return (true);
		}

		boolean dec() {
			if (tvalb > attr.base) {
				if (ui.modctrl) {
					tvalb = attr.base;
					tvalc = attr.comp;
					cost = 0;
				} else if (ui.modshift) {
					int n = Math.min(10, tvalb - attr.base);
					tvalb -= n;
					tvalc -= n;
					int k = 2 * tvalb + 1;
					cost -= 50 * (k + n) * n;
				} else {
					cost -= tvalb * 100;
					tvalb--;
					tvalc--;
				}
				return (true);
			}
			return (false);
		}

		public void update() {
			super.update();
			tvalb = attr.base;
			tvalc = attr.comp;
			cost = 0;
			upd();
		}
	}

	/* A formula row under the food bar (as Loontick's client): "Perc \u00d7 Expl: 252". The
	 * stats multiplied, and the square root of two or the cube root of three when 'root' is
	 * set, rounded down. One number, green or red when buffs change it, the value without
	 * them when hovered over. */
	class SCapVal {
		String[] as;
		boolean root;
		Label lbl;

		public SCapVal(int x, int y, String[] as, boolean root) {
			this.as = as;
			this.root = root;
			lbl = new Label(new Coord(x, y), cattr, "");
			update();
		}

		private int value(boolean total) {
			double v = 1;
			for (int i = 0; i < as.length; i++)
				v *= total ? getStatTotal(as[i]) : getStat(as[i]);
			if (root)
				v = Math.pow(v, 1.0 / as.length);
			return (int) Math.floor(v + 1e-9);
		}

		public void update() {
			int base = value(false), total = value(true);
			lbl.settext(Integer.toString(total));
			if (total > base) {
				lbl.setcolor(buff);
				lbl.tooltip = String.format("%d + %d", base, total - base);
			} else if (total < base) {
				lbl.setcolor(debuff);
				lbl.tooltip = String.format("%d - %d", base, base - total);
			} else {
				lbl.setcolor(Color.WHITE);
				lbl.tooltip = null;
			}
		}
	}

	private class BTimer extends Widget {
		public BTimer(Coord c, Widget parent) {
			super(c, btimeoff.sz(), parent);
		}

		public void draw(GOut g) {
			if (btime > 0)
				g.image(btimeoff, Coord.z);
			else
				g.image(btimeon, Coord.z);
		}

		public Object tooltip(Coord c, boolean again) {
			int real_btime;
			int m, h;
			double x1;
			if (btime == 0)
				return (null);
			else
				real_btime = (btime - 1) / 3;
			x1 = real_btime / 3600;
			h = (int) x1;
			m = (real_btime - (h * 3600)) / 60;
			return (String.format("%d hours %d min left (%d orig)", h, m,
					(btime - 1) / 60));
		}
	}

	private static final Text.Foundry barfnd = new Text.Foundry(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 10));

	public class FoodMeter extends Widget {
		int cap = 0;
		List<El> els = new LinkedList<El>();
		final FepLog log = new FepLog(Account.here().charName);
		private String barText = "";
		private Tex barTex = null;

		private class El {
			String id;
			int amount;
			Color col;

			public El(String id, int amount, Color col) {
				this.id = id;
				this.amount = amount;
				this.col = col;
			}
		}

		public FoodMeter(Coord c, Widget parent) {
			super(c, foodmimg.sz(), parent);
		}

		public String[] getElsNames() {
			String[] ret;
			synchronized(els) {
				ret = new String[els.size()];
				for(int i = 0; i < els.size(); ++i) {
					ret[i] = els.get(i).id;
				}
			}
			return ret;
		}

		public double getFepValue(String id) {
			double ret = 0.0;
			synchronized(els) {
				for (int i = 0; i < els.size(); ++i) {
					El tel = els.get(i);
					if (tel.id.equals(id)) {
						ret = ((double) tel.amount)/10;
						break;
					}
				}
			}
			return ret;
		}

		public int getCap() {
			return cap;
		}

		public void draw(GOut g) {
			g.chcolor(Color.BLACK);
			g.frect(new Coord(4, 4), sz.add(-8, -8));
			g.chcolor(255, 255, 255, 128);
			g.image(foodmimg, Coord.z);
			g.chcolor();
			FepPreview.Meal meal = ui.hoverItem == null ? null : FepPreview.meal(ui.hoverItem);
			synchronized (els) {
				int x = 4;
				double len = meal == null ? cap : meal.length() * 10;	// a new food makes the bar shorter, so what is in it fills more
				for (El el : els) {
					int w = len <= 0 ? 174 : Math.min(178 - x, (int) (174 * el.amount / len));
					g.chcolor(el.col);
					g.frect(new Coord(x, 4), new Coord(w, 24));
					x += w;
				}
				g.chcolor();
				if (meal != null)
					preview(g, x, meal);
			}
			g.chcolor(255, 255, 255, 128);
			g.image(foodmimg, Coord.z);
			g.chcolor();
			if (meal != null)
				g.aimage(text(meal.text()), new Coord(91, 16), 0.5, 0.5);
			super.draw(g);
		}

		/** Outlined lines of text, centered, on a dark background. What follows a tab is red. */
		private Tex lines(String[] text) {
			java.awt.image.BufferedImage[] imgs = new java.awt.image.BufferedImage[text.length];
			int w = 1, step = 11;
			for (int i = 0; i < text.length; i++) {
				String[] part = text[i].split("\t");
				java.awt.image.BufferedImage img = barfnd.render(part[0]).img;
				if (part.length > 1)
					img = beside(img, barfnd.render(part[1], new Color(255, 95, 95)).img);
				imgs[i] = Utils.outline2(img, Color.BLACK);
				w = Math.max(w, imgs[i].getWidth());
			}
			w += 8;
			java.awt.image.BufferedImage all = TexI.mkbuf(new Coord(w, imgs[0].getHeight() + step * (text.length - 1)));
			java.awt.Graphics g = all.getGraphics();
			g.setColor(new Color(0, 0, 0, 165));
			int h = Math.min(all.getHeight(), 24);		// not over the frame of the bar
			g.fillRect(0, (all.getHeight() - h) / 2, w, h);
			for (int i = 0; i < text.length; i++)
				g.drawImage(imgs[i], (w - imgs[i].getWidth()) / 2, step * i, null);
			g.dispose();
			return new TexI(all);
		}

		private java.awt.image.BufferedImage beside(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b) {
			java.awt.image.BufferedImage both = TexI.mkbuf(new Coord(a.getWidth() + b.getWidth(), Math.max(a.getHeight(), b.getHeight())));
			java.awt.Graphics g = both.getGraphics();
			g.drawImage(a, 0, 0, null);
			g.drawImage(b, a.getWidth(), 0, null);
			g.dispose();
			return both;
		}

		private Tex text(String s) {
			if (barTex == null || !s.equals(barText)) {
				if (barTex != null)
					barTex.dispose();
				barTex = lines(s.split("\n"));
				barText = s;
			}
			return barTex;
		}

		/** What is in the bar now, in the order of FepPreview.STATS. */
		double[] points() {
			double[] ret = new double[FepPreview.STATS.length];
			synchronized (els) {
				for (El el : els) {
					String n = FepPreview.stat(el.id);
					for (int i = 0; i < ret.length; i++) {
						if (FepPreview.STATS[i].equals(n))
							ret[i] += el.amount / 10.0;
					}
				}
			}
			return ret;
		}

		/** What the food under the mouse would add, from x on. */
		private void preview(GOut g, int x, FepPreview.Meal meal) {
			double[] fep = meal.added;
			double cap = meal.length() * 10;
			int end = 4 + 174, from = x;
			double sum = 0;
			int alpha = 205 + (int) (50 * Math.sin(System.currentTimeMillis() / 180.0));
			for (int i = 0; i < fep.length && x < end; i++) {
				if (fep[i] <= 0)
					continue;
				sum += fep[i] * 10;		// the bar counts in tenths
				int to = Math.min(end, Math.max(x + 1, from + (int) Math.round(174 * sum / cap)));
				Color col = FepPreview.color(FepPreview.STATS[i]);
				g.chcolor((col.getRed() * 3 + 255) / 4, (col.getGreen() * 3 + 255) / 4, (col.getBlue() * 3 + 255) / 4, alpha);
				g.frect(new Coord(x, 4), new Coord(to - x, 24));
				x = to;
			}
			if (meal.gain) {
				g.chcolor(255, 215, 0, alpha);		// the whole bar: an attribute is gained
				g.rect(new Coord(4, 4), new Coord(174, 24));
				g.rect(new Coord(5, 5), new Coord(172, 22));
			} else if (x > from) {
				g.chcolor(255, 255, 255, alpha);
				g.rect(new Coord(from, 4), new Coord(x - from, 24));
			}
			g.chcolor();
		}

		public void update(Object... args) {
			cap = (Integer) args[0];
			int sum = 0;
			synchronized (els) {
				els.clear();
				for (int i = 1; i < args.length; i += 3) {
					String id = (String) args[i];
					int amount = (Integer) args[i + 1];
					Color col = (Color) args[i + 2];
					els.add(new El(id, amount, col));
					FepPreview.learn(id, col);
					sum += amount;
				}
			}
			if (els.size() == 0) {
				tooltip = String.format("0 of %.1f", cap / 10.0);
			} else {
				String tt = "";
				for (El el : els)
					tt += String.format("%.1f %s + ", el.amount / 10.0, el.id);
				tt = tt.substring(0, tt.length() - 3);
				tooltip = String.format("(%s) = %.1f of %.1f", tt, sum / 10.0,
						cap / 10.0);
			}
			log.update(cap, points());
		}
	}

	private class SkillInfo extends RichTextBox {
		Resource cur = null;

		public SkillInfo(Coord c, Coord sz, Widget parent) {
			super(c, sz, parent, "", skbodfnd);
		}

		public void draw(GOut g) {
			if ((cur != null) && !cur.loading) {
				StringBuilder text = new StringBuilder();
				text.append("$img[" + cur.name + "]\n\n");
				text.append("$font[serif,16]{" + cur.layer(Resource.tooltip).t
						+ "}\n\n");
				text.append(cur.layer(Resource.pagina).text);
				settext(text.toString());
				cur = null;
			}
			super.draw(g);
		}

		public void setsk(Resource sk) {
			cur = sk;
			settext("");
		}
	}

	public class Worship extends Widget {
		public Inventory[] wishes = new Inventory[3];
		public Text title, numen;
		Tex img;

		public Worship(Coord c, Widget parent, String title, Tex img) {
			super(c, new Coord(100, 200), parent);
			canhastrash = false;
			this.title = Text.render(title);
			this.img = img;
			this.numen = Text.render("0");
			for (int i = 0; i < wishes.length; i++)
				wishes[i] = new Inventory(new Coord(i * 31, 119), new Coord(1,
						1), this);
			new Button(new Coord(10, 160), 80, this, "Forfeit") {
				public void click() {
					CharWnd.this.wdgmsg("forfeit", 0);
				}
			};
		}

		public void draw(GOut g) {
			g.image(title.tex(), new Coord(50 - (title.tex().sz().x / 2), 0));
			g.image(img, new Coord(50 - (img.sz().x / 2), 15));
			Coord nmc = new Coord(50 - (nmeter.sz().x / 2), 100);
			g.image(nmeter, nmc);
			g.image(numen.tex(), nmc.add(18, 16 - numen.tex().sz().y));
			super.draw(g);
		}

		public void wish(int i, Indir<Resource> res, int amount) {
			wishes[i].unlink();
			wishes[i] = new Inventory(new Coord(i * 31, 119), new Coord(1, 1),
					this);
			new Item(Coord.z, res, -1, wishes[i], null, amount) {
				/* A wish sits in one box: a bigger item's picture (Plate Armor, a sledgehammer)
				 * is drawn shrunk to fit it, as small items look, not spilling over the tab. */
				public void draw(GOut g) {
					Resource r = this.res.get();
					Tex tex = (r == null || r.layer(Resource.imgc) == null) ? null : r.layer(Resource.imgc).tex();
					if (tex == null || (tex.sz().x <= 32 && tex.sz().y <= 32)) {
						super.draw(g);
						return;
					}
					Coord box = new Coord(30, 30);
					double f = Math.min((double) box.x / tex.sz().x, (double) box.y / tex.sz().y);
					Coord fit = new Coord((int) Math.round(tex.sz().x * f), (int) Math.round(tex.sz().y * f));
					sz = box;
					g.image(tex, box.sub(fit).div(2), fit);
					if (num >= 0)
						g.aimage(getqtex(num), Coord.z, 0, 0);
				}
			};
		}

		public void numen(int n) {
			this.numen = Text.render(Integer.toString(n));
		}
	}

	private class SkillList extends Widget {
		int h;
		Scrollbar sb;
		int sel;
		List<Resource> skills = new ArrayList<Resource>();
		Map<Resource, Integer> costs = new HashMap<Resource, Integer>();
		Comparator<Resource> rescomp = new Comparator<Resource>() {
			public int compare(Resource a, Resource b) {
				String an, bn;
				if (a.loading)
					an = a.name;
				else
					an = a.layer(Resource.tooltip).t;
				if (b.loading)
					bn = b.name;
				else
					bn = b.layer(Resource.tooltip).t;
				return (an.compareTo(bn));
			}
		};

		public SkillList(Coord c, Coord sz, Widget parent) {
			super(c, sz, parent);
			h = sz.y / 20;
			sel = -1;
			sb = new Scrollbar(new Coord(sz.x, 0), sz.y, this, 0, 4) {
				public void changed() {
				}
			};
		}

		public void draw(GOut g) {
			Collections.sort(skills, rescomp);
			g.chcolor(Color.BLACK);
			g.frect(Coord.z, sz);
			g.chcolor();
			for (int i = 0; i < h; i++) {
				if (i + sb.val >= skills.size())
					continue;
				Resource sk = skills.get(i + sb.val);
				if (i + sb.val == sel) {
					g.chcolor(255, 255, 0, 128);
					g.frect(new Coord(0, i * 20), new Coord(sz.x, 20));
					g.chcolor();
				}
				if (getcost(sk) > exp)
					g.chcolor(255, 128, 128, 255);
				if (sk.loading) {
					g.image(missing, new Coord(0, i * 20), new Coord(20, 20));
					g.atext("...", new Coord(25, i * 20 + 10), 0, 0.5);
					continue;
				}
				g.image(sk.layer(Resource.imgc).tex(), new Coord(0, i * 20),
						new Coord(20, 20));
				g.atext(sk.layer(Resource.tooltip).t,
						new Coord(25, i * 20 + 10), 0, 0.5);
				g.chcolor();
			}
			super.draw(g);
		}

		public void pop(Collection<Resource> nsk) {
			List<Resource> skills = new ArrayList<Resource>();
			for (Resource res : nsk)
				skills.add(res);
			sb.val = 0;
			sb.max = skills.size() - h;
			sel = -1;
			this.skills = skills;
		}

		public boolean mousewheel(Coord c, int amount) {
			sb.ch(amount);
			return (true);
		}

		public int getcost(Resource sk) {
			synchronized (costs) {
				if (costs.get(sk) == null)
					return (0);
				else
					return (costs.get(sk));
			}
		}

		public boolean mousedown(Coord c, int button) {
			if (super.mousedown(c, button))
				return (true);
			if (button == 1) {
				sel = (c.y / 20) + sb.val;
				if (sel >= skills.size())
					sel = -1;
				changed((sel < 0) ? null : skills.get(sel));
				return (true);
			}
			return (false);
		}

		public void changed(Resource sk) {
		}

		public void unsel() {
			sel = -1;
		}
	}

	public class Study extends Widget {
		Label attlbl, lplabel, lphlabel, lpwhlabel;
		Window wnd;
		private Coord detsz = new Coord(110, 190);
		private Coord detc = new Coord(-145, -75);
		int attlimit, attused = 0;
		long studylp;
		double studylph, studylpwh;   // LP per hour of everything studied, and that per point of attention

		public Study(Widget parent) {
			super(Coord.z, new Coord(400, 295), parent);
			ui.wnd_study = this;
			Foundry fnd = new Foundry(new Font("SansSerif", Font.PLAIN, 12));
			new Label(new Coord(138, 202), this, "Attention:", fnd);
			new Label(new Coord(138, 222), this, "Study LP:", fnd);
			attlimit = ui.sess.glob.cattr.get("intel").comp;
			attlbl = new Label(new Coord(200, 202), this, "", fnd);
			lplabel = new Label(new Coord(200, 222), this, "", fnd);
			new Label(new Coord(138, 242), this, "LP/Hr:", fnd);
			new Label(new Coord(138, 262), this, "LP/Wt/Hr:", fnd);
			lphlabel = new Label(new Coord(200, 242), this, "", fnd);
			lpwhlabel = new Label(new Coord(200, 262), this, "", fnd);

			canhastrash = false;
			visible = false;
		}

		private void upd() {
			lplabel.settext(String.valueOf(studylp));
			lphlabel.settext(String.format("%.1f", studylph));
			lpwhlabel.settext(String.format("%.1f", studylpwh));
			attlbl.settext(attused + "/" + attlimit);
			attlbl.c.x = 263 - attlbl.sz.x;
		}

		public void toggle() {
			if (wnd == null) {
				wnd = new Window(new Coord(150, 150), detsz, ui.root, "Study") {
					public void destroy() {
						wnd = null;
						// only the player closes it: logging out does not destroy it
						Config.setWindowOpt(STUDY_OPEN, false);
						super.destroy();
					}
				};
				wnd.justclose = true;
				new Mirror(detc, wnd);
				Config.setWindowOpt(STUDY_OPEN, true);
			} else {
				ui.destroy(wnd);
			}
		}

		/** What the mini window holds. The study itself stays in the sheet; this shows it there too. */
		private class Mirror extends Widget implements DTarget2 {
			Mirror(Coord c, Widget parent) {
				super(c, Study.this.sz, parent);
			}

			public void draw(GOut g) {
				Study.this.draw(g);
			}

			public boolean mousedown(Coord c, int button) {
				return Study.this.mousedown(c, button);
			}

			public boolean mousewheel(Coord c, int amount) {
				return Study.this.mousewheel(c, amount);
			}

			public Object tooltip(Coord c, boolean again) {
				return Study.this.tooltip(c, again);
			}

			public boolean drop(Coord cc, Coord ul, Item item) {
				return item.dropon(Study.this, cc);
			}

			public boolean iteminteract(Coord cc, Item item) {
				return item.interact(Study.this, cc);
			}
		}

		public void setattnlimit(int val) {
			attlimit = val;
			upd();
		}

		public void setattnused(int val) {
			attused = val;
			upd();
		}

		public void updateStudyLp() {
			studylp = 0;
			studylph = 0;
			int weight = 0;
			for (Widget wdg = this.child; wdg != null; wdg = wdg.next) {
				if (wdg instanceof Inventory) {
					Inventory sinv = (Inventory) wdg;
					for (Widget sitem = sinv.child; sitem != null; sitem = sitem.next) {
						if (sitem instanceof Item) {
							Item it = (Item) sitem;
							if (((Item) sitem).curio_stat == null)
								continue;
							long lp = Math.round(it.curio_stat.baseLP * it.qmult * UI.getInstance().wnd_char.getExpMode());
							studylp += lp;
							if (it.curio_stat.studyTime > 0)
								studylph += lp * 60.0 / it.curio_stat.studyTime;
							weight += it.curio_stat.attention;
						}
					}
				}
			}
			studylpwh = weight > 0 ? studylph / weight : 0;
			upd();
		}
	}

	private void buysattrs() {
		ArrayList<Object> args = new ArrayList<Object>();
		for (Attr attr : my().attrs.values()) {
			if (attr instanceof SAttr) {
				SAttr sa = (SAttr) attr;
				args.add(sa.nm);
				args.add(sa.tvalb);
			}
		}
		wdgmsg("sattr", args.toArray());
	}

	private void buyskill() {
		if (nsk.sel >= 0)
			wdgmsg("buy", nsk.skills.get(nsk.sel).basename());
	}

	private void baseval(int y, String id, String nm) {
		new Img(new Coord(10, y), Resource.loadtex("gfx/hud/charsh/" + id),
				cattr);
		new Label(new Coord(30, y), cattr, nm + ":");
		new NAttr(id, 100, y);
	}

	private void skillval(int y, String id, String nm) {
		new Img(new Coord(210, y), Resource.loadtex("gfx/hud/charsh/" + id),
				cattr);
		new Label(new Coord(230, y), cattr, nm + ":");
		new SAttr(id, 320, y);
	}

	private SCapVal softcapval(int y, String[] as, String nm, boolean root) {
		new Label(new Coord(10, y), cattr, nm + ":");
		return new SCapVal(150, y, as, root);
	}

	public CharWnd(Coord c, Widget parent, int studyid) {
		super(c, new Coord(430, 355), parent, "Character Sheet");
		ui.wnd_char = this;
		int y;
		cattr = new Widget(Coord.z, new Coord(430, 320), this);
		new Label(new Coord(10, 10), cattr, "Base Attributes:");
		y = 25;
		baseval(y += 15, "str", "Strength");
		baseval(y += 15, "agil", "Agility");
		baseval(y += 15, "intel", "Intelligence");
		baseval(y += 15, "cons", "Constitution");
		baseval(y += 15, "perc", "Perception");
		baseval(y += 15, "csm", "Charisma");
		baseval(y += 15, "dxt", "Dexterity");
		baseval(y += 15, "psy", "Psyche");
		my().foodm = new FoodMeter(new Coord(10, 169), cattr);

		int expbase = 220;
		new Label(new Coord(210, expbase), cattr, "Cost:");
		cost = new Label(new Coord(300, expbase), cattr, "0");
		new Label(new Coord(210, expbase + 15), cattr, "Learning Points:");
		explbl = new Label(new Coord(300, expbase + 15), cattr, "0");
		new Label(new Coord(210, expbase + 30), cattr, "Learning Ability:");
		expattr = new NAttr("expmod", 300, expbase + 30) {
			public void update() {
				lbl.settext(String.format("%d%%", attr.comp));
				if (attr.comp < 100)
					lbl.setcolor(debuff);
				else if (attr.comp > 100)
					lbl.setcolor(buff);
				else
					lbl.setcolor(Color.WHITE);
				if ((my().study != null) && (UI.getInstance() != null) && (UI.getInstance().wnd_char != null))
					my().study.updateStudyLp();
			}
		};
		new Button(new Coord(210, expbase + 45), 75, cattr, "Buy") {
			public void click() {
				buysattrs();
			}
		};

		new Button(new Coord(295, expbase + 45), 75, cattr, "Reset") {
			public void click() {
				for (Attr attr : my().attrs.values()) {
					if (attr instanceof SAttr)
						((SAttr) attr).update();
				}
				updexp();
			}
		};

		y = 25;
		new Label(new Coord(210, 10), cattr, "Skill Values:");
		skillval(y += 15, "unarmed", "Unarmed Combat");
		skillval(y += 15, "melee", "Melee Combat");
		skillval(y += 15, "ranged", "Marksmanship");
		skillval(y += 15, "explore", "Exploration");
		skillval(y += 15, "stealth", "Stealth");
		skillval(y += 15, "sewing", "Sewing");
		skillval(y += 15, "smithing", "Smithing");
		skillval(y += 15, "carpentry", "Carpentry");
		skillval(y += 15, "cooking", "Cooking");
		skillval(y += 15, "farming", "Farming");
		skillval(y += 15, "survive", "Survival");

		y = 210;
		my().sCaps = new ArrayList<SCapVal>();
		my().sCaps.add(softcapval(y, new String[]{"perc", "explore"}, "Perc \u00d7 Expl", false));
		my().sCaps.add(softcapval(y += 15, new String[]{"intel", "stealth"}, "Int \u00d7 Stealth", false));
		my().sCaps.add(softcapval(y += 15, new String[]{"sewing", "dxt"}, "\u221a(Sew \u00d7 Dex)", true));
		my().sCaps.add(softcapval(y += 15, new String[]{"str", "smithing"}, "\u221a(Str \u00d7 Smith)", true));
		my().sCaps.add(softcapval(y += 15, new String[]{"sewing", "dxt", "psy"}, "\u221a(Sew \u00d7 Dex \u00d7 Psy)", true));
		my().sCaps.add(softcapval(y += 15, new String[]{"perc", "cooking"}, "\u221a(Perc \u00d7 Cook)", true));
		my().sCaps.add(softcapval(y += 15, new String[]{"psy", "smithing"}, "\u221a(Psy \u00d7 Smith)", true));

		skill = new Widget(Coord.z, new Coord(400, 275), this);
		ski = new SkillInfo(new Coord(10, 10), new Coord(180, 260), skill);
		new Label(new Coord(210, 10), skill, "Available Skills:");
		nsk = new SkillList(new Coord(210, 25), new Coord(180, 100), skill) {
			public void changed(Resource sk) {
				psk.unsel();
				skcost.settext("Cost: " + nsk.getcost(sk));
				ski.setsk(sk);
			}
		};
		new Button(new Coord(210, 130), 75, skill, "Learn") {
			public void click() {
				buyskill();
			}
		};
		skcost = new Label(new Coord(300, 130), skill, "Cost: N/A");
		new Label(new Coord(210, 155), skill, "Current Skills:");
		psk = new SkillList(new Coord(210, 170), new Coord(180, 100), skill) {
			public void changed(Resource sk) {
				nsk.unsel();
				skcost.settext("Cost: N/A");
				ski.setsk(sk);
			}
		};

		skill.visible = false;

		belief = new Widget(Coord.z, new Coord(400, 300), this);	// (taller for the auto-slider lines)
		new BTimer(new Coord(10, 10), belief);

		beliefs = new HashMap<String, CharWnd.Belief>();
		beliefs.put("life", new Belief("life", "death", "life", false, 18, 50));
		beliefs.put("night", new Belief("night", "night", "day", true, 18, 85));
		beliefs.put("civil", new Belief("civil", "barbarism", "civilization",
				false, 18, 120));
		beliefs.put("nature", new Belief("nature", "nature", "industry", true,
				18, 155));
		beliefs.put("martial", new Belief("martial", "martial", "peaceful",
				true, 18, 190));
		beliefs.put("change", new Belief("change", "tradition", "change",
				false, 18, 225));

		sliders = new Label(new Coord(20, 260), belief, "Sliders: ");
		slidersShift = new Label(new Coord(60, 260), belief, "1. Shift: ");
		slidersCtrl = new Label(new Coord(60, 270), belief, "2. Ctrl: ");
		slidersAlt = new Label(new Coord(60, 280), belief, "3. Alt: ");

		ancw = new Worship(new Coord(255, 40), belief, "The Ancestors",
				ancestors);

		belief.visible = false;

		my().study = new Study(this);
		if (studyid >= 0)
			ui.bind(my().study, studyid);

		int bx = 10;
		int by = 325;   // the tab buttons: one row along the bottom (as Loontick's client)
		new IButton(new Coord(bx, by), this,
				Resource.loadimg("gfx/hud/charsh/attribup"),
				Resource.loadimg("gfx/hud/charsh/attribdown")) {
			public void click() {
				cattr.visible = true;
				skill.visible = false;
				belief.visible = false;
				my().study.visible = false;
			}
		}.tooltip = "Attributes";
		if (studyid >= 0) {
			new IButton(new Coord(bx += 70, by), this,
					Resource.loadimg("gfx/hud/charsh/ideasup"),
					Resource.loadimg("gfx/hud/charsh/ideasdown")) {
				public void click() {
					cattr.visible = false;
					skill.visible = false;
					belief.visible = false;
					my().study.visible = true;
				}
			}.tooltip = "Study";
		}
		new IButton(new Coord(bx += 70, by), this,
				Resource.loadimg("gfx/hud/charsh/skillsup"),
				Resource.loadimg("gfx/hud/charsh/skillsdown")) {
			public void click() {
				cattr.visible = false;
				skill.visible = true;
				belief.visible = false;
				my().study.visible = false;
			}
		}.tooltip = "Skills";
		new IButton(new Coord(bx += 70, by), this,
				Resource.loadimg("gfx/hud/charsh/worshipup"),
				Resource.loadimg("gfx/hud/charsh/worshipdown")) {
			public void click() {
				cattr.visible = false;
				skill.visible = false;
				belief.visible = true;
				my().study.visible = false;
			}
		}.tooltip = "Personal Beliefs";

		hide();
		if (studyid >= 0 && Boolean.parseBoolean(Config.window_props.getProperty(STUDY_OPEN)))
			my().study.toggle();
		// last created window
		if(Config.toggleCA)
			if(UI.getInstance().menugrid != null) {
				Resource r = Resource.load("paginae/act/crime");
				UI.getInstance().menugrid.use(r);
			}
		if(Config.toggleTR)
			if(UI.getInstance().menugrid != null) {
				Resource r = Resource.load("paginae/act/tracking");
				UI.getInstance().menugrid.use(r);
			}
		if(Config.toggleCL){
			if(UI.getInstance().minimappanel != null) {
				UI.getInstance().minimappanel.vcl.click();
				UI.getInstance().minimappanel.pcl.click();
			}
		}
	}

	public static int getMaxFepValue() {
		ArrayList<String> attrNames = new ArrayList<String>(
				Arrays.asList("str", "agil", "intel", "cons", "perc", "csm", "dxt", "psy"));
		int ret = 0;
		for (Attr attr : my().attrs.values()) {
			if (!attrNames.contains(attr.nm))
				continue;
			if (attr.attr.base > ret)
				ret = attr.attr.base;
		}
		return ret;
	}

	public static String getMaxFepName() {
		ArrayList<String> attrNames = new ArrayList<String>(
				Arrays.asList("str", "agil", "intel", "cons", "perc", "csm", "dxt", "psy"));
		String ret = null;
		int m = 0;
		for (Attr attr : my().attrs.values()) {
			if (!attrNames.contains(attr.nm))
				continue;
			if (attr.attr.base > m) {
				m = attr.attr.base;
				ret = attr.nm;
			}
		}
		return ret;
	}

	public static int getStat(String name) {
		int ret = 0;
		for (Attr attr : my().attrs.values()) {
			if (attr.attr.nm.equals(name)) {
				ret = attr.attr.base;
			}
		}
		return ret;
	}
	public static int getStatTotal(String name) {
		int ret = 0;
		for (Attr attr : my().attrs.values()) {
			if (attr.attr.nm.equals(name)) {
				ret = attr.attr.comp;
			}
		}
		return ret;
	}
	public void uimsg(String msg, Object... args) {
		if (msg == "exp") {
			exp = (Integer) args[0];
			updexp();
		} else if (msg == "studynum") {
			my().study.setattnused((Integer) args[0]);
			my().study.updateStudyLp();
		} else if (msg == "reset") {
			updexp();
		} else if (msg == "nsk") {
			Collection<Resource> skl = new LinkedList<Resource>();
			for (int i = 0; i < args.length; i += 2) {
				Resource res = Resource.load("gfx/hud/skills/"
						+ (String) args[i]);
				int cost = (Integer) args[i + 1];
				skl.add(res);
				synchronized (nsk.costs) {
					nsk.costs.put(res, cost);
				}
			}
			nsk.pop(skl);
		} else if (msg == "psk") {
			Collection<Resource> skl = new LinkedList<Resource>();
			for (int i = 0; i < args.length; i++) {
				Resource res = Resource.load("gfx/hud/skills/"
						+ (String) args[i]);
				skl.add(res);
			}
			psk.pop(skl);
		} else if (msg == "food") {
			my().foodm.update(args);
		} else if (msg == "btime") {
			btime = (Integer) args[0];
			slideUpdate();
		} else if (msg == "wish") {
			int ent = (Integer) args[0];
			int wish = (Integer) args[1];
			int resid = (Integer) args[2];
			int amount = (Integer) args[3];
			if (ent == 0)
				ancw.wish(wish, ui.sess.getres(resid), amount);
		} else if (msg == "numen") {
			int ent = (Integer) args[0];
			int numen = (Integer) args[1];
			if (ent == 0)
				ancw.numen(numen);
		}
	}

	public void toggle() {
		if (visible) {
			hide();
		} else {
			show();
		}
	}

	public boolean type(char key, java.awt.event.KeyEvent ev) {
		if (key == 27) {
			toggle();
			return (true);
		}
		return (super.type(key, ev));
	}

	public void wdgmsg(Widget sender, String msg, Object... args) {
		if (sender == cbtn) {
			hide();
			return;
		}
		if (ui.rwidgets.containsKey(sender)) {
			super.wdgmsg(sender, msg, args);
			return;
		}
		if (sender instanceof Item)
			return;
		if (sender instanceof Inventory)
			return;
		super.wdgmsg(sender, msg, args);
	}

	public void destroy() {
		for (Attr attr : my().attrs.values())
			attr.destroy();
		super.destroy();
	}

	///////// Loontick's belief auto-sliders ////////
	
	void slideUpdate(){
		sliderClass smallestSlide;
		
		if(btime == 0){
			while(true){
				smallestSlide = null;
				
				for(sliderClass s : autoSlide){
					if(smallestSlide == null){
						if(s.push != 0) smallestSlide = s;
					}else if(smallestSlide.modf > s.modf ){
						if(s.push != 0) smallestSlide = s;
					}
				}
				
				if(smallestSlide == null) break;
				
				if(smallestSlide.pushSlider() ) break;	
			}
		}
	}
	
	void addSlider(int mod, String nm, int slide){
		if(mod > 4 || mod == 3) return;
		
		int val = ui.sess.glob.cattr.get(nm).comp;
		
		if(val == (5 * slide) ){
			//return;
			//System.out.println("break update");
		}
		
		boolean add = true;
		for(sliderClass s : autoSlide){
			if(s.modf == mod){
				s.update(nm, slide, val);
				add = false;
				break;
			}
		}
		
		if(add){
			sliderClass s = new sliderClass(mod, nm, slide, val);
			autoSlide.add(s);
		}
	}
	
	public class sliderClass{
		int value;
		int push;
		String name;
		int modf;
		
		public sliderClass(int mod, String nm, int sl, int vl){
			modf = mod;
			name = nm;
			push = sl;
			value = vl;
			
			updateLabels(modf, push);
			System.out.println(modf +" "+ name +" "+ push +" "+ value);
		}
		
		void update(String nm, int sl, int vl){
			name = nm;
			push = sl;
			value = vl;
			
			updateLabels(modf, push);
			System.out.println("update: "+ modf +" "+ name +" "+ push +" "+ value);
		}
		
		void updateLabels(int mod, int psh){
			String name = getName(psh);
			
			if(mod == 1){
				slidersShift.settext("1. Shift: " + name);
			}else if(mod == 2){
				slidersCtrl.settext("2. Ctrl: " + name);
			}else if(mod == 3){
				//slidersShiftCtrl.settext("3. Shift + Ctrl: " + name);
			}else if(mod == 4){
				slidersAlt.settext("3. Alt: " + name);
			}
		}
		
		String getName(int psh){
			if(psh == 0) return "";
			
			if(name.contains("life") ){
				if(psh > 0) return "Life";
				else return "Death";
			}else if(name.contains("night") ){
				if(psh > 0) return "Night";
				else return "Day";
			}else if(name.contains("civil") ){
				if(psh > 0) return "Civilization";
				else return "Barbarism";
			}else if(name.contains("nature") ){
				if(psh > 0) return "Nature";
				else return "Industry";
			}else if(name.contains("martial") ){
				if(psh > 0) return "Martial";
				else return "Peaceful";
			}else if(name.contains("change") ){
				if(psh > 0) return "Change";
				else return "Tradition";
			}
			
			return "";
		}
		
		boolean pushSlider(){
			boolean changed = false;
			
			if(push == 0) return changed;
			
			if(value == (5 * push)){
				System.out.println("No change resseting.");
				push = 0;
				changed = false;
			}else if(value < -5 || value > 5){
				System.out.println("Wtf is going on.");
				push = 0;
				changed = false;
			}else{
				CharWnd.this.wdgmsg("believe", name, push);
				System.out.println("val " + value + " pushed towards " + push);
				ui.slenhud.error("Sliding towards " + getName(push));
				value = value + push;
				if(value == (5 * push) ) push = 0;
				changed = true;
			}
			
			updateLabels(modf, push);
			
			return changed;
		}
	}
	

	NAttr expattr = null;
	public double getExpMode() {
		try {
			return (double)expattr.attr.comp / 100;
		} catch (NullPointerException ex) {
			return 1;
		}
	}
}
