package net.archlauncher.nametag;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Arch PvP settings: archpvp.properties in the game folder. Arch Launcher writes it (Settings -> Arch PvP); the in-game keys
 * (Right Shift + a number) change it too. Display and comfort features only: nothing here changes what the server sees.
 */
final class PvpConfig {
	static final String[] FEATURES = { "armor", "potions", "keystrokes", "combo", "counters", "info", "target", "togglesprint", "togglesneak" };
	static final String[] LABELS = { "Armor HUD", "Potion HUD", "Keystrokes + CPS", "Combo + hits", "Totem/pot/gapple counters", "Ping, FPS, coords", "Target info", "Toggle sprint", "Toggle sneak" };
	private static final Properties P = new Properties();
	private static Path file;
	private static long modified = -1;

	private PvpConfig() {}

	static void load() {
		try {
			if (file == null) file = FabricLoader.getInstance().getGameDir().resolve("archpvp.properties");
			if (!Files.exists(file)) { P.clear(); modified = -1; return; }
			long m = Files.getLastModifiedTime(file).toMillis();
			if (m == modified) return;
			Properties next = new Properties();
			try (InputStream in = Files.newInputStream(file)) { next.load(in); }
			P.clear(); P.putAll(next); modified = m;
		} catch (Throwable ignored) {
			// unreadable file: keep what we had
		}
	}

	static boolean on(String key) {
		String v = P.getProperty(key);
		if (v == null) return !(key.equals("togglesprint") || key.equals("togglesneak") || key.equals("hitsound"));   // those three are opt-in
		return v.trim().equalsIgnoreCase("true");
	}

	static boolean master() { return on("master"); }

	static int num(String key, int fallback, int lo, int hi) {
		try { return Math.max(lo, Math.min(hi, Integer.parseInt(P.getProperty(key, "").trim()))); } catch (Throwable t) { return fallback; }
	}

	/** Optional position override "x,y" for a panel; a negative number counts from the right / bottom edge. Null = use the default spot. */
	static int[] pos(String panel) {
		String v = P.getProperty("pos." + panel);
		if (v == null) return null;
		try { String[] s = v.split(","); return new int[] { Integer.parseInt(s[0].trim()), Integer.parseInt(s[1].trim()) }; } catch (Throwable t) { return null; }
	}

	static void set(String key, boolean value) {
		P.setProperty(key, Boolean.toString(value));
		save();
	}

	private static void save() {
		try {
			if (file == null) file = FabricLoader.getInstance().getGameDir().resolve("archpvp.properties");
			try (OutputStream out = Files.newOutputStream(file)) { P.store(out, "Arch PvP settings (Arch Launcher > Settings, or Right Shift + 0-9 in game)"); }
			modified = Files.getLastModifiedTime(file).toMillis();
		} catch (Throwable ignored) {
			// settings just won't persist
		}
	}
}
