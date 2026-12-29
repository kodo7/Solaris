package addons;

import java.util.HashMap;
import java.util.Map;

/**
 * Shapes the server blocks that the picture files do not show (the user, 2026-12-07), so the
 * pathfinder avoids exactly what the server does. MADE FROM THE SERVER'S CODE: do not edit by hand.
 * Rewrite it from hnhserver (tests/src/hnhserver/content/SolarisShapesTest.java, "write") after
 * changing tamed animals' boxes or ridges there; that test fails while this copy is out of date.
 */
public final class ServerShapes {
	private ServerShapes() { }

	/** A tamed animal's square body, {left, top, width, height} from where it stands, by the start of its pictures' names (hnhserver content/Creatures.box). */
	static final Map<String, int[]> BOX = new HashMap<String, int[]>();
	/** The ground a ridge piece blocks: boxes of four numbers each (left, top, width, height from where it stands; hnhserver content/Ridges.footprint). */
	static final Map<String, int[]> RIDGE = new HashMap<String, int[]>();

	static {
		BOX.put("gfx/kritter/cow/bull/", new int[] { -6, -6, 12, 12 });   // bull
		BOX.put("gfx/kritter/cow/cow/", new int[] { -6, -6, 12, 12 });   // cow
		BOX.put("gfx/kritter/pig/hog/", new int[] { -4, -4, 7, 7 });   // hog
		BOX.put("gfx/kritter/sheep/ram/", new int[] { -4, -4, 7, 7 });   // ram
		BOX.put("gfx/kritter/sheep/body/", new int[] { -4, -4, 7, 7 });   // sheep
		BOX.put("gfx/kritter/pig/sow/", new int[] { -4, -4, 7, 7 });   // sow
		RIDGE.put("gfx/terobjs/ridges/n", new int[] { -12, -2, 24, 4, -11, 0, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/s", new int[] { -12, -2, 24, 4 });
		RIDGE.put("gfx/terobjs/ridges/w", new int[] { -2, -12, 4, 24, 0, -11, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/e", new int[] { -2, -12, 4, 24 });
		RIDGE.put("gfx/terobjs/ridges/n2e", new int[] { -1, -2, 14, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/n2w", new int[] { -12, -12, 14, 14, -11, 0, 11, 11, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/w2n", new int[] { -2, -2, 14, 14, 0, 0, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/w2s", new int[] { -12, -13, 14, 14, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/e2n", new int[] { -13, -12, 14, 14, -11, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/e2s", new int[] { 10, -12, 14, 14 });
		RIDGE.put("gfx/terobjs/ridges/s2e", new int[] { -13, -13, 14, 14 });
		RIDGE.put("gfx/terobjs/ridges/s2w", new int[] { -2, -1, 14, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/ns", new int[] { -2, -2, 14, 4, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/ne", new int[] { -12, -2, 14, 4, -11, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/ws", new int[] { -2, -12, 4, 14, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/we", new int[] { -2, -2, 4, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/es", new int[] { -2, -2, 4, 14 });
		RIDGE.put("gfx/terobjs/ridges/ee", new int[] { -2, -12, 4, 14 });
		RIDGE.put("gfx/terobjs/ridges/ss", new int[] { -12, -2, 14, 4 });
		RIDGE.put("gfx/terobjs/ridges/se", new int[] { -2, -2, 14, 4 });
		RIDGE.put("gfx/terobjs/ridges/grass/n", new int[] { -12, -2, 24, 4, -11, 0, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/s", new int[] { -12, -2, 24, 4 });
		RIDGE.put("gfx/terobjs/ridges/grass/w", new int[] { -2, -12, 4, 24, 0, -11, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/e", new int[] { -2, -12, 4, 24 });
		RIDGE.put("gfx/terobjs/ridges/grass/n2e", new int[] { -1, -2, 14, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/n2w", new int[] { -12, -12, 14, 14, -11, 0, 11, 11, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/w2n", new int[] { -2, -2, 14, 14, 0, 0, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/w2s", new int[] { -12, -13, 14, 14, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/e2n", new int[] { -13, -12, 14, 14, -11, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/e2s", new int[] { 10, -12, 14, 14 });
		RIDGE.put("gfx/terobjs/ridges/grass/s2e", new int[] { -13, -13, 14, 14 });
		RIDGE.put("gfx/terobjs/ridges/grass/s2w", new int[] { -2, -1, 14, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/ns", new int[] { -2, -2, 14, 4, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/ne", new int[] { -12, -2, 14, 4, -11, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/ws", new int[] { -2, -12, 4, 14, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/we", new int[] { -2, -2, 4, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/grass/es", new int[] { -2, -2, 4, 14 });
		RIDGE.put("gfx/terobjs/ridges/grass/ee", new int[] { -2, -12, 4, 14 });
		RIDGE.put("gfx/terobjs/ridges/grass/ss", new int[] { -12, -2, 14, 4 });
		RIDGE.put("gfx/terobjs/ridges/grass/se", new int[] { -2, -2, 14, 4 });
		RIDGE.put("gfx/terobjs/ridges/mountain/n", new int[] { -12, -2, 24, 4, -11, 0, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/s", new int[] { -12, -2, 24, 4 });
		RIDGE.put("gfx/terobjs/ridges/mountain/w", new int[] { -2, -12, 4, 24, 0, -11, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/e", new int[] { -2, -12, 4, 24 });
		RIDGE.put("gfx/terobjs/ridges/mountain/n2e", new int[] { -12, -2, 14, 14, -11, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/n2w", new int[] { -12, -12, 14, 14, -11, 0, 11, 11, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/w2n", new int[] { -2, -2, 14, 14, 0, 0, 11, 11, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/w2s", new int[] { -12, -2, 14, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/e2n", new int[] { -2, -12, 14, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/e2s", new int[] { -12, -12, 14, 14 });
		RIDGE.put("gfx/terobjs/ridges/mountain/s2e", new int[] { -2, -2, 14, 14 });
		RIDGE.put("gfx/terobjs/ridges/mountain/s2w", new int[] { -2, -12, 14, 14, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/ns", new int[] { -2, -2, 14, 4, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/ne", new int[] { -12, -2, 14, 4, -11, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/ws", new int[] { -2, -12, 4, 14, 0, -11, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/we", new int[] { -2, -2, 4, 14, 0, 0, 11, 11 });
		RIDGE.put("gfx/terobjs/ridges/mountain/es", new int[] { -2, -2, 4, 14 });
		RIDGE.put("gfx/terobjs/ridges/mountain/ee", new int[] { -2, -12, 4, 14 });
		RIDGE.put("gfx/terobjs/ridges/mountain/ss", new int[] { -12, -2, 14, 4 });
		RIDGE.put("gfx/terobjs/ridges/mountain/se", new int[] { -2, -2, 14, 4 });
	}

	/** A tamed animal's square body from its picture names (Gob.resnames), or null for any other. */
	public static int[] box(String[] names) {
		if (names == null) return null;
		for (String n : names) {
			if (n == null) continue;
			for (Map.Entry<String, int[]> e : BOX.entrySet()) if (n.startsWith(e.getKey())) return e.getValue().clone();
		}
		return null;
	}

	/** The boxes a ridge piece blocks, or null if this is not one. */
	public static int[] ridge(String name) { return name == null ? null : RIDGE.get(name); }
}
