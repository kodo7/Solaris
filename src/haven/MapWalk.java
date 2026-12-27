package haven;

import addons.HavenUtil;
import addons.PathWalker;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A click on the minimap: walks there, along the known map and around what is in the way. */
public class MapWalk extends Errand {
	private static final int THERE = 0, STUCK = 1, ENDED = 2;
	final Coord target;
	/** The points still ahead, for the minimap to draw. */
	volatile List<Coord> ahead;

	MapWalk(UI ui, Coord target) {
		super(ui, "Map walk");
		this.target = target;
		this.ahead = Collections.singletonList(target);
	}

	public static void to(UI ui, Coord target) {
		if (ui.mainview == null) return;
		ui.mainview.glob.oc.movequeue.clear();
		new MapWalk(ui, target).begin();
	}

	protected void work() throws InterruptedException {
		HavenUtil util = ui.m_util;
		if (position() == null) return;
		util.stop = false;
		boolean boat = mv.boatTest();
		MapRoute map = new MapRoute(mv.glob.map, boat);
		for (int n = 0; n < 15 && going(); n++) {
			Coord me = position();
			if (me == null) return;
			List<Coord> route = map.find(me, target);
			if (route == null) break;
			boolean whole = map.whole;
			ahead = route;
			int how = THERE;
			for (int i = 0; i < route.size() && how == THERE; i++) {
				ahead = route.subList(i, route.size());
				boolean last = i == route.size() - 1;
				how = leg(route.get(i), last, boat);
				if (how == STUCK) {
					me = position();
					if (me == null) return;
					Coord goal = route.get(i);
					double d = me.dist(goal), far = Math.min(d, 5 * TILE);
					if (last && d <= 6 * TILE) {				// as near as it gets
						how = THERE;
						continue;
					}
					map.close(new Coord((int) (me.x + (goal.x - me.x) * far / d), (int) (me.y + (goal.y - me.y) * far / d)), me);
				}
			}
			if (how == ENDED) return;
			if (how == STUCK) continue;
			if (!whole) say("There is no way to that place that I know of, this is as near as it gets.");
			return;
		}
		if (going()) say("I can not find a way to that place.");
	}

	private int leg(Coord goal, boolean last, boolean boat) throws InterruptedException {
		HavenUtil util = ui.m_util;
		Coord me = position();
		if (me == null) return ENDED;
		ArrayList<Rectangle> blocked = util.getAllCorrectedHitboxes(boat, false, util.walkable(null));
		goal = free(goal, boat, blocked);
		if (!going()) return ENDED;
		boolean direct = util.freeFromHere(goal, boat, clear(blocked, me));
		int near = last ? 4 : 4 * TILE, idle = 0;
		LinMove before = util.playerStep();
		boolean walked = false;
		go(goal, direct);
		while (true) {
			if (!pause(50)) return ENDED;
			Coord at = position();
			if (at == null) {
				if ((idle += 50) > 5000) return ENDED;
				continue;
			}
			if (at.dist(me) > 60 * TILE) return ENDED;			// travelled away
			me = at;
			LinMove step = util.playerStep();
			if (at.dist(goal) <= near) return THERE;			// the next click comes while still walking
			if (!last && step != null && step.end().dist(goal) <= TILE && step.left() < 900) return THERE;
			if (step != null && step != before) walked = true;
			idle = moving() || (!direct && walkerRuns()) ? 0 : idle + 50;
			if (idle < (walked ? 400 : 800)) continue;
			if (at.dist(goal) <= TILE * (last ? 1 : 5)) return THERE;
			if (!direct) return STUCK;
			direct = walked = false;						// something was in the way after all
			idle = 0;
			before = step;
			go(goal, false);
		}
	}

	private void go(Coord goal, boolean direct) {
		if (direct) click(goal, null);
		else walk(new PathWalker(ui.m_util, goal));
	}

	/** The nearest spot to this one where we can stand, or this one when there is none (or we do not see it yet). */
	private Coord free(Coord goal, boolean boat, ArrayList<Rectangle> blocked) {
		if (ui.m_util.getTileID(goal.div(TILE)) < 0) return goal;
		for (int r = 0; r <= 5; r++) {
			Coord best = null;
			double min = 0;
			for (int x = -r; x <= r; x++) {
				for (int y = -r; y <= r; y++) {
					if (Math.max(Math.abs(x), Math.abs(y)) != r) continue;
					Coord c = goal.add(x * TILE, y * TILE);
					double d = c.dist(goal);
					if ((best == null || d < min) && ui.m_util.checkReachable(c, boat, blocked)) {
						best = c;
						min = d;
					}
				}
			}
			if (best != null) return best;
		}
		return goal;
	}
}
