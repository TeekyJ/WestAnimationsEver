package com.slayerrng;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Stored in config/slayerrng.properties */
public final class Config {
	public boolean enabled = true;
	/** Hold drop messages back until the case lands. */
	public boolean hideSpoilers = true;
	public boolean sounds = true;
	/** Close the popup if you take damage and drop below 40% health. */
	public boolean closeOnLowHealth = true;
	/** How long the closed case sits there before the lid lifts and the reel starts. */
	public double caseOpenSeconds = 1.8;
	public double spinSeconds = 10.0;
	/** How long the stopped reel sits on the winner before the showcase starts. */
	public double settleSeconds = 1.5;
	public double revealSeconds = 4.0;
	/** How long to wait after "quest complete" for the loot messages. */
	public long lootDelayMs = 900;
	/** A drop worth more than this many coins triggers the MAX WIN showcase (gold rain + coin counter). */
	public long maxWinThreshold = 10_000_000L;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("slayerrng.properties");
	}

	public static Config load() {
		Config c = new Config();
		Properties p = new Properties();
		if (Files.exists(file())) {
			try (Reader in = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
				p.load(in);
			} catch (IOException | IllegalArgumentException e) {
				SlayerRngClient.LOGGER.warn("Could not read config, using defaults", e);
			}
		}
		c.enabled = bool(p, "enabled", c.enabled);
		c.hideSpoilers = bool(p, "hideSpoilers", c.hideSpoilers);
		c.sounds = bool(p, "sounds", c.sounds);
		c.closeOnLowHealth = bool(p, "closeOnLowHealth", c.closeOnLowHealth);
		c.caseOpenSeconds = number(p, "caseOpenSeconds", c.caseOpenSeconds, 1.2, 3.0);
		// Older config files predate the settle beat and the showcase, and their saved
		// spin/reveal lengths are far too short for the new pacing. Missing
		// settleSeconds means "older file", so those two fall back to the new
		// defaults once; after this save the file has every key and your edits stick.
		boolean legacyTiming = Files.exists(file()) && !p.containsKey("settleSeconds");
		// The opening is rare (not every kill), so a long, drawn-out spin is fine.
		c.spinSeconds = legacyTiming ? c.spinSeconds : number(p, "spinSeconds", c.spinSeconds, 4, 12);
		c.settleSeconds = number(p, "settleSeconds", c.settleSeconds, 0.5, 3.0);
		c.revealSeconds = legacyTiming ? c.revealSeconds : number(p, "revealSeconds", c.revealSeconds, 1, 6.0);
		c.lootDelayMs = (long) number(p, "lootDelayMs", c.lootDelayMs, 200, 3000);
		c.maxWinThreshold = (long) number(p, "maxWinThreshold", c.maxWinThreshold, 1_000_000, 1_000_000_000);
		c.save();
		return c;
	}

	public void save() {
		Properties p = new Properties();
		p.setProperty("enabled", Boolean.toString(enabled));
		p.setProperty("hideSpoilers", Boolean.toString(hideSpoilers));
		p.setProperty("sounds", Boolean.toString(sounds));
		p.setProperty("closeOnLowHealth", Boolean.toString(closeOnLowHealth));
		p.setProperty("caseOpenSeconds", Double.toString(caseOpenSeconds));
		p.setProperty("spinSeconds", Double.toString(spinSeconds));
		p.setProperty("settleSeconds", Double.toString(settleSeconds));
		p.setProperty("revealSeconds", Double.toString(revealSeconds));
		p.setProperty("lootDelayMs", Long.toString(lootDelayMs));
		p.setProperty("maxWinThreshold", Long.toString(maxWinThreshold));
		try (Writer out = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
			p.store(out, "Slayer RNG settings");
		} catch (IOException e) {
			SlayerRngClient.LOGGER.warn("Could not save config", e);
		}
	}

	private static boolean bool(Properties p, String key, boolean fallback) {
		String v = p.getProperty(key);
		return v == null ? fallback : Boolean.parseBoolean(v.trim());
	}

	private static double number(Properties p, String key, double fallback, double min, double max) {
		try {
			double v = Double.parseDouble(p.getProperty(key, Double.toString(fallback)).trim());
			return Double.isNaN(v) ? fallback : Math.max(min, Math.min(max, v));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
