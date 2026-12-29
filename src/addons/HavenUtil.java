/*
 * This file is code made for modifying the Haven and Hearth client.
 * Copyright (c) 2012-2015 Xcom (Sahand Hesar) <sahandhesar@gmail.com>
 *  
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This code is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this code.  If not, see <http://www.gnu.org/licenses/>.
*/

// Solaris: trimmed from Loontick's Union client (addons/HavenUtil.java) to the
// helpers the pathfinder and the script commands use. The rest of the library
// arrives with the add-ons picked in stage 3.

package addons;

import haven.Account;
import haven.LinMove;
import java.util.ArrayList;
import java.util.List;

import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.awt.geom.Line2D;
import java.awt.Point;
import java.awt.Graphics;
import java.awt.Color;

import haven.*;

public class HavenUtil{
	public UI m_ui;
	
	//main variables
	// volatile: these are set by one thread (a click, Stop, a script) and read by another (the walker),
	// so a Stop is seen at once (the user, 2026-12-04)
	public volatile boolean stop = true;
	public volatile boolean pathing = false;
	
	public volatile boolean running = false;
	public volatile boolean PFrunning = false;
	
	public HavenUtil(UI u){
		m_ui = u;
	}
	
	public void stop(int button){
		if(button == 1 || button == 3){
			stop = true;
			pathing = false;
		}
	}
	
	public void forceStop(){
		stop = true;
		pathing = false;
		
		running = false;
		PFrunning = false;
		
		update();
	}
	
	public void wait(int time){
		try{
			Thread.sleep(time);
		}catch(InterruptedException e){
			// a script was stopped (Stop All Scripts) while it waited on the pathfinder: end the walk now
			// (the script engine has its own stop flag; the user, 2026-12-04)
			stop = true;
			pathing = false;
		}
	}
	
	public void update(){
		turnBotIconOn(running);
	}
	
	public void running(boolean setRunning){
		running = setRunning;
		update();
	}
	
	public Rectangle coordToTileRect(Coord p1, Coord p2){
		p1 = p1.div(11).mul(11);
		p2 = p2.div(11).mul(11);
		
		int smallestX = p1.x;
		int largestX = p2.x + 11;
		
		int smallestY = p1.y;
		int largestY = p2.y + 11;
		
		if(p2.x < p1.x){
			smallestX = p2.x;
			largestX = p1.x + 11;
		}
		
		if(p2.y < p1.y){
			smallestY = p2.y;
			largestY = p1.y + 11;
		}
		
		return new Rectangle(smallestX, smallestY, largestX - smallestX, largestY - smallestY);
	}
	
	public void clickWorldObject(int button, Gob object){
		if(object == null) return;
		
		//Coord sz = m_ui.mainview.sz;
		//Coord sc = new Coord((int) Math.round(Math.random() * 200 + sz.x / 2 - 100), (int) Math.round(Math.random() * 200 + sz.y / 2 - 100));
		Coord oc = object.getr();
					
		m_ui.mainview.wdgmsg("click", new Coord(400, 300), oc, button, 0, object.id, oc);
	}
	
	public void clickWorld(int button, Coord c){
		m_ui.mainview.wdgmsg("click", new Coord(0, 0), c, button, 0);
	}
	
	public void clickWorld(int button, Coord c, int mod){
		if(stop) return;
		m_ui.mainview.wdgmsg("click", new Coord(0, 0), c, button, mod);
	}
	
	public String getCursor(){
		return m_ui.root.getcurs(m_ui.mainview.mousepos).name;
	}
	
	public Gob getPlayerGob(){
		Gob player = null;
		try{
			player = m_ui.mainview.glob.oc.getgob(m_ui.mainview.playergob);
		}catch(Exception e){
			System.out.println("Player gob error in mapview.");
		}
		int count = 0;
		while(player == null && !stop){
			wait(100);
			try{
				player = m_ui.mainview.glob.oc.getgob(m_ui.mainview.playergob);
			}catch(Exception e){
				System.out.println("Player gob error in mapview.");
			}
			count++;
			if(count > 50){
				stop = true;
			}
		}
		return player;
	}
	
	public Coord getPlayerCoord(){
		try{
			return getPlayerGob().getr();
		}catch(Exception e){
			while(getPlayerGob() == null && !stop) wait(100);
			if(stop) return null;
		}
		
		return getPlayerGob().getr();
	}
	
	private final int[] m_lags = new int[8];
	private int m_lagCount = 0;
	/** How long finding the last path took. */
	volatile int m_pathTime = 100;

	/** Where the character is right now; getPlayerCoord is where its last step began, until that ends. */
	public Coord getPlayerNow() {
		Gob g = this.getPlayerGob();
		return g == null ? this.getPlayerCoord() : g.getc();
	}

