package haven;

import java.awt.Color;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ctrl+F: a window that searches every action in the menu grid. */
public class ActionSearch {
    static final int WIDTH = 380, ROWS = 14, ROW_H = 22;

    /** What there is once per account. */
    static class Mine {
        SearchWindow wnd = null;
    }

    /** Is this widget still in there? (A removed one keeps its "parent", so that does not tell.) */
    static boolean linked(Widget w, Widget parent) {
        if (w == null || parent == null) return false;
        synchronized (parent.ui) {
            for (Widget c = parent.child; c != null; c = c.next) if (c == w) return true;
        }
        return false;
    }

    /** Opens the window, goes back to it when it is open already, and closes it the second time. */
    public static void toggle(UI ui) {
        Mine my = Account.here().own(Mine.class);
        SearchWindow wnd = my.wnd;
        if (!linked(wnd, ui.root)) {
            my.wnd = new SearchWindow(ui.root, ui.root.focused);
        } else if (ui.root.focused == wnd) {
            wnd.close();
        } else {
            wnd.raise();
            wnd.grab();
        }
    }

    /** The add-on that did this before it was built in calls this one. There is nothing left for it to do. */
    public static void watch() {
    }

    // ---- the actions ---------------------------------------------------------------------

    static class Action {
        final Resource res;
        final String name, path;
        final boolean menu;
        final String nname, nall;               // for comparing
        Tex tname, tpath;

        Action(Resource res, String name, String path, boolean menu) {
            this.res = res;
            this.name = name;
            this.path = path;
            this.menu = menu;
            this.nname = norm(name);
            this.nall = norm(path + " " + name);
        }
    }

    /**
     * How well a name fits what was typed, both normed: 0 is best, -1 is not at all. nall is the name together with
     * whatever else it is found by.
     */
    static int rank(String nname, String nall, String q, String[] words) {
        if (q.isEmpty()) return 0;
        if (nname.equals(q)) return 0;
        if (nname.startsWith(q)) return 1;
        boolean starts = true, inName = true, inAll = true;
        for (String w : words) {
            starts &= (" " + nname).contains(" " + w);
            inName &= nname.contains(w);
            inAll &= nall.contains(w);
        }
        if (starts) return 2;
        if (inName) return 3;
        if (inAll) return 4;
        String letters = q.replace(" ", "");
        if (nname.replace(" ", "").contains(letters)) return 5;
        // fuzzy: the letters in this order, best as the first letters of words ("ddd")
        StringBuilder initials = new StringBuilder();
        for (String w : nname.split(" ")) if (!w.isEmpty()) initials.append(w.charAt(0));
        if (inOrder(letters, initials.toString())) return 6;
        return inOrder(letters, nname) ? 7 : -1;
    }

    /** Are all these letters in there, in this order? */
    private static boolean inOrder(String letters, String s) {
        int at = 0;
        for (int i = 0; i < letters.length(); i++) {
            at = s.indexOf(letters.charAt(i), at) + 1;
            if (at == 0) return false;
        }
        return true;
    }

