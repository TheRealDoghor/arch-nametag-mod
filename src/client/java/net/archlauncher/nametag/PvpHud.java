package net.archlauncher.nametag;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Draws the Arch PvP HUD panels. Called by Fabric API's HUD registry once per frame. */
final class PvpHud {
	private static final int BG = 0xB00D153A, EDGE = 0xFF2B4BFF, WHITE = 0xFFFFFFFF, DIM = 0xFFB4C2F0, GOOD = 0xFF6BE36B, WARN = 0xFFFFD84D, BAD = 0xFFFF5C5C, KEYON = 0xFF2B4BFF, KEYOFF = 0x900D153A;
	private static final String[] SLOTS = { "HEAD", "CHEST", "LEGS", "FEET" };
	private static Object[] slotEnums;
	private static long window;
	private static int frames, fps; private static long fpsAt;
	private static final long[] leftClicks = new long[64], rightClicks = new long[64];
	private static int li, ri; private static boolean wasL, wasR;

	private PvpHud() {}

	static void render(Object g) {
		Object mc = ArchPvp.mc();
		if (mc == null || g == null) return;
		try {
			Object font = PvpRefl.field(mc, "font");
			Object player = PvpRefl.field(mc, "player");
			if (font == null || player == null || !PvpConfig.master()) return;
			Object options = PvpRefl.field(mc, "options");
			if (Boolean.TRUE.equals(PvpRefl.field(options, "hideGui"))) return;
			if (!PvpGfx.ready(g, font)) { ArchPvp.fail("hud", new IllegalStateException("no draw calls")); return; }
			Object win = PvpRefl.call(mc, "getWindow");
			int sw = PvpRefl.intOf(PvpRefl.call(win, "getGuiScaledWidth"), 400), sh = PvpRefl.intOf(PvpRefl.call(win, "getGuiScaledHeight"), 225);
			if (window == 0L) window = ArchHitbox.windowHandle(mc);

			long now = System.currentTimeMillis();
			frames++;
			if (now - fpsAt >= 1000) { fps = frames; frames = 0; fpsAt = now; }
			sampleClicks(now);

			if (PvpConfig.on("info") && ArchPvp.alive("info")) guard("info", () -> info(g, font, mc, player, sw, sh));
			if (PvpConfig.on("keystrokes") && ArchPvp.alive("keystrokes")) guard("keystrokes", () -> keystrokes(g, font, now, sw, sh));
			if (PvpConfig.on("armor") && ArchPvp.alive("armor")) guard("armor", () -> armor(g, font, player, sw, sh));
			if (PvpConfig.on("potions") && ArchPvp.alive("potions")) guard("potions", () -> potions(g, font, player, sw, sh));
			if (PvpConfig.on("counters") && ArchPvp.alive("counters")) guard("counters", () -> counters(g, font, sw, sh));
			if (PvpConfig.on("combo") && ArchPvp.alive("combo")) guard("combo", () -> combo(g, font, sw, sh));
			if (PvpConfig.on("target") && ArchPvp.alive("target")) guard("target", () -> target(g, font, sw, sh));
			if (ArchPvp.tick < ArchPvp.noticeUntil) {
				String s = ArchPvp.notice; int w = width(font, s) + 12;
				PvpGfx.box(g, sw / 2 - w / 2, 20, w, 16, BG, EDGE);
				PvpGfx.text(g, font, s, sw / 2 - w / 2 + 6, 24, WHITE, false);
			}
		} catch (Throwable t) {
			ArchPvp.fail("hud", t);
		}
	}

	private interface Job { void run() throws Exception; }

	private static void guard(String feature, Job job) {
		try { job.run(); } catch (Throwable t) { ArchPvp.fail(feature, t); }
	}

	private static int width(Object font, String s) {
		Object w = PvpRefl.tryCall(font, "width", s);
		return PvpRefl.intOf(w, s.length() * 6);
	}