	/** The step the character (or what it rides) is making, null when it stands still. */
	public LinMove playerStep() {
		Gob g = this.getPlayerGob();
		Moving m = g == null ? null : g.getattr(Moving.class);
		for (int i = 0; i < 3 && m instanceof Following; i++) {
			g = ((Following) m).tgt();
			m = g == null ? null : g.getattr(Moving.class);
		}
		return m instanceof LinMove ? (LinMove) m : null;
	}

	/** Where the character will be in so many milliseconds. */
	public Coord playerIn(double ms) {
		LinMove step = this.playerStep();
		return step == null ? this.getPlayerNow() : step.in(ms);
	}

	static Coord towards(Coord a, Coord b, double far) {
		double d = a.dist(b);
		if (d <= far) return b;
		return new Coord((int) Math.round(a.x + (b.x - a.x) * far / d), (int) Math.round(a.y + (b.y - a.y) * far / d));
	}

	/** It took so long from a click until the character went there. */
	synchronized void addLag(long ms) {
		this.m_lags[this.m_lagCount++ % this.m_lags.length] = (int) Math.min(ms, 1000L);
	}

	/** The shortest of the last ones. */
	synchronized int getLag() {
		int n = Math.min(this.m_lagCount, this.m_lags.length), min = 300;
		for (int i = 0; i < n; i++) min = Math.min(min, this.m_lags[i]);
		return n == 0 ? 60 : min;
	}

	/** Is the straight way to "to" free, from here and from where the character gets until a click counts? */
	public boolean freeFromHere(Coord to, boolean boatTravel, ArrayList<Rectangle> rects) {
		LinMove step = this.playerStep();
		Coord at = step == null ? this.getPlayerNow() : step.in(0);
		if (at == null) return false;
		if (step == null) return this.freePath(at, to, boatTravel, rects);
		double far = Math.min(at.dist(step.end()), step.speed() * Math.max(250, this.getLag() * 1.5));
		for (double d = 0; ; d += 3) {
			if (!this.freePath(towards(at, step.end(), Math.min(d, far)), to, boatTravel, rects)) return false;
			if (d >= far) return true;
		}
	}

	public boolean checkPlayerWalking(){
		Gob g = getPlayerGob();
			if (g.checkWalking()){
				return true;
			}
			
		return false;
	}
	
	public boolean checkPlayerCarry(){
		Gob g = getPlayerGob();
		for(String name : g.resnames()){
			if(name.contains("/banzai/")){
				return true;
			}
		}
		return false;
	}
	
	public boolean checkPlayerSitting(){
		Gob g = getPlayerGob();
		for(String name : g.resnames()){
			if(name.contains("/sitting/")){
				return true;
			}
		}
		
		return false;
	}
	
	public boolean objectLifted(Gob g){
		Moving m = g.getattr(Moving.class);
		if(m != null && m instanceof Following) return true;
		
		return false;
	}
	
	public Gob getPlayerLiftedObject(){
		int playerID = getPlayerGob().id;
		
		for(Gob g : allGobs()){
			Moving m = g.getattr(Moving.class);
			if(m != null && m instanceof Following){
				//System.out.println(g.resname() );
				Following f = (Following)m;
				//System.out.println(f.tgt );
				if(f.tgt == playerID) return g;
			}
		}
		
		return null;
	}
	
	String getResName(Indir<Resource> indir){
		if(indir.get() != null) {
			return indir.get().name;
		}else{
			int count = 0;
			while(indir.get() == null && count < 1000){wait(50); count++;}
			
			if(indir.get() != null) return indir.get().name;
		}
		return "";
	}
	
	////////////////////////// buffs ///////////////////////////////
	
	boolean checkBuff(String name){
		if(m_ui.mainview == null){
			return false;
		}
		if(m_ui.mainview.glob == null){
			return false;
		}
		
		synchronized (m_ui.mainview.glob.buffs) {
			for(Buff b : m_ui.mainview.glob.buffs.values()) {
				Indir<Resource> ir = b.res;
				if(getResName(b.res).contains(name)){
					return true;
				}
			}
		}
		
		return false;
	}
	
	public void toggleBotIcon(){
		int k = -4;
		
		if(checkBuff("eye")){
			m_ui.mainview.glob.buffs.remove(k);
		}else{
			Buff buff = new Buff(k, Resource.load("paginae/act/eye").indir());
			buff.major = true;
			m_ui.mainview.glob.buffs.put(k, buff);
		}
	}
	
	public void turnBotIconOn(boolean turnon){
		if(turnon)
			if(!checkBuff("eye"))
				toggleBotIcon();
		if(!turnon)
			if(checkBuff("eye"))
				toggleBotIcon();
	}
	
	public boolean findObject(Gob object){
		synchronized(m_ui.mainview.glob.oc){
			for(Gob g : m_ui.mainview.glob.oc){
				if(object.id == g.id) return true;
			}
		}
		
		return false;
	}
	
	public ArrayList<Gob> allGobs(){
		ArrayList<Gob> list = new ArrayList<Gob>();
		synchronized(m_ui.mainview.glob.oc){
			for(Gob g : m_ui.mainview.glob.oc){
				list.add(g);
			}
		}
		return list;
	}
	