    /** Lower case, words separated by one space, "Ranger's" = "rangers". */
    static String norm(String s) {
        return s.toLowerCase().replaceAll("['\u2019`]", "").replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Everything that can be reached in the menu grid right now. */
    static List<Action> actions(UI ui) {
        Set<Resource> all = new LinkedHashSet<Resource>();
        synchronized (ui.sess.glob.paginae) {
            all.addAll(ui.sess.glob.paginae);
        }
        // The server sends the actions; the menus they are in are only known as their parents.
        Set<Resource> menus = new HashSet<Resource>();
        for (Resource r : new ArrayList<Resource>(all)) {
            for (Resource p = parent(r); p != null && menus.add(p); p = parent(p)) all.add(p);
        }
        List<Action> ret = new ArrayList<Action>();
        for (Resource r : all) {
            Resource.AButton b = button(r);
            if (b == null || b.name == null) continue;
            boolean menu = menus.contains(r);
            if (!menu && (b.ad == null || b.ad.length == 0)) continue;      // an empty menu
            StringBuilder path = new StringBuilder();
            int depth = 0;
            for (Resource p = parent(r); p != null && depth++ < 10; p = parent(p)) {
                Resource.AButton pb = button(p);
                if (pb == null) break;
                path.insert(0, pb.name + (path.length() > 0 ? " > " : ""));
            }
            ret.add(new Action(r, b.name, path.toString(), menu));
        }
        return ret;
    }

    private static Resource.AButton button(Resource r) {
        return (r == null || r.loading) ? null : r.layer(Resource.action);
    }

    private static Resource parent(Resource r) {
        Resource.AButton b = button(r);
        return b == null ? null : b.parent;
    }

    static List<Action> find(List<Action> all, String text) {
        final String q = norm(text);
        String[] words = q.split(" ");
        final Map<Action, Integer> score = new HashMap<Action, Integer>();
        List<Action> ret = new ArrayList<Action>();
        for (Action a : all) {
            int s = rank(a.nname, a.nall, q, words);
            if (s < 0) continue;
            score.put(a, s);
            ret.add(a);
        }
        Collections.sort(ret, new Comparator<Action>() {
            public int compare(Action a, Action b) {
                int d = score.get(a) - score.get(b);
                if (d == 0 && a.menu != b.menu) d = a.menu ? 1 : -1;
                if (d == 0) d = a.name.compareToIgnoreCase(b.name);
                return d != 0 ? d : a.path.compareToIgnoreCase(b.path);
            }
        });
        return ret;
    }

    // ---- the window ----------------------------------------------------------------------

    static class SearchWindow extends Window {
        static Coord lastpos = null;
        final Widget before;                    // had the keyboard before us
        final TextEntry entry;
        final Results list;

        SearchWindow(Widget root, Widget before) {
            super(Coord.z, new Coord(WIDTH, 26 + ROWS * ROW_H), root, "Search actions");
            this.before = before;
            justclose = true;
            entry = new TextEntry(Coord.z, new Coord(WIDTH, 20), this, "") {
                public void activate(String text) {
                    list.run(list.sel);
                }

                public boolean keydown(KeyEvent ev) {
                    switch (ev.getKeyCode()) {
                    case KeyEvent.VK_UP:        buf.allsel = false; list.move(-1); return true;
                    case KeyEvent.VK_DOWN:      buf.allsel = false; list.move(1); return true;
                    case KeyEvent.VK_PAGE_UP:   list.move(-ROWS); return true;
                    case KeyEvent.VK_PAGE_DOWN: list.move(ROWS); return true;
                    }
                    return super.keydown(ev);
                }

                public boolean type(char c, KeyEvent ev) {
                    super.type(c, ev);
                    return true;                // nothing typed here is a hotkey
                }
            };
            list = new Results(new Coord(0, 26), new Coord(WIDTH, ROWS * ROW_H), this);
            if (!restored()) {
                if (lastpos == null) lastpos = root.sz.add(sz.inv()).div(2);
                c = new Coord(Math.max(0, Math.min(lastpos.x, root.sz.x - sz.x)),
                              Math.max(0, Math.min(lastpos.y, root.sz.y - sz.y)));
            }
            grab();
        }

        void grab() {
            setfocus(entry);
            parent.setfocus(this);
        }

        void close() {
            ui.destroy(this);
        }

        public void destroy() {
            lastpos = c;
            Widget root = parent;
            super.destroy();
            if (before != this && linked(before, root) && before.visible) root.setfocus(before);
        }
    }

    static class Results extends Widget {
        static final Color GRAY = new Color(170, 170, 170);
        final SearchWindow wnd;
        List<Action> all = new ArrayList<Action>(), shown = new ArrayList<Action>();
        String query = null;
        long read = 0;
        int sel = 0, top = 0;
        Action pressed = null;                  // the left button went down on it
        boolean dragging = false;               // and has left its row since: it is on its way to a toolbar
        Tex none;
        private Resource ttres = null;          // what the tooltip was drawn for, and its letter then
        private char ttkey;
        private Text tt = null;

        Results(Coord c, Coord sz, SearchWindow wnd) {
            super(c, sz, wnd);
            this.wnd = wnd;
        }

        /** Follows what is typed, and what the server adds to the menu meanwhile. */
        void refresh() {
            long now = System.currentTimeMillis();
            String text = wnd.entry.text;
            boolean typed = !text.equals(query), reread = now - read > 1000;
            if (!typed && !reread) return;
            Resource cur = (typed || sel >= shown.size()) ? null : shown.get(sel).res;
            if (reread) {
                Map<Resource, Action> old = new HashMap<Resource, Action>();
                for (Action a : all) old.put(a.res, a);
                List<Action> fresh = actions(ui);
                for (int i = 0; i < fresh.size(); i++) {        // keep the ones with drawn text
                    Action o = old.get(fresh.get(i).res), n = fresh.get(i);
                    if (o != null && o.name.equals(n.name) && o.path.equals(n.path) && o.menu == n.menu) fresh.set(i, o);
                }
                all = fresh;
                read = now;
            }
            query = text;
            shown = find(all, text);
            if (typed) {
                sel = top = 0;
            } else {
                for (int i = 0; i < shown.size(); i++) if (shown.get(i).res == cur) sel = i;
                limit();
            }
        }

        void limit() {
            sel = Math.max(0, Math.min(sel, shown.size() - 1));
            top = Math.max(0, Math.min(top, shown.size() - ROWS));
        }

        void move(int d) {
            refresh();
            sel += d;
            limit();
            if (sel < top) top = sel;
            if (sel >= top + ROWS) top = sel - ROWS + 1;
        }

        void run(int i) {
            refresh();
            if (i < 0 || i >= shown.size()) return;
            Action a = shown.get(i);
            wnd.close();
            try {
                ui.menugrid.use(a.res);         // exactly what a click in the menu does
            } catch (RuntimeException e) {
                System.out.println("[Action search] \"" + a.name + "\" failed:");
                e.printStackTrace();
            }
        }

        /** The icon at the cursor, over everything else, as in the menu grid. */
        private void drawDragged() {
            Resource.Image img = pressed.res.layer(Resource.imgc);
            if (img == null) return;
            final Tex icon = img.tex();
            ui.drawafter(new UI.AfterDraw() {
                public void draw(GOut g) {
                    g.image(icon, ui.mc.sub(icon.sz().div(2)));
                }
            });
        }

        public void draw(GOut g) {
            refresh();
            if (dragging && ui.grabbingmouse(this)) drawDragged();   // not while the closed window fades out
            g.chcolor(0, 0, 0, 140);
            g.frect(Coord.z, sz);
            g.chcolor();
            if (shown.isEmpty()) {
                if (none == null) none = Text.render("No action found", GRAY).tex();
                g.image(none, new Coord(6, 4));
                return;
            }
            for (int i = top; i < shown.size() && i < top + ROWS; i++) {
                Action a = shown.get(i);
                int y = (i - top) * ROW_H;
                if (i == sel) {
                    g.chcolor(90, 120, 190, 170);
                    g.frect(new Coord(0, y), new Coord(sz.x, ROW_H));
                    g.chcolor();
                }
                Resource.Image img = a.res.layer(Resource.imgc);
                if (img != null) g.image(img.tex(), new Coord(2, y + 1), new Coord(20, 20));
                if (a.tname == null) {
                    a.tname = Text.render(a.menu ? a.name + "  (menu)" : a.name).tex();
                    a.tpath = Text.render(a.path.isEmpty() ? " " : a.path, GRAY).tex();
                }
                int ty = y + (ROW_H - a.tname.sz().y) / 2, right = sz.x - 10;
                g.image(a.tname, new Coord(28, ty));
                int px = Math.max(28 + a.tname.sz().x + 12, right - a.tpath.sz().x);
                if (px < right) g.reclip(new Coord(px, y), new Coord(right - px, ROW_H)).image(a.tpath, new Coord(0, ty - y));
            }
            if (shown.size() > ROWS) {
                int h = Math.max(12, sz.y * ROWS / shown.size());
                g.chcolor(200, 200, 200, 150);
                g.frect(new Coord(sz.x - 5, (sz.y - h) * top / (shown.size() - ROWS)), new Coord(4, h));
                g.chcolor();
            }
        }

        private int row(Coord c) {
            if (c.x < 0 || c.y < 0 || c.x >= sz.x || c.y >= sz.y) return -1;
            int i = top + c.y / ROW_H;
            return i < shown.size() ? i : -1;
        }

        /** Does the row at c show this action? */
        private boolean on(Coord c, Action a) {
            int i = row(c);
            return i >= 0 && shown.get(i).res == a.res;
        }

        /** The menu grid's tooltip, with the description at once. */
        public Object tooltip(Coord c, boolean again) {
            int i = dragging ? -1 : row(c);     // it would cover the dragged icon
            if (i < 0) return null;
            Resource res = shown.get(i).res;
            char key = MenuGrid.letter(res);
            if (res != ttres || key != ttkey) {
                tt = MenuGrid.rendertt(res, true);
                ttres = res;
                ttkey = key;
            }
            return tt;
        }

        public boolean mousedown(Coord c, int button) {
            wnd.raise();
            wnd.grab();
            if (button == 1) {
                int i = row(c);
                pressed = (i < 0) ? null : shown.get(i);
                dragging = false;
                if (i >= 0) sel = i;
                ui.grabmouse(this);
            }
            return true;
        }

        public void mousemove(Coord c) {
            if (pressed != null && !on(c, pressed)) dragging = true;
        }

        public boolean mouseup(Coord c, int button) {
            if (button != 1) return true;       // another button does not end a drag
            Action a = pressed;
            boolean dragged = dragging;
            pressed = null;
            dragging = false;
            ui.grabmouse(null);
            if (a == null) return true;
            if (!dragged && on(c, a))
                run(row(c));
            else if (!ui.mc.isect(wnd.c, wnd.sz))       // a toolbar under this window is out of sight
                ui.dropthing(ui.root, ui.mc, a.res);
            return true;
        }

        public boolean mousewheel(Coord c, int amount) {
            refresh();
            top += amount * 3;
            limit();
            return true;
        }
    }
}