	/** Panel placement: the player's own "pos.<name>=x,y" if set (negative = from the right/bottom edge), otherwise the default spot. */
	private static int[] place(String name, int defX, int defY, int w, int h, int sw, int sh) {
		int[] p = PvpConfig.pos(name);
		if (p == null) return new int[] { defX, defY };
		return new int[] { p[0] < 0 ? sw + p[0] - w : p[0], p[1] < 0 ? sh + p[1] - h : p[1] };
	}

	/** Draws a panel of text lines; each line may carry its own colour. */
	private static void lines(Object g, Object font, String name, int defX, int defY, int sw, int sh, List<String> text, List<Integer> colors) throws Exception {
		int w = 0;
		for (String s : text) w = Math.max(w, width(font, s));
		w += 10; int h = text.size() * 11 + 6;
		int[] at = place(name, defX < 0 ? sw + defX - w : defX, defY < 0 ? sh + defY - h : defY, w, h, sw, sh);
		PvpGfx.box(g, at[0], at[1], w, h, BG, EDGE);
		for (int i = 0; i < text.size(); i++) PvpGfx.text(g, font, text.get(i), at[0] + 5, at[1] + 4 + i * 11, colors.get(i), false);
	}

	private static void info(Object g, Object font, Object mc, Object player, int sw, int sh) throws Exception {
		List<String> t = new ArrayList<>(); List<Integer> c = new ArrayList<>();
		t.add(fps + " FPS"); c.add(fps >= 60 ? GOOD : fps >= 30 ? WARN : BAD);
		String ping = "-";
		Object conn = PvpRefl.tryCall(mc, "getConnection");
		Object uuid = PvpRefl.tryCall(player, "getUUID");
		if (conn != null && uuid != null) {
			Object pi = PvpRefl.tryCall(conn, "getPlayerInfo", uuid);
			if (pi != null) { int ms = PvpRefl.intOf(PvpRefl.tryCall(pi, "getLatency"), 0); if (ms > 0) ping = ms + " ms"; }
		}
		t.add("Ping " + ping); c.add(WHITE);
		double x = ((Number) PvpRefl.call(player, "getX")).doubleValue(), y = ((Number) PvpRefl.call(player, "getY")).doubleValue(), z = ((Number) PvpRefl.call(player, "getZ")).doubleValue();
		t.add(String.format("XYZ %.0f %.0f %.0f", x, y, z)); c.add(DIM);
		Object dir = PvpRefl.tryCall(player, "getDirection");
		if (dir != null) { Object n = PvpRefl.tryCall(dir, "getName"); if (n != null) { t.add("Facing " + n); c.add(DIM); } }
		lines(g, font, "info", 6, 6, sw, sh, t, c);
	}

	private static void sampleClicks(long now) {
		if (window == 0L) return;
		boolean l = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		boolean r = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
		if (l && !wasL) leftClicks[li++ & 63] = now;
		if (r && !wasR) rightClicks[ri++ & 63] = now;
		wasL = l; wasR = r;
	}

	private static int cps(long[] ring, long now) {
		int n = 0;
		for (long t : ring) if (t != 0 && now - t < 1000) n++;
		return n;
	}

	private static void key(Object g, Object font, int x, int y, int w, int h, String label, boolean on) throws Exception {
		PvpGfx.box(g, x, y, w, h, on ? KEYON : KEYOFF, on ? 0xFFFFFFFF : EDGE);
		PvpGfx.text(g, font, label, x + (w - width(font, label)) / 2, y + (h - 8) / 2, WHITE, false);
	}

	private static boolean k(int glfwKey) { return window != 0L && GLFW.glfwGetKey(window, glfwKey) == GLFW.GLFW_PRESS; }

