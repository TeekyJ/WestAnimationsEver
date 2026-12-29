package com.slayerrng.detect;

import com.slayerrng.loot.LootEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns chat lines and sidebar lines into "you killed a Revenant" events. Time is passed in, in milliseconds. */
public final class KillTracker {
	/** Drops printed this long before the completion message still belong to the kill. */
	private static final long LOOKBACK_MS = 3000;
	/** How long a Revenant sidebar sighting stays valid. */
	private static final long QUEST_MEMORY_MS = 20000;
	private static final long DUPLICATE_MS = 3000;

	private static final Pattern REVENANT = Pattern.compile("(Revenant Horror|Atoned Horror)(?:\\s+(IV|V|I{1,3}))?(?![A-Za-z])");
	private static final Pattern OTHER_BOSS = Pattern.compile(
			"Tarantula Broodfather|Sven Packmaster|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend");

	/** @param tier 1-5, or 0 when the sidebar did not tell us */
	public record Kill(int tier, List<LootEntry> drops) {
	}

	private record Seen(LootEntry entry, long at) {
	}

	private final List<Seen> drops = new ArrayList<>();
	private long questSeenAt = Long.MIN_VALUE / 2;
	private int tier;
	private long pendingSince = -1;
	private String pendingType;
	private long lastKillAt = Long.MIN_VALUE / 2;
	/** Set after "BOSS SLAIN", so the later claim message does not pop a second case. */
	private boolean awaitingClaim;

	public void sidebar(List<String> lines, long now) {
		for (String line : lines) {
			Matcher m = REVENANT.matcher(line);
			if (m.find()) {
				questSeenAt = now;
				if (m.group(1).equals("Atoned Horror")) {
					tier = 5;
				} else if (m.group(2) != null) {
					tier = List.of("I", "II", "III", "IV", "V").indexOf(m.group(2)) + 1;
				}
				return;
			}
			if (OTHER_BOSS.matcher(line).find()) {
				questSeenAt = Long.MIN_VALUE / 2;
				tier = 0;
				return;
			}
		}
	}

	public boolean onRevenantQuest(long now) {
		return now - questSeenAt <= QUEST_MEMORY_MS;
	}

	public int tier() {
		return tier;
	}

	public void chat(String line, String playerName, long now) {
		LootEntry drop = ChatParser.drop(line, playerName);
		if (drop != null) {
			drops.add(new Seen(drop, now));
			return;
		}
		if (ChatParser.isStarted(line)) {
			awaitingClaim = false;
			return;
		}
		if (ChatParser.isFailed(line)) {
			reset();
			return;
		}
		String type = ChatParser.slayerType(line);
		if (type != null) {
			if (pendingSince >= 0) {
				pendingType = type;
			}
			return;
		}
		boolean slain = ChatParser.isSlain(line);
		if (slain || ChatParser.isComplete(line)) {
			if (!slain && awaitingClaim) {
				awaitingClaim = false;
				return;
			}
			if (pendingSince < 0 && now - lastKillAt > DUPLICATE_MS) {
				pendingSince = now;
				pendingType = null;
			}
			awaitingClaim = slain;
		}
	}

	/** Call every tick. @return the kill once all its loot messages have had time to arrive, otherwise null */
	public Kill poll(long now, long collectMs) {
		if (pendingSince < 0) {
			drops.removeIf(d -> now - d.at() > LOOKBACK_MS);
			return null;
		}
		if (now - pendingSince < collectMs) {
			return null;
		}
		long from = pendingSince - LOOKBACK_MS;
		boolean revenant = pendingType != null ? pendingType.equals("Zombie") : onRevenantQuest(pendingSince);
		List<LootEntry> found = new ArrayList<>();
		for (Seen seen : drops) {
			if (seen.at() >= from) {
				found.add(seen.entry());
			}
		}
		pendingSince = -1;
		drops.clear();
		if (!revenant) {
			return null;
		}
		lastKillAt = now;
		// "Zombie Slayer" with a stale tier from long ago: better to say unknown.
		int killTier = onRevenantQuest(now - collectMs) ? tier : 0;
		return new Kill(killTier, List.copyOf(found));
	}

	public boolean isPending() {
		return pendingSince >= 0;
	}

	public void reset() {
		pendingSince = -1;
		awaitingClaim = false;
		drops.clear();
	}
}