	public Gob findClosestObject(String str){
		return findClosestObject(new String[]{str}, 0, null, null);
	}
	
	public Gob findClosestObject(String[] str){
		return findClosestObject(str, 0, null, null);
	}
	
	public Gob findClosestObject(String str, int range){
		return findClosestObject(new String[]{str}, range, null, null);
	}
	
	public Gob findClosestObject(String[] str, int range){
		return findClosestObject(str, range, null, null);
	}
	
	public Gob findClosestObject(String[] str, Coord from){
		return findClosestObject(str, 0, from, null);
	}
	
	public Gob findClosestObject(String str, Coord from){
		return findClosestObject(new String[]{str}, 0, from, null);
	}
	
	public Gob findClosestObject(String[] str, int range, Coord from){
		return findClosestObject(str, range, from, null);
	}
	
	public Gob findClosestObject(String str, int range, Coord from){
		return findClosestObject(new String[]{str}, range, from, null);
	}
	
	public Gob findClosestObject(String str, Coord p1, Coord p2){
		return findClosestObject(new String[]{str}, 0, null, coordToTileRect(p1, p2) );
	}
	
	public Gob findClosestObject(String str, Coord p1, Coord p2, Coord from){
		return findClosestObject(new String[]{str}, 0, from, coordToTileRect(p1, p2) );
	}
	
	public Gob findClosestObject(String[] str, int range, Coord from, Rectangle rect){
		Gob gob = null;
		ArrayList<Gob> list = allGobs();
		double min = Integer.MAX_VALUE;
		if(from == null) from = getPlayerCoord();
		
		for(Gob g : list){
			for(String s : str){
				if(g.resname().contains(s)){
					if(range == 0 || g.getr().dist(from) <= range){
						double dist = g.getr().dist(from);
						
						if(rect == null || rect.contains(g.getr().x, g.getr().y)){
							if(dist < min){
								gob = g;
								min = dist;
							}
						}
					}
				}
			}
		}
		
		return gob;
	}
	
	public Widget findWindowWidget(String name){
		for(Widget w = m_ui.root.child; w != null; w = w.next){
			if (!(w instanceof Window))
				continue;
			if(((Window)w).cap == null)
				continue;
			if(((Window)w).cap.text == null)
				continue;
			if(!((Window)w).cap.text.equals(name))
				continue;
			
			return w;
		}
		
		return null;
	}
	
	public Inventory getInventory(String name){
		Widget inv = null;
		
		Widget w = findWindowWidget(name);
		
		if(w == null) return null;
		
		for(Widget wdg = w.child; wdg != null; wdg = wdg.next) {
			if(wdg instanceof Inventory){
				inv = wdg;
			}
		}
		
		if(inv != null) return (Inventory)inv;
		
		return null;
	}
	
	public ArrayList<Shopbox> getBarterStandShopbox(){
		
		ArrayList<Shopbox> list = new ArrayList<Shopbox>();
		
		Widget w = findWindowWidget("Barter Stand");
		
		if(w == null) return null;
		
		for(Widget wdg = w.child; wdg != null; wdg = wdg.next) {
			if(wdg instanceof Shopbox){
				list.add((Shopbox)wdg);
			}
		}
		
		if(list.size() >= 5) return list;
		
		return null;
	}
	
	public void closeWindow(String name) {
		Widget w = findWindowWidget(name);
		
		if(w == null) return;
		
		for(Widget wdg = w.child; wdg != null; wdg = wdg.next) {
			if(wdg instanceof IButton){
				wdg.wdgmsg("activate");
				return;
			}
		}
	}
	
	public void autoCloseWindow(String name){
		closeWindow(name);
		while(windowOpen(name) && !stop) wait(100);
	}
	
	public boolean windowOpen(String name){
		Widget w = findWindowWidget(name);
		
		if(w == null) return false;
		
		return true;
	}
	
	////////////////////////  Flower Menu  ///////////////////////////////
	
	public boolean flowerMenuReady(){
		return m_ui.popupMenu != null;
	}
	
	public ArrayList<Item> getItemsFromBag(){
		Inventory inv = getInventory("Inventory");
		ArrayList<Item> list = new ArrayList<Item>();
		
		if(inv == null) return list;
		
		for(Widget wdg = inv.child; wdg != null; wdg = wdg.next){
			if(wdg instanceof Item){
				Item i = (Item)wdg;
				list.add(i);
			}
		}
		return list;
	}
	
	public ArrayList<Item> getItemsFromBag(String str){
		Inventory inv = getInventory("Inventory");
		ArrayList<Item> list = new ArrayList<Item>();
		
		if(inv == null) return list;
		
		for(Widget wdg = inv.child; wdg != null; wdg = wdg.next){
			if(wdg instanceof Item){
				Item i = (Item)wdg;
				if(i.GetResName().contains(str) )
					list.add(i);
			}
		}
		return list;
	}
	
	public void dropItemOnGround(Item item){
		if(item == null) return;
		item.wdgmsg("drop", new Object[]{Coord.z});
	}
	
