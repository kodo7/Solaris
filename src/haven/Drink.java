package haven;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import union.JSBotUtils;

/** The ~ key: one drink of water from a flask, a waterskin or a bucket. Can also do so by itself (an option). */
public class Drink extends Errand {
	static final String[] FROM = {"waterflask", "waterskin", "bucket-water"};
	static final int ENOUGH = 90, LOW = 40;
	private static final Pattern AMOUNT = Pattern.compile("\\((\\d+(?:\\.\\d+)?)\\s*/");

	/** What there is once per account. */
	static class Mine {
		long looked = 0, notBefore = 0;
		volatile long menuUntil = 0;
		volatile int answer = 0;		// 1: Drink was chosen, -1: it has no Drink
	}

	private static Mine my() {
		return Account.here().own(Mine.class);
	}

	private final boolean asked;

	private Drink(UI ui, boolean asked) {
		super(ui, "Drink");
		this.asked = asked;
	}

	public static void drink(UI ui) {
		if (ui.mainview == null || HiddenBag.inUse() || current() instanceof Drink) return;
		new Drink(ui, true).begin();
	}

	/** Called all the time by the game's own thread: is it time to drink? Never while anything else goes on. */
	static void tick(UI ui) {
		long now = System.currentTimeMillis();
		if (!Config.autoDrink || now - my().looked < 1000) return;
		my().looked = now;
		if (now < my().notBefore || ui.mainview == null || ui.menugrid == null || current() != null || HiddenBag.inUse() || ui.popupMenu != null) return;
		int stamina = stamina();
		if (stamina <= 0 || stamina >= LOW || busy() || scriptRuns()) return;
		Drink d = new Drink(ui, false);
		if (d.moving() || d.walkerRuns() || d.held() != null) return;
		my().notBefore = now + 60000;				// with nothing to drink, do not try all the time
		d.begin();
	}

	/** The key left of 1, whatever the keyboard layout calls it. */
	static boolean isKey(KeyEvent ev) {
		if (ev.isControlDown() || ev.isAltDown() || Config.profile) return false;
		int code = ev.getKeyCode();
		return code == KeyEvent.VK_BACK_QUOTE || code == KeyEvent.VK_DEAD_GRAVE || code == KeyEvent.VK_DEAD_TILDE
			|| "`~\u00a7\u00bd".indexOf(ev.getKeyChar()) >= 0;
	}

	static int stamina() {
		return JSBotUtils.my().playerStamina;
	}

	protected void work() throws InterruptedException {
		boolean opened = false;
		try {
			for (int t = 0; t < 1000 && (HiddenBag.inUse() || HiddenBag.closing(ui)); t += 20) if (!pause(20)) return;
			opened = openBag();
			if (!going()) return;
			List<Item> tried = new ArrayList<Item>();
			boolean any = false;
			int waited = 0;
			while (going()) {
				Item from = next(tried);
				if (from == null) {
					if (!opened || any || waited >= (HiddenBag.loading(ui) ? 1500 : 300)) break;	// the items come after the bag
					if (!pause(20)) return;
					waited += 20;
					continue;
				}
				tried.add(from);
				for (int sip = 0; sip < 12 && sip(from); sip++) {
					any = true;
					if (asked || stamina() >= ENOUGH) return;	// one press, one drink
				}
			}
			if (!any && going()) say("You have no water to drink.");
		} finally {
			if (opened) closeBag();
			if (!asked && stamina() >= LOW) my().notBefore = 0;
		}
	}

	/** Returns whether it had to be opened. */
	private boolean openBag() throws InterruptedException {
		synchronized (ui) {
			if (stopped || !HiddenBag.open(ui)) return false;
		}
		for (int t = 0; t < 2000 && ui.m_util.getInventory("Inventory") == null; t += 20) if (!pause(20)) break;
		return true;
	}

	private void closeBag() throws InterruptedException {
		for (int t = 0; t < 3000 && HiddenBag.opening() && UI.getInstance() == ui; t += 20) Thread.sleep(20);	// it is still on its way
		synchronized (ui) {
			HiddenBag.close(ui);
		}
	}

	/** Something with water in it, not one of these. */
	private Item next(List<Item> tried) {
		Item unsure = null;
		synchronized (ui) {
			List<Item> all = new ArrayList<Item>();
			Inventory inv = ui.m_util.getInventory("Inventory");
			for (Widget w = inv == null ? null : inv.child; w != null; w = w.next) if (w instanceof Item) all.add((Item) w);
			Widget eq = ui.m_util.findWindowWidget("Equipment");
			if (eq instanceof Equipory) for (Item i : ((Equipory) eq).equed) if (i != null) all.add(i);
			for (String name : FROM) {
				for (Item i : all) {
					if (!i.GetResName().contains(name) || tried.contains(i)) continue;
					Matcher m = i.tooltip == null ? null : AMOUNT.matcher(i.tooltip);
					if (m == null || !m.find()) {
						if (unsure == null) unsure = i;
					} else if (Double.parseDouble(m.group(1)) > 0) {
						return i;
					}
				}
			}
		}
		return unsure;
	}

	// The menu of the flask: answered as soon as it comes, and never shown.

	/** A new menu: the option to take right away, -1 to close it, or -2 when it is not for us. */
	static int choice(String[] options) {
		if (System.currentTimeMillis() > my().menuUntil) return -2;
		for (int i = 0; i < options.length; i++) {
			if (options[i].equals("Drink")) {
				my().menuUntil = 0;
				my().answer = 1;
				return i;
			}
		}
		if (!(current() instanceof Drink)) return -2;		// the player clicked something else meanwhile
		my().menuUntil = 0;
		my().answer = -1;
		return -1;
	}

	private boolean sip(Item from) throws InterruptedException {
		synchronized (ui) {
			if (!going() || ui.popupMenu != null || !ActionSearch.linked(from, from.parent)) return false;
			my().answer = 0;
			my().menuUntil = System.currentTimeMillis() + 2000;
			from.wdgmsg("iact", Coord.z);
		}
		for (int t = 0; t < 2000 && my().answer == 0; t += 20) if (!pause(20)) return false;
		if (my().answer != 1) return false;
		int before = stamina();
		for (int t = 0; t < 700 && !busy() && stamina() == before; t += 20) if (!pause(20)) return true;
		for (int t = 0; t < 15000 && busy(); t += 20) if (!pause(20)) return true;
		return true;
	}
}