	private static void keystrokes(Object g, Object font, long now, int sw, int sh) throws Exception {
		int w = 3 * 20 + 2, h = 20 + 20 + 20 + 14 + 2;
		int[] at = place("keystrokes", 6, sh - h - 30, w, h, sw, sh);
		int x = at[0], y = at[1];
		key(g, font, x + 20, y, 18, 18, "W", k(GLFW.GLFW_KEY_W));
		key(g, font, x, y + 20, 18, 18, "A", k(GLFW.GLFW_KEY_A));
		key(g, font, x + 20, y + 20, 18, 18, "S", k(GLFW.GLFW_KEY_S));
		key(g, font, x + 40, y + 20, 18, 18, "D", k(GLFW.GLFW_KEY_D));
		boolean L = wasL, R = wasR;
		if (PvpConfig.on("cps")) {
			key(g, font, x, y + 40, 28, 18, "L " + cps(leftClicks, now), L);
			key(g, font, x + 30, y + 40, 28, 18, "R " + cps(rightClicks, now), R);
		} else {
			key(g, font, x, y + 40, 28, 18, "LMB", L);
			key(g, font, x + 30, y + 40, 28, 18, "RMB", R);
		}
		key(g, font, x, y + 60, 58, 12, "SPACE", k(GLFW.GLFW_KEY_SPACE));
	}

	private static Object slot(String name) {
		if (slotEnums == null) {
			Class<?> c = PvpRefl.cls("net.minecraft.world.entity.EquipmentSlot");
			slotEnums = new Object[SLOTS.length];
			if (c != null && c.isEnum()) {
				for (Object e : c.getEnumConstants()) for (int i = 0; i < SLOTS.length; i++) if (((Enum<?>) e).name().equals(SLOTS[i])) slotEnums[i] = e;
			}
		}
		for (int i = 0; i < SLOTS.length; i++) if (SLOTS[i].equals(name)) return slotEnums[i];
		return null;
	}

	private static void armor(Object g, Object font, Object player, int sw, int sh) throws Exception {
		List<Object> stacks = new ArrayList<>();
		for (String s : SLOTS) {
			Object e = slot(s);
			if (e == null) throw new IllegalStateException("no equipment slots");
			Object st = PvpRefl.call(player, "getItemBySlot", e);
			if (st != null && !Boolean.TRUE.equals(PvpRefl.call(st, "isEmpty"))) stacks.add(st);
		}
		Object hand = PvpRefl.tryCall(player, "getMainHandItem");
		if (hand != null && !Boolean.TRUE.equals(PvpRefl.tryCall(hand, "isEmpty"))) stacks.add(hand);
		if (stacks.isEmpty()) return;
		int w = 64, h = stacks.size() * 18 + 4;
		int[] at = place("armor", sw - w - 6, sh / 2 - h / 2, w, h, sw, sh);
		PvpGfx.box(g, at[0], at[1], w, h, BG, EDGE);
		for (int i = 0; i < stacks.size(); i++) {
			Object st = stacks.get(i);
			int y = at[1] + 2 + i * 18;
			PvpGfx.item(g, st, at[0] + 3, y);
			int max = PvpRefl.intOf(PvpRefl.tryCall(st, "getMaxDamage"), 0);
			String label; int col = WHITE;
			if (max > 0) {
				int left = max - PvpRefl.intOf(PvpRefl.tryCall(st, "getDamageValue"), 0);
				int pct = Math.max(0, Math.min(100, left * 100 / max));
				label = pct + "%"; col = pct > 60 ? GOOD : pct > 30 ? WARN : BAD;
			} else {
				label = "x" + PvpRefl.intOf(PvpRefl.tryCall(st, "getCount"), 1);
			}
			PvpGfx.text(g, font, label, at[0] + 24, y + 4, col, false);
		}
	}