	public void transferItem(Item item){
		if(item == null) return;
		item.wdgmsg("transfer", new Object[]{Coord.z});
	}
	
	public int getPlayerBagSpace(){
		Inventory bag = getInventory("Inventory");
		
		if(bag == null)
			return -1;
		
		int items = itemCount(bag);
		int bagSize = bag.isz.x * bag.isz.y;
		
		return bagSize - items;
	}
	
	public int itemCount(Inventory inv){
		int count = 0;
		
		for(Widget item = inv.child; item != null; item = item.next){
			if(item instanceof Item){
				int size = (item.sz.x / 30) * (item.sz.y / 30);
				count += size;
			}
		}
		return count;
		
	}
	
	/////////////////////////// pathing /////////////////////////////
	
	public int pathSize(Coord c){
		pathing = true;
		PFrunning = true;
		PathWalker walk = new PathWalker(this, c, true);
		return walk.pathSize(c);
	}
	
	public Coord[] pathPoints(Coord c){
		pathing = true;
		PFrunning = true;
		PathWalker walk = new PathWalker(this, c, true);
		return walk.pathPoints(c);
	}
	
	public void walkTo(Gob g){
		walkTo(g, null);
	}
	
	public void walkTo(Gob g, ArrayList<Gob> ignoreList){
		if(stop) return;
		if(!PFrunning){
			pathing = true;
			PFrunning = true;
			PathWalker walk = new PathWalker(this, g);
			walk.m_ignoreGobs = ignoreList;
			walk.start();
		}
		
		while(PFrunning && !stop){
			wait(50);
		}
		if(stop) pathing = false;
	}
	
	public void walkTo(Coord c){
		if(stop) return;
		if(!PFrunning){
			pathing = true;
			PFrunning = true;
			PathWalker walk = new PathWalker(this, c);
			walk.start();
		}
		
		while(PFrunning && !stop){
			wait(50);
		}
		if(stop) pathing = false;
	}
	
	public Rectangle gobToNegRect(Gob g){
		return gobToNegRect(g, 0);
	}
	
	public Rectangle gobToNegRect(Gob g, int expanded){
		Coord offcet = new Coord();
		Coord size = new Coord();
		
		if(!kritterFix(g, offcet, size) ){
			Resource.Neg neg = g.getneg();
			if(neg == null){
				//System.out.println("Error neg");
				return null;
			}
			
			offcet = neg.bc.sub(expanded, expanded);
			size = neg.bs.add(expanded*2, expanded*2);
		}
		
		/*Resource.Neg neg = g.getneg();
		if(neg == null) return new Rectangle();*/
		
		return new Rectangle(offcet.x, offcet.y, size.x, size.y);
	}
	
	public ArrayList<Rectangle> getAllCorrectedHitboxes(boolean boatTravel, boolean claims){
		return getAllCorrectedHitboxes(boatTravel, claims, null);
	}
	
	public ArrayList<Rectangle> getAllCorrectedHitboxes(boolean boatTravel, boolean claims, Gob[] excludeList){
		Rectangle selfHitbox = null;
		
		if(boatTravel){
			selfHitbox = new Rectangle(-14, -14, 26, 26);
		}else{
			selfHitbox = new Rectangle(-2, -2, 4, 4);
		}
		
		return getAllHitboxes(boatTravel, claims, selfHitbox, excludeList);
	}
	
	public ArrayList<Rectangle> getAllHitboxes(boolean boatTravel, boolean claims){ // exluding self hitbox
		return getAllHitboxes(boatTravel, claims, null, null);
	}
	
	public ArrayList<Rectangle> getAllHitboxes(boolean boatTravel, boolean claims, Rectangle selfHitbox, Gob[] excludeList){ // exluding self hitbox
		ArrayList<Rectangle> hitbox = new ArrayList<Rectangle>();
		hitbox.addAll(getAllObjectRectangles(excludeList));
		
		if(selfHitbox != null) hitboxCorrect(hitbox, selfHitbox); // corrects hitbox arraylist without returning the object
		
		hitbox.addAll(getAllPathableTileRectangles(boatTravel, null, null));
		
		if(claims) hitbox.addAll(getAllClaimRectangles(boatTravel, false) );
		
		return hitbox;
	}
	
	public void hitboxCorrect(ArrayList<Rectangle> hitbox, Rectangle selfHitbox){
		for(Rectangle r : hitbox){
			//rects.add(new Rectangle(r.x + selfHitbox.x, r.y + selfHitbox.y, r.width + selfHitbox.width, r.height + selfHitbox.height));
			r.x += selfHitbox.x;
			r.y += selfHitbox.y;
			r.width += selfHitbox.width;
			r.height += selfHitbox.height;
		}
	}
	
