package haven;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The foods that a character has eaten since the last attribute gain. The first bite of each kind of food makes the
 * food event bar shorter (the variety bonus). The server only tells how long the bar is, so the client has to
 * remember the foods. They are forgotten when the points in the bar go down: that is an attribute gain.
 */
class FepLog {
	private static final long EAT_MS = 60000;	// so long after the click the food event points may arrive
	private static final long HALF_MS = 3000;	// the points and the shorter bar may come one after the other

	private static final double FITS = 0.16;	// points may be rounded so much

	private static final long BACK_MS = 3000;	// so soon the bar can be back as it was, when it is sent anew

	private static final String FEAST = "feast";

	/** A food that was right-clicked, or clicked with the fork after "Feast!" at a table. */
	private static class Bite {
		final String name;
		final double[] points;		// may be null
		final long time = System.currentTimeMillis();
		String option = null;		// what was chosen from its menu; null: no menu (yet)

		Bite(String name, double[] points) {
			this.name = name;
			this.points = points;
		}

		boolean eat() {
			return option != null && (option.equalsIgnoreCase("eat") || option.equals(FEAST));
		}
	}

	private final String pref;
	private final Set<String> eaten = new LinkedHashSet<String>();
	private final List<Bite> bites = new ArrayList<Bite>();
	private double[] last = null;			// the points that were in the bar, in the order of FepPreview.STATS
	private int lastCap = 0;
	private int savedCap = -1, savedSum = 0;	// the bar when the foods were saved, in tenths
	private List<String> gone = null;		// what was forgotten last, and the bar before that
	private int goneCap, goneSum;
	private long goneTime;
	private int half = 0;					// a new food was seen, and still missing is: 1 the shorter bar, 2 the points
	private long halfTime;

	FepLog(String charName) {
		pref = "fepeaten-" + Integer.toHexString(charName.toLowerCase().hashCode());
		for (String s : Utils.getpref(pref, "").split("\\|")) {
			if (s.matches("\\d+/\\d+")) {
				savedSum = Integer.parseInt(s.substring(0, s.indexOf('/')));
				savedCap = Integer.parseInt(s.substring(s.indexOf('/') + 1));
			} else if (s.length() > 0) {
				eaten.add(s);
			}
		}
	}

	/** How much shorter one more kind of food makes the bar, for this highest attribute. */
	static double step(int max) {
		return Math.sqrt(max * 0.4);
	}

	/** How many kinds of food were eaten when the bar is this long (in tenths). */
	static int kinds(int cap, int max) {
		return max <= 0 ? 0 : Math.max(0, (int) Math.round((max - cap / 10.0) / step(max)));
	}

	/** The length of the bar in points, without the rounding of the server. */
	static double exact(int cap, int max) {
		double exact = max - kinds(cap, max) * step(max);
		return max > 0 && Math.abs(exact - cap / 10.0) < 0.15 ? exact : cap / 10.0;
	}

	/** Every message to the server passes here: which food is being eaten? */
	static void sending(Widget sender, String msg, Object... args) {
		if (sender instanceof Item && msg.equals("iact")) {
			FepLog log = mine();
			if (log != null)
				log.click((Item) sender, null);
		} else if (sender instanceof Item && msg.equals("take")) {
			String cursor = cursor(sender);
			FepLog log = cursor.endsWith("/eat") ? mine() : null;		// any other cursor only picks it up
			if (log != null)
				log.click((Item) sender, FEAST);
		} else if (sender instanceof FlowerMenu && msg.equals("cl") && args.length > 0 && args[0] instanceof Integer) {
			FlowerMenu menu = (FlowerMenu) sender;
			int n = (Integer) args[0];
			FepLog log = mine();
			if (log != null)
				log.chose(n >= 0 && n < menu.menuOptions.length ? menu.menuOptions[n].name : "");
		}
	}

	/** The name of the cursor over this widget. The server changes it to a fork for "Feast!". */
	private static String cursor(Widget w) {
		for (; w != null; w = w.parent) {
			if (w.cursor != null)
				return w.cursor.name;
		}
		return RootWidget.defcurs.name;
	}

	private static FepLog mine() {
		CharWnd.FoodMeter m = CharWnd.my().foodm;
		return m == null ? null : m.log;
	}

