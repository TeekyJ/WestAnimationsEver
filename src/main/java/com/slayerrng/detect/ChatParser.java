package com.slayerrng.detect;

import com.slayerrng.loot.LootEntry;
import com.slayerrng.loot.RevenantLoot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel system messages. Every pattern is anchored to the start of the line,
 * so another player typing "RARE DROP! (Warden Heart)" in chat cannot trigger anything.
 */
public final class ChatParser {
	private ChatParser() {
	}

	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern COMPLETE = Pattern.compile("^\\s*SLAYER QUEST COMPLETE!\\s*$");
	private static final Pattern SLAIN = Pattern.compile("^\\s*NICE! SLAYER BOSS SLAIN!\\s*$");
	private static final Pattern STARTED = Pattern.compile("^\\s*SLAYER QUEST STARTED!\\s*$");
	private static final Pattern FAILED = Pattern.compile("^\\s*SLAYER QUEST (?:FAILED|CANCELL?ED)!");
	private static final Pattern SLAYER_TYPE = Pattern.compile(
			"^[\\s»]*(?:Talk to Maddox to claim your )?(Zombie|Spider|Wolf|Enderman|Blaze|Vampire) Slayer (?:LVL \\d|XP!)");
	private static final Pattern DROP = Pattern.compile(
			"^\\s*(?:(?:(?:VERY|CRAZY|INSANE|INSANELY) )?RARE DROP!|INSANE DROP!|(?:PRAY (?:TO )?)?RNGESUS (?:INCARNATE )?DROP!)(.*)$");

	private record Alias(Pattern pattern, int length, LootEntry entry) {
	}

	/** Longest names first, so the most specific one wins. */
	private static final List<Alias> ALIASES = buildAliases();

	private static List<Alias> buildAliases() {
		List<Alias> list = new ArrayList<>();
		for (LootEntry entry : RevenantLoot.ALL) {
			for (String alias : entry.aliases()) {
				Pattern p = Pattern.compile("(?<![A-Za-z])" + Pattern.quote(alias) + "(?![A-Za-z])", Pattern.CASE_INSENSITIVE);
				list.add(new Alias(p, alias.length(), entry));
			}
		}
		list.sort(Comparator.comparingInt(Alias::length).reversed());
		return List.copyOf(list);
	}

	public static String strip(String s) {
		return FORMATTING.matcher(s).replaceAll("");
	}

	public static boolean isComplete(String line) {
		return COMPLETE.matcher(line).find();
	}

	public static boolean isSlain(String line) {
		return SLAIN.matcher(line).find();
	}

	public static boolean isStarted(String line) {
		return STARTED.matcher(line).find();
	}

	public static boolean isFailed(String line) {
		return FAILED.matcher(line).find();
	}

	/** @return "Zombie", "Spider", ... or null */
	public static String slayerType(String line) {
		Matcher m = SLAYER_TYPE.matcher(line);
		return m.find() ? m.group(1) : null;
	}

	/** @return the Revenant drop announced by this line, or null */
	public static LootEntry drop(String line, String playerName) {
		Matcher m = DROP.matcher(line);
		if (m.find()) {
			return byName(m.group(1));
		}
		// Dyes are announced as a broadcast naming the player.
		if (playerName != null && !playerName.isEmpty() && line.startsWith("WOW! ")
				&& line.contains(playerName + " found") && line.contains("Matcha Dye")) {
			return byName("Matcha Dye");
		}
		return null;
	}

	public static LootEntry byName(String text) {
		for (Alias alias : ALIASES) {
			if (alias.pattern().matcher(text).find()) {
				return alias.entry();
			}
		}
		return null;
	}
}