	/** Our own hearth fire: the only one that we can walk onto. The fires of kin show a name too, but they are solid. */
	public boolean ownHearth(Gob g) {
		if (!g.resname().equals("gfx/terobjs/hearth-play")) return false;
		KinInfo k = g.getattr(KinInfo.class);
		return Account.here().isHome(k == null ? null : k.name, g.getr(), this.getPlayerCoord());
	}

	/** Our own hearth fire, if we see it, and this other thing: what does not stop us on the way. */
	public Gob[] walkable(Gob other) {
		ArrayList<Gob> list = new ArrayList<Gob>();
		if (other != null) list.add(other);
		for (Gob g : this.allGobs()) if (this.ownHearth(g)) list.add(g);
		return list.toArray(new Gob[list.size()]);
	}

	public ArrayList<Rectangle> getAllObjectRectangles(Gob[] excludeList){
		Gob player = getPlayerGob();
		ArrayList<Rectangle> negRec = new ArrayList<Rectangle>();
		ArrayList<Gob> allGob = allGobs();
		for(Gob g : allGob ){
			String name = g.resname();
			
			if( g == player ) continue;
			
			if( name.contains("/plants/") ) continue;
			if( name.contains("/items/") ) continue;
			if( name.equals("gfx/terobjs/trees/log") ) continue;
			if( name.equals("gfx/terobjs/blood") ) continue;
			if( name.equals("gfx/terobjs/claim") ) continue;
			if( name.equals("gfx/terobjs/anthill-r") ) continue;
			if( (name.contains("/gates/") && g.GetBlob(0) == 2) ) continue;
			if(objectLifted(g) ) continue;
			
			if(excludeList != null){
				boolean exclude = false;
				for(Gob test : excludeList){
					if(g.id == test.id){
						exclude = true;
						break;
					}
				}
				if(exclude) continue;
			}
			
			int[] ridge = ServerShapes.ridge(name);	// a ridge: the ground the server blocks (its edge, and a cliff face's whole tile)
			if(ridge != null){
				for(int i = 0; i + 3 < ridge.length; i += 4)
					negRec.add(new Rectangle(g.getr().x + ridge[i], g.getr().y + ridge[i+1], ridge[i+2], ridge[i+3]));
				continue;
			}
			
			Coord offcet = new Coord();
			Coord size = new Coord();
			
			if(!kritterFix(g, offcet, size) ){
				Resource.Neg neg = g.getneg();
				if(neg == null) continue;
				
				offcet = neg.bc;
				size = neg.bs;
			}
			
			if(size.x != 0){
				Rectangle rect = new Rectangle(g.getr().x + offcet.x, 
												g.getr().y + offcet.y, 
												size.x, size.y);
				negRec.add(rect);
			}
		}
		
		return negRec;
	}
	
	public ArrayList<Rectangle> getAllPathableTileRectangles(boolean boatTravel, Coord[] editList, Integer[] includeList){
		Gob player = getPlayerGob();
		ArrayList<Coord> filterdTiles = tileFilter(player.getr(), boatTravel, editList, includeList);
		return mergeFilterdTiles(filterdTiles);
	}
	
	public ArrayList<Rectangle> getAllClaimRectangles(boolean boatTravel, boolean village){
		long time = System.currentTimeMillis();
		ArrayList<Rectangle> claims = new ArrayList<Rectangle>();
		ArrayList<Rectangle> merge = new ArrayList<Rectangle>();
		if(boatTravel) return claims;
		
		Coord player = getPlayerCoord();
		Coord gc = player.div(1100).add(-1,-1);
		
		for(int My = 0; My < 3; My++){
			for(int Mx = 0; Mx < 3; Mx++){
				synchronized(m_ui.mainview.map.grids){
					MCache.Grid gd = m_ui.mainview.map.grids.get(gc.add(Mx,My) );
					if(gd == null) continue;
					
					for(MCache.Overlay lol : gd.ols) {
						if(lol.mask == 1 || lol.mask == 5 || (village && lol.mask == 4) ){
							Coord ul = gc.add(Mx,My).mul(1100).add(lol.c1.mul(11) );
							Coord sz = lol.c2.sub(lol.c1).add(new Coord(1, 1)).mul(11);
							if(lol.mask == 4)
								claims.add(new Rectangle(ul.x, ul.y, sz.x, sz.y) );
							else
								merge.add(new Rectangle(ul.x, ul.y, sz.x, sz.y) );
						}
					}
				}
			}
		}
		
		while(merge.size() > 0){
			Rectangle r = merge.get(0);
			merge.remove(r);
			
			ArrayList<Rectangle> filter = new ArrayList<Rectangle>();
			filter.add(r);
			while(true){
				Rectangle a = null;
				
				for(Rectangle k : filter){
					for(Rectangle j : merge){
						if(k.intersects(new Rectangle(j.x-1, j.y-1, j.width+2, j.height+2) ) ){
							a = j;
							break;
						}
					}
				}
				
				if(a == null) break;
				
				
				merge.remove(a);
				filter.add(a);
			}
			
			int x = 0;
			int y = 0;
			int width = 0;
			int height = 0;
			
			for(Rectangle i : filter){
				if(i != r ) r.add(i);
			}
			
			claims.add(new Rectangle(r.x-1, r.y-1, r.width+1, r.height+1) );
		}
		
		//System.out.println("Claim compleated " + (System.currentTimeMillis() - time) );
		return claims;
	}
	
