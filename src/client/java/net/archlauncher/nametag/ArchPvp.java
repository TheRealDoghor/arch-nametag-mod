package net.archlauncher.nametag;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * Arch PvP: on-screen information and comfort for fights (armor, potions, keystrokes, combo, counters, target, ping/FPS/coords,
 * toggle sprint/sneak, zoom). It only shows what you could already see and presses keys you could press yourself.
 * No reach, no hitbox changes, no clicking for you. Each feature is separate: if Minecraft changes something one feature uses,
 * that feature switches itself off and the rest keep working.
 */
public final class ArchPvp {
	private static final Logger LOG = LoggerFactory.getLogger("ArchPvp");
	static final int MOD = GLFW.GLFW_KEY_RIGHT_SHIFT;
	static final int ZOOM_KEY = GLFW.GLFW_KEY_C;

	private static Object mc;
	static volatile boolean hudOk;
	private static final java.util.Set<String> dead = new java.util.HashSet<>();

	// state shared with the HUD (written on the game thread in tick, read while drawing on the same thread)
	static long tick;
	static int totems, gapples, pots, pearls;
	static int combo, hits, bestCombo;
	static float lastDamage;
	static Object target; static long targetSeen = -1000;
	static String notice = ""; static long noticeUntil;

	private static boolean wasModDown, wasLeft, wasShift, zooming, sneakLatched, sprintLatched;
	private static final boolean[] wasNum = new boolean[10];
	private static int oldFov = -1;
	private static long lastClickTick = -100;
	private static Object trackedHurtFor; private static int prevHurt; private static float prevHealth; private static int prevMyHurt;
	private static long lastHitTick = -1000;

	private ArchPvp() {}

	public static void init() {
		try {
			Class<?> m = Class.forName("net.minecraft.client.Minecraft");
			mc = m.getMethod("getInstance").invoke(null);
		} catch (Throwable t) {
			LOG.warn("Arch PvP is off: could not reach Minecraft ({}).", t.toString());
			return;
		}
		PvpConfig.load();
		try {
			registerHud();
			hudOk = true;
		} catch (ClassNotFoundException e) {
			LOG.warn("Arch PvP HUD needs Fabric API (not found). Arch Launcher installs it for you; keys such as toggle sprint and zoom still work.");
		} catch (Throwable t) {
			LOG.warn("Arch PvP HUD is off on this version ({}).", t.toString());
		}
	}

