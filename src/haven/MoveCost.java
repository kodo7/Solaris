package haven;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a combat action asks for, as its own tooltip says, and a green tint on its button while the current
 * target and we meet all of it (the user, 2027-01-01). Actions that ask for nothing are never tinted.
 */
class MoveCost {
	static final Color USABLE = new Color(0, 255, 0, 64);
	private static final String EFFECTS = "Weight:";	// from here on the same icons say what the action does
	/** An icon, a comparison (none: exactly that) and a number. The IP are in two parts: "3+7". */
	private static final Pattern NEED = Pattern.compile("\\$img\\[gfx/hud/combat/(\\w+)\\]\\s*([^\\s\\d]*)\\s*(\\d+)(?:\\+(\\d+))?");
	private static final Map<Resource, MoveCost> known = Collections.synchronizedMap(new WeakHashMap<Resource, MoveCost>());

	private static class Need {
		final String what, how;
		final int value;

		Need(String what, String how, int value) {
			this.what = what;
			this.how = how;
			this.value = value;
		}

		boolean met(int have) {
			if (how.equals("\u2265")) return have >= value;
			if (how.equals("<")) return have < value;
			return how.isEmpty() && have == value;		// (one we do not know is never met)
		}
	}

	private final List<Need> needs = new ArrayList<Need>();
	private final boolean emptyHands, rope;		// only told in words, below the effects

	private MoveCost(Resource res) {
		emptyHands = res.name.equals("paginae/atk/strangle");
		rope = res.name.equals("paginae/atk/quell");
		Resource.Pagina pg = res.layer(Resource.pagina);
		int end = (pg == null) ? -1 : pg.text.indexOf(EFFECTS);
		if (end < 0) return;
		Matcher m = NEED.matcher(pg.text.substring(0, end));
		while (m.find()) {
			String what = m.group(1), how = m.group(2);
			int value = Integer.parseInt(m.group(3));
			if (what.equals("ip")) {
				if (m.group(4) != null) value += Integer.parseInt(m.group(4));
				if (how.isEmpty()) how = "\u2265";
			} else if (what.equals("off") || what.equals("def")) {
				value *= 100;		// the bars are in hundredths of a percent
			}
			needs.add(new Need(what, how, value));
		}
	}

	/** Null if it is no combat action, or not loaded yet. */
	static MoveCost of(Resource res) {
		if (res.loading || !(res.name.startsWith("paginae/atk/") || res.name.startsWith("paginae/blk/"))) return null;
		MoveCost cost = known.get(res);
		if (cost == null) known.put(res, cost = new MoveCost(res));
		return cost;
	}

	/** Can this action be used on the current target right now? Cooldown aside. */
	static boolean usable(UI ui, Resource res) {
		Fightview fight = ui.fight;	// (read once: the network thread clears it)
		if (fight == null) return false;
		Fightview.Relation rel = fight.current;
		if (rel == null || !fight.lsrel.contains(rel)) return false;	// (current stays set when that enemy leaves)
		MoveCost cost = of(res);
		return cost != null && cost.met(rel.initiative_points_self, rel.balance, rel.intensity, fight.off, fight.def)
				&& cost.equipped(ui.hands.known());
	}

	/** False too if the action asks for nothing. */
	boolean met(int ip, int bal, int intns, int off, int def) {
		for (Need n : needs) {
			int have;
			if (n.what.equals("ip")) have = ip;
			else if (n.what.equals("bal")) have = bal;
			else if (n.what.equals("intns")) have = intns;
			else if (n.what.equals("off")) have = off;
			else if (n.what.equals("def")) have = def;
			else return false;
			if (!n.met(have)) return false;
		}
		return !needs.isEmpty();
	}

	/** Our equipment is only known while its window is open (null: it is not, and then this is no obstacle). */
	private boolean equipped(Equipory own) {
		if (own == null) return true;
		if (emptyHands) return own.equed.get(Hands.LEFT) == null && own.equed.get(Hands.RIGHT) == null;
		if (!rope) return true;
		for (Item item : own.equed)
			if (item != null && item.GetResName().equals("gfx/invobjs/rope")) return true;
		return false;
	}
}