	public boolean kritterFix(Gob g, Coord offcet, Coord size){ // fix for those pesky bugs
		if(g.resname().contains("gfx/kritter/")){	// a tamed animal: the same square body the server uses (ServerShapes.box; the user, 2026-12-07)
			int[] b = ServerShapes.box(g.resnames());
			if(b != null){
				offcet.x = b[0];
				offcet.y = b[1];
				size.x = b[2];
				size.y = b[3];
				return true;
			}
		}
		if(g.resname().contains("gfx/borka/s") && !g.isHuman()){
			offcet.x = 0;
			offcet.y = 0;
			size.x = 1;
			size.y = 1;
			
			return true;
		}else if(g.resname().contains("gfx/arch/sign") ){
			offcet.x = -5;
			offcet.y = -5;
			size.x = 10;
			size.y = 10;
			
			return true;
		}else if(g.resname().contains("gfx/kritter/rat/s") ){
			for(String s : g.resnames() ){
				if(s.contains("gfx/kritter/dragonfly") || s.contains("gfx/kritter/moth") ){
					offcet.x = 0;
					offcet.y = 0;
					size.x = 0;
					size.y = 0;
					
					return true;
				}
			}
		}
		
		return false;
	}
	
	public boolean checkReachable(Coord coordCheck, boolean boatTravel){
		double delta = 0.1;
		
		int id = getTileID(coordCheck.div(11));
		
		if(!boatTravel){
			if(id >= 254 || MCache.isDeep(id)){   // 254: the void around house rooms (our server), 255: rock; deep water and the sea's deep (31, 32)
				return false;
			}
		}else if(boatTravel){
			if(id < 0 || !MCache.isWater(id)){   // (any water, the sea's too)
				return false;
			}
		}
		
		ArrayList<Rectangle> rect = getAllCorrectedHitboxes(boatTravel, false);
		//ArrayList<Rectangle2D> rect2d = ArrayList<Rectangle2D>();
		
		for(Rectangle r : rect){
			Rectangle2D shrunk = new Rectangle2D.Double(
				(double)r.x + (double)delta,
				(double)r.y + (double)delta,
				(double)r.width - (double)delta*2,
				(double)r.height - (double)delta*2
			);
			
			if(shrunk.contains((double)coordCheck.x, (double)coordCheck.y) ) return false;
			//if(r.contains(coordCheck.x, coordCheck.y) ) return false;
		}
		
		return true;
	}
	
	public boolean checkReachable(Coord coordCheck, boolean boatTravel, ArrayList<Rectangle> rect){
		double delta = 0.1;
		
		int id = getTileID(coordCheck.div(11));
		
		if(!boatTravel){
			if(id >= 254 || MCache.isDeep(id)){   // 254: the void around house rooms (our server), 255: rock; deep water and the sea's deep (31, 32)
				return false;
			}
		}else if(boatTravel){
			if(id < 0 || !MCache.isWater(id)){   // (any water, the sea's too)
				return false;
			}
		}
		
		//ArrayList<Rectangle2D> rect2d = ArrayList<Rectangle2D>();
		
		for(Rectangle r : rect){
			Rectangle2D shrunk = new Rectangle2D.Double(
				(double)r.x + (double)delta,
				(double)r.y + (double)delta,
				(double)r.width - (double)delta*2,
				(double)r.height - (double)delta*2
			);
			
			if(shrunk.contains((double)coordCheck.x, (double)coordCheck.y) ) return false;
			//if(r.contains(coordCheck.x, coordCheck.y) ) return false;
		}
		
		return true;
	}
	
	public boolean freePath(Coord From, Coord To, boolean boatTravel){
		double delta = 0.1;
		
		ArrayList<Rectangle> rect = getAllCorrectedHitboxes(boatTravel, false);
		Line2D.Double line = new Line2D.Double(From.x, From.y, To.x, To.y);
		
		for(Rectangle r : rect){
			Rectangle2D shrunk = new Rectangle2D.Double(
				(double)r.x + (double)delta,
				(double)r.y + (double)delta,
				(double)r.width - (double)delta*2,
				(double)r.height - (double)delta*2
			);
			
			if(line.intersects(shrunk) && !shrunk.contains(From.x, From.y) && !shrunk.contains(To.x, To.y) ) return false;
		}
		
		return true;
	}
	
	public boolean freePath(Coord From, Coord To, boolean boatTravel, ArrayList<Rectangle> rect){
		double delta = 0.1;
		
		Line2D.Double line = new Line2D.Double(From.x, From.y, To.x, To.y);
		
		for(Rectangle r : rect){
			Rectangle2D shrunk = new Rectangle2D.Double(
				(double)r.x + (double)delta,
				(double)r.y + (double)delta,
				(double)r.width - (double)delta*2,
				(double)r.height - (double)delta*2
			);
			
			if(line.intersects(shrunk) /*&& !shrunk.contains(From.x, From.y) && !shrunk.contains(To.x, To.y)*/ ) return false;
		}
		
		return true;
	}
	