	private synchronized void click(Item item, String option) {
		java.util.Map<String, Float> fep = item.fepBase();
		if (fep == null || fep.containsKey("isItem"))
			return;						// no food
		Bite bite = new Bite(item.foodName(), FepPreview.points(item));
		bite.option = option;
		bites.add(bite);
		if (bites.size() > 20)
			bites.remove(0);
	}

	private synchronized void chose(String option) {
		Bite b = bites.isEmpty() ? null : bites.get(bites.size() - 1);
		if (b == null || b.option != null)
			return;						// the menu of something else
		b.option = option.trim();
	}

	/** The server told what is in the bar now. */
	synchronized void update(int cap, double[] now) {
		int sum = tenths(now);
		boolean start = last == null;
		if (start ? savedCap >= 0 && (sum < savedSum - 2 || cap > savedCap + 1) : sum < tenths(last) - 2 || (cap > lastCap && sum == 0)) {
			gone = new ArrayList<String>(eaten);	// an attribute was gained (at the start: with another client), so all foods are new again
			goneCap = start ? savedCap : lastCap;
			goneSum = start ? savedSum : tenths(last);
			goneTime = System.currentTimeMillis();
			bites.clear();
			eaten.clear();
			half = 0;
		} else if (gone != null && bites.isEmpty() && Math.abs(sum - goneSum) <= 1 && Math.abs(cap - goneCap) <= 1 && System.currentTimeMillis() - goneTime < BACK_MS) {
			eaten.addAll(gone);		// no gain: the bar was only sent anew, first empty and then as it was
			gone = null;
		} else if (!start) {
			Bite b = bitten(now, sum > tenths(last), cap < lastCap);
			if (b != null)
				eaten.add(b.name);
		}
		last = now;
		lastCap = cap;
		save(sum);
	}

	private static int tenths(double[] points) {
		double sum = 0;
		for (double p : points)
			sum += p;
		return (int) Math.round(sum * 10);
	}

	/**
	 * Which of the foods made this change? A shorter bar means that a new food was eaten for sure, even if we do not
	 * know its points exactly or how it was eaten. Without that, the food must have been eaten from its menu, or have
	 * just the points that were added.
	 */
	private Bite bitten(double[] now, boolean more, boolean shorter) {
		long time = System.currentTimeMillis();
		if (!more && !shorter)
			return null;
		if (half != 0 && time - halfTime <= HALF_MS && (half == 1 ? shorter && !more : more && !shorter)) {
			half = 0;					// the other half of what was seen before
			return null;
		}
		half = 0;
		while (!bites.isEmpty() && time - bites.get(0).time > EAT_MS)
			bites.remove(0);
		Bite best = null;
		double bestRank = 0;
		for (Bite b : bites) {
			double off = off(b, now);
			boolean fits = off <= FITS;			// also a food without points, if none were added
			if (!b.eat() && !fits && !shorter)
				continue;
			boolean cancelled = b.option != null && b.option.length() == 0;
			double rank = (b.eat() ? 0 : b.option == null ? 1000 : cancelled ? 3000 : 2000) + (fits ? 0 : more ? 100 + Math.min(off, 99) : 100);
			if (shorter && eaten.contains(b.name))
				rank += 10000;			// that one can not have made it shorter
			if (best == null || rank < bestRank) {
				best = b;
				bestRank = rank;
			}
		}
		if (best == null)
			return null;
		bites.subList(0, bites.indexOf(best) + 1).clear();	// those before it were not eaten: too full, or gone
		if (more != shorter && (more || off(best, now) > FITS) && !eaten.contains(best.name)) {
			half = more ? 1 : 2;
			halfTime = time;
		}
		return best;
	}

	/** How far the points of this food are from what was added to the bar. */
	private double off(Bite b, double[] now) {
		double most = 0;
		for (int i = 0; i < now.length; i++)
			most = Math.max(most, Math.abs(now[i] - last[i] - (b.points == null ? 0 : b.points[i])));
		return most;
	}

	private void save(int sum) {
		StringBuilder b = new StringBuilder();
		b.append(sum).append('/').append(lastCap).append('|');
		for (String s : eaten)
			b.append(s).append('|');
		if (!b.toString().equals(Utils.getpref(pref, "")))
			Utils.setpref(pref, b.toString());
	}

	/** Was this food eaten since the last gain? */
	synchronized boolean ate(String name) {
		return eaten.contains(name);
	}
}
