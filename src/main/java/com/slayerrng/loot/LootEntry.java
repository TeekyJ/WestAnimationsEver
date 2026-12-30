package com.slayerrng.loot;

import java.util.List;

/**
 * One possible drop.
 *
 * @param id      stable key, also used to pick the icon
 * @param name    display name
 * @param rarity  colour tier on the reel
 * @param chances base drop chance in percent for boss tiers I to V, 0 = cannot drop at that tier
 * @param aliases names that may appear in the Hypixel drop message
 * @param value   fallback coin value used when the public price feed is unavailable
 */
public record LootEntry(String id, String name, Rarity rarity, double[] chances, List<String> aliases, long value) {
	/** @param tier 1-5, or 0 when unknown */
	public boolean availableAt(int tier) {
		return tier < 1 || tier > 5 || chances[tier - 1] > 0;
	}

	public double chanceAt(int tier) {
		return tier < 1 || tier > 5 ? 0 : chances[tier - 1];
	}
}