	/** Adds the HUD to Fabric API's HUD registry using only names, so nothing here has to match a Fabric API version at build time. */
	private static void registerHud() throws Exception {
		Class<?> registry = Class.forName("net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry");
		Class<?> vanilla = Class.forName("net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements");
		Class<?> element = Class.forName("net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement");
		Object chat = vanilla.getField("CHAT").get(null);
		Class<?> idClass = chat.getClass();
		Object id = null;
		for (Method m : idClass.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getReturnType() == idClass && p.length == 2 && p[0] == String.class && p[1] == String.class) {
				id = m.invoke(null, "archnametag", "pvp_hud");
				break;
			}
		}
		if (id == null) throw new IllegalStateException("no way to make an identifier");
		InvocationHandler handler = (proxy, method, args) -> {
			if (method.getDeclaringClass() == Object.class) {
				return switch (method.getName()) {
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == args[0];
					default -> "ArchPvpHud";
				};
			}
			if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
			if (args != null && args.length > 0) PvpHud.render(args[0]);
			return null;
		};
		Object hud = Proxy.newProxyInstance(element.getClassLoader(), new Class<?>[] { element }, handler);
		for (Method m : registry.getMethods()) {
			if (!m.getName().equals("attachElementBefore") || m.getParameterCount() != 3) continue;
			m.invoke(null, chat, id, hud);
			return;
		}
		for (Method m : registry.getMethods()) {
			if (!m.getName().equals("addLast") || m.getParameterCount() != 2) continue;
			m.invoke(null, id, hud);
			return;
		}
		throw new IllegalStateException("no way to attach the HUD");
	}

	static Object mc() { return mc; }

	/** A feature that threw once too often switches itself off. */
	static boolean alive(String feature) { return !dead.contains(feature); }

	static void fail(String feature, Throwable t) {
		if (dead.add(feature)) LOG.warn("Arch PvP: '{}' is off on this Minecraft version ({}).", feature, t.toString());
	}

	private static boolean down(long window, int key) { return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS; }

	private static void say(String s) { notice = s; noticeUntil = tick + 50; }

	/** Called once per game tick from MinecraftTickMixin. */
	public static void tick(Object game) {
		if (mc == null) mc = game;
		try {
			tick++;
			if (tick % 100 == 1) PvpConfig.load();
			Object player = PvpRefl.field(mc, "player");
			long window = ArchHitbox.windowHandle(mc);
			if (window == 0L) return;
			boolean screen = ArchHitbox.screenOpen(mc);

			if (!screen) hotkeys(window);
			if (player == null) { resetRun(); return; }
			if (!PvpConfig.master()) { releaseHolds(); return; }

			if (alive("zoom")) { try { zoom(window, screen); } catch (Throwable t) { fail("zoom", t); } }
			if (alive("togglesprint")) { try { sprint(window, screen); } catch (Throwable t) { fail("togglesprint", t); } }
			if (alive("togglesneak")) { try { sneak(window, screen); } catch (Throwable t) { fail("togglesneak", t); } }
			if (alive("combo") && (PvpConfig.on("combo") || PvpConfig.on("target"))) { try { combat(window, player); } catch (Throwable t) { fail("combo", t); } }
			if (alive("counters") && PvpConfig.on("counters") && tick % 5 == 0) { try { count(player); } catch (Throwable t) { fail("counters", t); } }
		} catch (Throwable t) {
			fail("tick", t);
		}
	}

	private static void resetRun() { combo = 0; hits = 0; bestCombo = 0; lastDamage = 0; target = null; trackedHurtFor = null; releaseHolds(); }

	private static void releaseHolds() {
		try {
			if (zooming) setFov(oldFov);
			zooming = false;
			if (sprintLatched) { key("keySprint", false); sprintLatched = false; }
		} catch (Throwable ignored) {
			// nothing to release
		}
	}

	/** Right Shift + 1..9 switch a feature, Right Shift + 0 switches everything off or on (handy on strict servers). */
	private static void hotkeys(long window) {
		boolean mod = down(window, MOD);
		if (mod) {
			for (int n = 0; n <= 9; n++) {
				boolean d = down(window, GLFW.GLFW_KEY_0 + n);
				if (d && !wasNum[n]) {
					if (n == 0) { boolean now = !PvpConfig.master(); PvpConfig.set("master", now); say("Arch PvP " + (now ? "ON" : "OFF")); }
					else {
						String f = PvpConfig.FEATURES[n - 1];
						boolean now = !PvpConfig.on(f);
						PvpConfig.set(f, now);
						say(PvpConfig.LABELS[n - 1] + ": " + (now ? "ON" : "OFF"));
					}
				}
				wasNum[n] = d;
			}
		} else {
			java.util.Arrays.fill(wasNum, false);
		}
		wasModDown = mod;
	}

	private static Object options() { return PvpRefl.field(mc, "options"); }

	private static void key(String name, boolean pressed) throws Exception {
		Object k = PvpRefl.field(options(), name);
		if (k == null) throw new IllegalStateException("no " + name);
		PvpRefl.call(k, "setDown", pressed);
	}

	private static void setFov(int v) throws Exception {
		if (v < 0) return;
		Object opt = PvpRefl.call(options(), "fov");
		PvpRefl.call(opt, "set", Integer.valueOf(v));
	}

	private static void zoom(long window, boolean screen) throws Exception {
		boolean want = !screen && down(window, ZOOM_KEY) && PvpConfig.on("zoom");
		if (want && !zooming) {
			Object opt = PvpRefl.call(options(), "fov");
			oldFov = PvpRefl.intOf(PvpRefl.call(opt, "get"), 70);
			setFov(PvpConfig.num("zoomfov", 30, 5, 110));
			zooming = true;
		} else if (!want && zooming) {
			setFov(oldFov);
			zooming = false;
		}
	}

	private static void sprint(long window, boolean screen) throws Exception {
		boolean want = PvpConfig.on("togglesprint") && !screen && down(window, GLFW.GLFW_KEY_W) && !down(window, GLFW.GLFW_KEY_LEFT_SHIFT) && !sneakLatched;
		if (want) { key("keySprint", true); sprintLatched = true; }
		else if (sprintLatched) { key("keySprint", false); sprintLatched = false; }
	}

	private static void sneak(long window, boolean screen) throws Exception {
		boolean shift = !screen && down(window, GLFW.GLFW_KEY_LEFT_SHIFT);
		if (!PvpConfig.on("togglesneak")) {
			if (sneakLatched) { sneakLatched = false; key("keyShift", false); }
			wasShift = shift;
			return;
		}
		if (shift && !wasShift) sneakLatched = !sneakLatched;
		wasShift = shift;
		if (sneakLatched || shift) key("keyShift", true);
	}

	private static void combat(long window, Object player) throws Exception {
		boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		if (left && !wasLeft) lastClickTick = tick;
		wasLeft = left;

		Object pick = PvpRefl.field(mc, "crosshairPickEntity");
		if (pick != null && pick != player && PvpRefl.tryCall(pick, "getHealth") != null) { target = pick; targetSeen = tick; }
		if (target != null && tick - targetSeen > 60) target = null;

		int myHurt = PvpRefl.intOf(PvpRefl.field(player, "hurtTime"), 0);
		if (myHurt > prevMyHurt) combo = 0;                      // you got hit: the streak is over
		prevMyHurt = myHurt;

		if (target == null) { trackedHurtFor = null; return; }
		int hurt = PvpRefl.intOf(PvpRefl.field(target, "hurtTime"), 0);
		float health = PvpRefl.floatOf(PvpRefl.tryCall(target, "getHealth"), 0f);
		if (trackedHurtFor == target) {
			if (hurt > prevHurt && tick - lastClickTick <= 4) {
				hits++; combo++; bestCombo = Math.max(bestCombo, combo); lastHitTick = tick;
				if (PvpConfig.on("hitsound")) ding();
			}
			if (health < prevHealth && tick - lastHitTick <= 3) lastDamage = prevHealth - health;
		}
		trackedHurtFor = target; prevHurt = hurt; prevHealth = health;
		if (combo > 0 && tick - lastHitTick > 80) combo = 0;
	}

	/** A short click sound when you land a hit (opt-in). */
	private static void ding() {
		try {
			Class<?> events = PvpRefl.cls("net.minecraft.sounds.SoundEvents");
			Class<?> inst = PvpRefl.cls("net.minecraft.client.resources.sounds.SimpleSoundInstance");
			if (events == null || inst == null) return;
			Object sound = events.getField("EXPERIENCE_ORB_PICKUP").get(null);
			for (Method m : inst.getMethods()) {
				Class<?>[] p = m.getParameterTypes();
				if (m.getName().equals("forUI") && p.length == 2 && p[1] == float.class && p[0].isInstance(sound)) {
					Object i = m.invoke(null, sound, 1.4f);
					PvpRefl.call(PvpRefl.call(mc, "getSoundManager"), "play", i);
					return;
				}
			}
		} catch (Throwable t) {
			fail("hitsound", t);
		}
	}

	private static void count(Object player) throws Exception {
		int tot = 0, gap = 0, pot = 0, pearl = 0;
		Object inv = PvpRefl.call(player, "getInventory");
		int size = PvpRefl.intOf(PvpRefl.call(inv, "getContainerSize"), 0);
		IdentityHashMap<Object, Boolean> seen = new IdentityHashMap<>();
		List<Object> stacks = new ArrayList<>();
		for (int i = 0; i < size; i++) { Object s = PvpRefl.call(inv, "getItem", i); if (s != null && seen.put(s, true) == null) stacks.add(s); }
		Object off = PvpRefl.tryCall(player, "getOffhandItem");
		if (off != null && seen.put(off, true) == null) stacks.add(off);
		for (Object s : stacks) {
			if (Boolean.TRUE.equals(PvpRefl.call(s, "isEmpty"))) continue;
			Object item = PvpRefl.call(s, "getItem");
			String id = String.valueOf(PvpRefl.call(item, "getDescriptionId"));
			int n = PvpRefl.intOf(PvpRefl.call(s, "getCount"), 1);
			if (id.endsWith("totem_of_undying")) tot += n;
			else if (id.endsWith("golden_apple")) gap += n;
			else if (id.endsWith("splash_potion")) pot += n;
			else if (id.endsWith("ender_pearl")) pearl += n;
		}
		totems = tot; gapples = gap; pots = pot; pearls = pearl;
	}
}
