package com.slayerrng.loot;

import java.util.List;

/**
 * Revenant Horror drop table (Hypixel SkyBlock Wiki, late 2026).
 * Edit this file if Hypixel changes drops or renames items.
 *
 * <p>The {@code value} column is an editable fallback coin-value estimate. Live
 * public market prices are loaded by {@link ItemValueApi}; these values are used
 * only when a price is unavailable (including offline play), to decide whether
 * the win is a MAX WIN (see {@code Config.maxWinThreshold}) and to drive its coin
 * counter. They do not affect odds or icons.</p>
 */
public final class RevenantLoot {
	private RevenantLoot() {
	}

	private static LootEntry e(String id, String name, Rarity rarity, long value, double t1, double t2, double t3, double t4, double t5, String... extraAliases) {
		java.util.ArrayList<String> aliases = new java.util.ArrayList<>(List.of(extraAliases));
		aliases.add(name);
		return new LootEntry(id, name, rarity, new double[] {t1, t2, t3, t4, t5}, List.copyOf(aliases), value);
	}

	public static final LootEntry FLESH = e("revenant_flesh", "Revenant Flesh", Rarity.UNCOMMON, 20, 100, 100, 100, 100, 100);

	public static final List<LootEntry> ALL = List.of(
		FLESH,
		e("foul_flesh", "Foul Flesh", Rarity.RARE, 200, 0, 10, 10, 10, 10),
		e("revenant_viscera", "Revenant Viscera", Rarity.RARE, 1_200, 0, 0, 0, 0, 10),
		e("undead_catalyst", "Undead Catalyst", Rarity.RARE, 55_000, 0, 1, 1, 1, 1),
		e("revenant_catalyst", "Revenant Catalyst", Rarity.EPIC, 85_000, 0, 0.5, 0.5, 0.5, 0.5),
		e("revenant_shard", "Revenant Shard", Rarity.RARE, 60_000, 0, 0, 1, 1, 1),
		e("pestilence_rune", "Pestilence Rune", Rarity.RARE, 150_000, 0, 0.25, 0.25, 0.25, 0.25),
		e("smite_vi", "Smite VI Book", Rarity.RARE, 320_000, 0, 0, 0.25, 0.25, 0.25, "Smite VI", "Smite 6", "Enchanted Book"),
		e("beheaded_horror", "Beheaded Horror", Rarity.EPIC, 25_000, 0, 0, 0.1, 0.1, 0.1),
		e("paragon_shard", "Paragon Shard", Rarity.LEGENDARY, 40_000, 0, 0, 0, 0.1, 0.2),
		e("snake_rune", "Snake Rune", Rarity.LEGENDARY, 30_000, 0, 0, 0, 0.15, 0.15),
		e("festering_maggot", "Festering Maggot", Rarity.EPIC, 12_000_000, 0, 0, 0, 0.1, 0.1),
		e("scythe_blade", "Scythe Blade", Rarity.LEGENDARY, 5_000_000, 0, 0, 0, 0.1, 0.2),
		e("shredded_sinew", "Shredded Sinew", Rarity.LEGENDARY, 8_000_000, 0, 0, 0, 0, 0.1, "Shard of the Shredded"),
		e("severed_hand", "Severed Hand", Rarity.LEGENDARY, 18_000_000, 0, 0, 0, 0, 0.075, "Smite VII", "Smite 7"),
		e("warden_heart", "Warden Heart", Rarity.LEGENDARY, 45_000_000, 0, 0, 0, 0, 0.02),
		// Offline fallback snapshot; ItemValueApi replaces this with the live market value.
		e("matcha_dye", "Matcha Dye", Rarity.LEGENDARY, 115_000_000, 0.00004, 0.0001, 0.0002, 0.0004, 0.001));
}