	private static String roman(int n) {
		String[] r = { "", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X" };
		return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
	}

	private static String localized(String key) {
		try {
			Class<?> i18n = PvpRefl.cls("net.minecraft.client.resources.language.I18n");
			if (i18n != null) return String.valueOf(i18n.getMethod("get", String.class, Object[].class).invoke(null, key, new Object[0]));
		} catch (Throwable ignored) {
			// fall through
		}
		int dot = key.lastIndexOf('.');
		return key.substring(dot + 1).replace('_', ' ');
	}

	private static void potions(Object g, Object font, Object player, int sw, int sh) throws Exception {
		Object eff = PvpRefl.call(player, "getActiveEffects");
		if (!(eff instanceof Collection<?> all) || all.isEmpty()) return;
		List<String> t = new ArrayList<>(); List<Integer> c = new ArrayList<>();
		for (Object e : all) {
			int ticks = PvpRefl.intOf(PvpRefl.tryCall(e, "getDuration"), 0), amp = PvpRefl.intOf(PvpRefl.tryCall(e, "getAmplifier"), 0);
			String name = localized(String.valueOf(PvpRefl.call(e, "getDescriptionId")));
			String time = ticks < 0 || ticks > 36000 ? "**:**" : String.format("%d:%02d", ticks / 1200, (ticks / 20) % 60);
			t.add(name + (amp > 0 ? " " + roman(amp + 1) : "") + "  " + time);
			c.add(ticks >= 0 && ticks < 200 ? BAD : ticks >= 0 && ticks < 600 ? WARN : WHITE);
		}
		lines(g, font, "potions", -6, 6, sw, sh, t, c);
	}

	private static void counters(Object g, Object font, int sw, int sh) throws Exception {
		List<String> t = new ArrayList<>(); List<Integer> c = new ArrayList<>();
		t.add("Totems " + ArchPvp.totems); c.add(ArchPvp.totems == 0 ? BAD : ArchPvp.totems == 1 ? WARN : GOOD);
		t.add("Gapples " + ArchPvp.gapples); c.add(WHITE);
		t.add("Pots " + ArchPvp.pots); c.add(WHITE);
		t.add("Pearls " + ArchPvp.pearls); c.add(WHITE);
		lines(g, font, "counters", 6, sh / 2 - 26, sw, sh, t, c);
	}

	private static void combo(Object g, Object font, int sw, int sh) throws Exception {
		if (ArchPvp.hits == 0 && ArchPvp.combo == 0) return;
		List<String> t = new ArrayList<>(); List<Integer> c = new ArrayList<>();
		t.add("Combo " + ArchPvp.combo + (ArchPvp.bestCombo > 0 ? "  (best " + ArchPvp.bestCombo + ")" : "")); c.add(ArchPvp.combo >= 3 ? GOOD : WHITE);
		t.add("Hits " + ArchPvp.hits); c.add(WHITE);
		if (ArchPvp.lastDamage > 0) { t.add(String.format("Last hit %.1f", ArchPvp.lastDamage)); c.add(DIM); }
		lines(g, font, "combo", sw / 2 + 24, sh / 2 + 12, sw, sh, t, c);
	}

	private static void target(Object g, Object font, int sw, int sh) throws Exception {
		Object t = ArchPvp.target;
		if (t == null) return;
		Object nm = PvpRefl.tryCall(PvpRefl.tryCall(t, "getName"), "getString");
		float hp = PvpRefl.floatOf(PvpRefl.tryCall(t, "getHealth"), 0f), max = Math.max(1f, PvpRefl.floatOf(PvpRefl.tryCall(t, "getMaxHealth"), 20f));
		int armor = PvpRefl.intOf(PvpRefl.tryCall(t, "getArmorValue"), 0);
		String name = nm == null ? "Target" : nm.toString();
		String line2 = String.format("%.1f / %.0f HP   Armor %d", hp, max, armor);
		int w = Math.max(width(font, name), width(font, line2)) + 10, h = 40;
		int[] at = place("target", sw / 2 - w / 2, sh / 2 + 40, w, h, sw, sh);
		PvpGfx.box(g, at[0], at[1], w, h, BG, EDGE);
		PvpGfx.text(g, font, name, at[0] + 5, at[1] + 4, WHITE, false);
		PvpGfx.text(g, font, line2, at[0] + 5, at[1] + 15, DIM, false);
		int bar = w - 10, fill = Math.round(bar * Math.max(0f, Math.min(1f, hp / max)));
		PvpGfx.fill(g, at[0] + 5, at[1] + 28, at[0] + 5 + bar, at[1] + 34, 0xFF0A1030);
		PvpGfx.fill(g, at[0] + 5, at[1] + 28, at[0] + 5 + fill, at[1] + 34, hp / max > 0.5f ? GOOD : hp / max > 0.25f ? WARN : BAD);
	}
}