	public ArrayList<Rectangle> mergeFilterdTiles(ArrayList<Coord> tiles){
		ArrayList<Rectangle> filter = new ArrayList<Rectangle>();
		ArrayList<Coord> xlist = new ArrayList<Coord>();
		Coord prime = null;
		Coord sec = null;
		//long time = System.currentTimeMillis();
		
		//ArrayList<Coord> ysort = sortTiles(tiles, false);
		
		for(Coord c : tiles){
			if(prime == null){
				prime = c;
				sec = c;
			}else if(prime.y != c.y || !c.add(-1,0).equals(sec) ){
				if(!prime.equals(sec)){
					addToFilterRect(filter, prime, sec);
				}else{
					xlist.add(prime);
				}
				prime = c;
				sec = c;
			}else{
				sec = c;
			}
			
		}
		
		if(prime != null && sec != null){
			if(!prime.equals(sec)){
				addToFilterRect(filter, prime, sec);
			}else{
				xlist.add(prime);
			}
		}
		//System.out.println("X compleated. " + (System.currentTimeMillis() - time) );
		
		ArrayList<Coord> xsort = sortTiles(xlist, true);
		//System.out.println("Sort compleate. " + (System.currentTimeMillis() - time) );
		
		prime = null;
		sec = null;
		
		for(Coord c : xsort){
			if(prime == null){
				prime = c;
				sec = c;
			}else if(prime.x != c.x || !c.add(0,-1).equals(sec) ){
				addToFilterRect(filter, prime, sec);
				
				prime = c;
				sec = c;
			}else{
				sec = c;
			}
		}
		
		if(prime != null && sec != null)
			addToFilterRect(filter, prime, sec);
		//System.out.println("Y Completed. " + (System.currentTimeMillis() - time) );
		return filter;
	}
	
	public ArrayList<Coord> sortTiles(ArrayList<Coord> tiles, boolean Xsort){
		ArrayList<Coord> list = new ArrayList<Coord>(tiles);
		ArrayList<Coord> temp = new ArrayList<Coord>();
		ArrayList<Coord> sorted = new ArrayList<Coord>();
		
		while(list.size() > 0){
			Coord small = null;
			
			for(Coord c : list){
				if(small == null){
					small = c;
				}else if(Xsort && c.x <= small.x){
					small = c;
				}else if(!Xsort && c.y <= small.y){
					small = c;
				}
			}
			
			for(Coord c : list){
				if(Xsort && c.x == small.x){
					temp.add(c);
				}else if(!Xsort && c.y == small.y){
					temp.add(c);
				}
			}
			
			while(temp.size() > 0){
			
				Coord t = null;
				for(Coord c : temp){
					if(t == null){
						t = c;
					}else if(!Xsort && c.x < t.x){
						t = c;
					}else if(Xsort && c.y < t.y){
						t = c;
					}
				}
				sorted.add(t);
				list.remove(t);
				temp.remove(t);
			}
		}
		
		return sorted;
	}
	
	public void addToFilterRect(ArrayList<Rectangle> filter, Coord prime, Coord sec){
		Rectangle r = new Rectangle(prime.x*11-1,
									prime.y*11-1,
									(sec.x-prime.x)*11+12,
									(sec.y-prime.y)*11+12 );
		
		filter.add(r);
	}
	
