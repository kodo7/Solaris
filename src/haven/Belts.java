package haven;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/**
 * What is on the toolbars. Actions, scripts and menu buttons are the same for all characters of an account. Items
 * ("@n") are each character's own, as they are slots that the server keeps for that character; one lies over the
 * account's button in its place, which is back when the item is gone.
 *
 * Before 2027-01-02 each character had a file of its own for all of it. The first character with buttons in such a
 * file gives them to its account, and each one its items to itself. Those files are only read.
 */
class Belts {
	private static final String FROM = "from";	// the character whose old file the account's buttons came from

	private final Properties shared = new Properties(), items = new Properties();
	private File sharedFile, itemFile;		// no itemFile while the character's name is not known
	private String from;

	private static String key(int page, int slot) {
		return "belt_" + page + "_" + slot;
	}

	private static boolean isItem(String value) {
		return value.startsWith("@");
	}

	synchronized void load(String user, String charName) {
		boolean named = charName.length() > 0;
		sharedFile = ClientFiles.accountBelts(user);
		itemFile = named ? ClientFiles.itemBelts(charName) : null;
		read(sharedFile, shared);
		from = shared.getProperty(FROM);
		BeltPages.migrate(shared);
		read(itemFile, items);
		BeltPages.migrate(items);
		if (named)
			takeOld(charName);
	}

	private void takeOld(String charName) {
		Properties old = new Properties();
		read(ClientFiles.belts(charName), old);
		BeltPages.migrate(old);
		boolean first = (from == null), firstItems = !itemFile.exists(), gave = false, gaveItems = false;
		for (String k : old.stringPropertyNames()) {
			String v = old.getProperty(k);
			if (!k.startsWith("belt_") || (v.length() == 0))
				continue;
			if (isItem(v)) {
				if (firstItems) {
					items.setProperty(k, v);
					gaveItems = true;
				}
			} else if (first) {
				if (shared.getProperty(k, "").length() == 0)
					shared.setProperty(k, v);
				gave = true;
			}
		}
		if (gave) {
			from = charName;
			saveShared();
		}
		if (gaveItems)
			saveItems();
	}

	/** What is there: a resource's name, "@n" for an item, or nothing. */
	synchronized String get(int page, int slot) {
		String k = key(page, slot), item = items.getProperty(k, "");
		return (item.length() > 0) ? item : shared.getProperty(k, "");
	}

	/** Puts something there, or takes away what is there. */
	synchronized void set(int page, int slot, String value) {
		String k = key(page, slot);
		if (isItem(value)) {
			items.setProperty(k, value);
			saveItems();
			return;
		}
		boolean wasItem = items.remove(k) != null;
		if (wasItem)
			saveItems();
		if (value.length() > 0)
			shared.setProperty(k, value);
		else if (wasItem)
			return;			// only the item goes, not the account's button under it
		else
			shared.remove(k);
		saveShared();
	}

	private void saveShared() {
		if (from != null)
			shared.setProperty(FROM, from);
		write(sharedFile, shared, "Toolbar buttons of an account");
	}

	private void saveItems() {
		write(itemFile, items, "Toolbar items of a character");
	}

	private static void read(File f, Properties into) {
		into.clear();
		if (f == null)
			return;
		try (InputStream in = new FileInputStream(f)) {
			into.load(in);
		} catch (FileNotFoundException e) {
			// nothing saved yet
		} catch (IOException e) {
			System.out.println("[belts] could not read " + f + ": " + e);
		}
	}

	private static void write(File f, Properties p, String what) {
		if (f == null)
			return;
		try (OutputStream out = new FileOutputStream(f)) {
			p.store(out, what);
		} catch (IOException e) {
			System.out.println("[belts] could not save " + f + ": " + e);
		}
	}
}
