package union;

import java.util.TreeMap;

import union.jsbot.JSGUI_Button;
import union.jsbot.JSGUI_CheckBox;
import union.jsbot.JSGUI_Label;
import union.jsbot.JSGUI_TextEntry;
import union.jsbot.JSGUI_Window;

import haven.*;

/** Windows and buttons a script makes (jGUIWindow ...). They are built and taken away under the UI lock, as the server's windows are: a script runs on its own thread, and the screen must not draw one half made (the user, 2026-12-07). */
public class JSGUI {
	private static TreeMap<Integer, Widget> local_widgets = new TreeMap<Integer, Widget>();
	private static int local_index = 0;
	
	public static abstract class JSGUI_Widget {
		protected int wdgid;
		
		public JSGUI_Widget(int id) {
			wdgid = id;
		}
		
		protected Widget wdg() {
			Object wdg = local_widgets.get(wdgid);
			if (wdg instanceof Widget) {
				return (Widget) wdg;
			} else
				return null;
		}
		
		public boolean isActual() {
			return wdg() != null;
		}
		
		public void destroy() {
			synchronized (UI.instance) { wdg().destroyAll(); }
			local_widgets.remove(wdgid);
		}
	}
	
	public static JSGUI_Window createWindow(Coord pos, Coord size, String caption) {
		local_index++;
		Window wnd;
		synchronized (UI.instance) { wnd = new Window(pos, size, UI.instance.root, caption); }   // built while the screen is not drawing (else it can be drawn half made: "sz is null" crash)
		local_widgets.put(local_index, wnd);
		return new JSGUI_Window(local_index);	
	}
	
	public static JSGUI_Button createButton(JSGUI_Widget parent, Coord pos, int width, String text) {
		local_index++;
		Button btn;
		synchronized (UI.instance) { btn = new Button(pos, width, parent.wdg(), text); }   // built while the screen is not drawing (else it can be drawn half made: "sz is null" crash)
		local_widgets.put(local_index, btn);
		return new JSGUI_Button(local_index);	
	}
	
	public static JSGUI_Label createLabel(JSGUI_Widget parent, Coord pos, String text) {
		local_index++;
		Label lbl;
		synchronized (UI.instance) { lbl = new Label(pos, parent.wdg(), text); }   // built while the screen is not drawing (else it can be drawn half made: "sz is null" crash)
		local_widgets.put(local_index, lbl);
		return new JSGUI_Label(local_index);	
	}
	
	public static JSGUI_TextEntry createEntry(JSGUI_Widget parent, Coord pos, Coord size, String deftext) {
		local_index++;
		TextEntry entry;
		synchronized (UI.instance) { entry = new TextEntry(pos, size, parent.wdg(), deftext); }   // built while the screen is not drawing (else it can be drawn half made: "sz is null" crash)
		local_widgets.put(local_index, entry);
		return new JSGUI_TextEntry(local_index);
	}
	
	public static JSGUI_CheckBox createBox(JSGUI_Widget parent, Coord pos, String text) {
		local_index++;
		CheckBox cbox;
		synchronized (UI.instance) { cbox = new CheckBox(pos, parent.wdg(), text); }   // built while the screen is not drawing (else it can be drawn half made: "sz is null" crash)
		local_widgets.put(local_index, cbox);
		return new JSGUI_CheckBox(local_index);
	}
	
	public static JSGUI_Widget unWrapGUI_Widget(Object obj) {
		if (obj instanceof org.mozilla.javascript.Wrapper) {
			Object temp = ((org.mozilla.javascript.Wrapper)obj).unwrap();
			if (temp instanceof JSGUI_Widget)
				return (JSGUI_Widget) temp;
		}
		return null;
	}
}