	public ArrayList<Coord> tileFilter(Coord player, boolean waterPath, Coord[] editList, Integer[] includeList){
		int[][] tileList = new int[300][300];
		ArrayList<Coord> filter = new ArrayList<Coord>();
		
		Coord gc = player.div(1100).add(-1,-1);
		
		for(int My = 0; My < 3; My++){
			for(int Mx = 0; Mx < 3; Mx++){
				synchronized(m_ui.mainview.map.grids){
					MCache.Grid gd = m_ui.mainview.map.grids.get(gc.add(Mx,My) );
					
					for(int j = 0; j < 100; j++){
						for(int i = 0; i < 100; i++){
							int x = i+(Mx*100);
							int y = j+(My*100);
							if(editList != null){
								for(Coord c : editList){
									if(gc.mul(100).add(x,y).equals(c) ){
										if(includeList == null)
											tileList[x][y] = 24;
										else
											tileList[x][y] = includeList[0];
										
										break;
									}
								}
							}
							
							if(gd != null){
								tileList[x][y] = gd.tiles[i][j];
							}else{
								tileList[x][y] = -1;
							}
						}
					}
				}
			}
		}
		
		for(int Ny = -1; Ny < 301; Ny++){
			for(int Nx = -1; Nx < 301; Nx++){
				int test = -2;
				
				if (Nx >= 0 && Nx <= 299 && Ny >= 0 && Ny <= 299) {
					test = tileList[Nx][Ny];
				}
				
				if(test == -1) continue;
				
				if(includeList != null){
					boolean match = false;
					for(int includeID : includeList){
						if(test == includeID){
							match = true;
							break;
						}
					}
					if(match) continue;
				}else if (test != -2){
					if(waterPath && test < 2) continue;
					else if(!waterPath && test < 254 && test > 0) continue;
				}
				
				//int a = -1;
				int a = 0;
				int b = -1;
				for(int i = 0; i < 4 /*8*/; i++){
					if (test == -2) {
						Coord c = gc.mul(100).add(Nx,Ny);
						filter.add(c);
						break;
					}
					int Bx = Nx+a;
					int By = Ny+b;
					
					if (Bx < 0 || Bx > 299 || By < 0 || By > 299) {
						/*a++;
						if(a == 0 && b == 0) a++;
						if(a > 1){ b++; a = -1;}*/
						
						int temp = b;
						b = a;
						a = temp * -1;
						continue;
					}
					int id = tileList[Bx][By];
					
					if(includeList != null){
						boolean match = false;
						for(int includeID : includeList){
							if(id == includeID){
								Coord c = gc.mul(100).add(Nx,Ny);
								filter.add(c);
								match = true;
								break;
							}
						}
						if(match) break;
					}else if(waterPath && id >= 0 && id < 2){
						Coord c = gc.mul(100).add(Nx,Ny);
						filter.add(c);
						break;
					}else if(!waterPath && id < 254 && id > 0){
						Coord c = gc.mul(100).add(Nx,Ny);
						filter.add(c);
						break;
					}
					
					/*a++;
					if(a == 0 && b == 0) a++;
					if(a > 1){ b++; a = -1;}*/
					
					int temp = b;
					b = a;
					a = temp * -1;
				}
			}
		}
		return filter;
	}
	
	///////////////////////// tiles /////////////////////////
	
	public int getTileID(Coord c){ // note all tiles are taken by any subtile divided by 11 example: "Coord tileCoord = subtileCoord.div(11);"
		return m_ui.mainview.map.gettilen(c);
	}
	
	private int largestY(ArrayList<Gob> list){
		int largest = list.get(0).getr().y;
		for(Gob g : list)
		{
			if(largest < g.getr().y)
			{
				largest = g.getr().y;
			}
		}
		return largest;
	}
	
	public boolean barterTransfer(boolean extract){
		
		//System.out.println("jBarterTransfer started");
		
		while(!windowOpen("Barter Stand") && !stop) wait(100);
		wait(500);
		
		//System.out.println("Window detected");
		
		ArrayList<Shopbox> ShopBoxList = getBarterStandShopbox();
		if(ShopBoxList == null) return false;
		int space = getPlayerBagSpace();
		boolean filled = false;
		
		for(Shopbox box : ShopBoxList){
			if(!extract){
				if(box.priceMatsInStand > 0){
					//System.out.println("buy");
					box.wdgmsg("buy", new Object[0]);
					filled = true;
					return filled;
				}
			}else{
				if(box.matsInStand >= space){
					for(int i = 0; i < 56; i++)
						box.wdgmsg("ptransfer", new Object[] { Coord.z });
						
					return true;
				}else if(box.matsInStand > 0 ){
					space = space - box.matsInStand;
					for(int i = 0; i < 56; i++)
						box.wdgmsg("ptransfer", new Object[] { Coord.z });
					
					if(space <= 0)
						return true;
				}
			}
		}
		
		if(!extract){
			wait(500);
			
			boolean stoneFound = false;
			while(!stop && !stoneFound){
				for(Item i : getItemsFromBag() ){
					if(i.GetResName().contains("stone") ){
						transferItem(i);
						dropItemOnGround(i);
						stoneFound = true;
					}
				}
				
				wait(100);
			}
			autoCloseWindow("Barter Stand");
			
			return filled;
		}
		
		return false;
	}
	
	public boolean barterTransfer(boolean extract, int shopbox){
		while(!windowOpen("Barter Stand") && !stop) wait(100);
		wait(500);
		
		ArrayList<Shopbox> ShopBoxList = getBarterStandShopbox();
		if(ShopBoxList == null) return false;
		int space = getPlayerBagSpace();
		boolean filled = false;
		Shopbox box = ShopBoxList.get(shopbox);
			if(!extract){
				if(box.priceMatsInStand > 0){
					box.wdgmsg("buy", new Object[0]);
					filled = true;
					return filled;
				}
			}else{
				if(box.matsInStand >= space){
					for(int i = 0; i < 56; i++)
						box.wdgmsg("ptransfer", new Object[] { Coord.z });
						
					return true;
				}else if(box.matsInStand > 0 ){
					space = space - box.matsInStand;
					for(int i = 0; i < 56; i++)
						box.wdgmsg("ptransfer", new Object[] { Coord.z });
					
					if(space <= 0)
						return true;
				}
			}
		
		return false;
	}
}
