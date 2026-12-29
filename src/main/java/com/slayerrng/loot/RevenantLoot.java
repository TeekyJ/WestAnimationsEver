package com.slayerrng.loot;

import java.util.List;

/**
 * Revenant Horror drop table (Hypixel SkyBlock Wiki, late 2026).
 * Edit this file if Hypixel changes drops or renames items.
 *
 * <p>The {@code value} column is an editable rough coin-value estimate,
 * used only to decide whether the win is a MAX WIN (see {@code Config.maxWinThreshold})
 * and to drive the coin counter on that showcase. Tune these numbers to whatever
 * the live economy says — they do not affect odds or icons.</p>
 */
public final class RevenantLoot {
	private RevenantLoot() {
	}

	private static LootEntry e(String id, String name, Rarity rarity, long value, double t1, double t2, double t3, double t4, double t5, String... extraAliases) {
		java.util.ArrayList<String> aliases = new java.util.ArrayList<>(List.of(extraAliases));
		aliases.add(name);
		return new LootEntry(id, name, rarity, new double[] {t1, t2, t3, t4, t5}, List.copyOf(aliases), value);
	}

	public static final LootEntry FLESH = e("revenant_flesh", "Revenant Flesh", Rarity.CONSUMER, 20, 100, 100, 100, 100, 100);

	public static final List<LootEntry> ALL = List.of(
		FLESH,
		e("foul_flesh", "Foul Flesh", Rarity.MIL_SPEC, 200, 0, 10, 10, 10, 10),
		e("revenant_viscera", "Revenant Viscera", Rarity.MIL_SPEC, 1_200, 0, 0, 0, 0, 10),
		e("undead_catalyst", "Undead Catalyst", Rarity.RESTRICTED, 55_000, 0, 1, 1, 1, 1),
		e("revenant_catalyst", "Revenant Catalyst", Rarity.RESTRICTED, 85_000, 0, 0.5, 0.5, 0.5, 0.5),
		e("revenant_shard", "Revenant Shard", Rarity.RESTRICTED, 60_000, 0, 0, 1, 1, 1),
		e("pestilence_rune", "Pestilence Rune", Rarity.RESTRICTED, 150_000, 0, 0.25, 0.25, 0.25, 0.25),
		e("smite_vi", "Smite VI Book", Rarity.CLASSIFIED, 320_000, 0, 0, 0.25, 0.25, 0.25, "Smite VI", "Smite 6", "Enchanted Book"),
		e("beheaded_horror", "Beheaded Horror", Rarity.CLASSIFIED, 25_000, 0, 0, 0.1, 0.1, 0.1),
		e("paragon_shard", "Paragon Shard", Rarity.CLASSIFIED, 40_000, 0, 0, 0, 0.1, 0.2),
		e("snake_rune", "Snake Rune", Rarity.CLASSIFIED, 30_000, 0, 0, 0, 0.15, 0.15),
		e("festering_maggot", "Festering Maggot", Rarity.COVERT, 12_000_000, 0, 0, 0, 0.1, 0.1),
		e("scythe_blade", "Scythe Blade", Rarity.COVERT, 5_000_000, 0, 0, 0, 0.1, 0.2),
		e("shredded_sinew", "Shredded Sinew", Rarity.COVERT, 8_000_000, 0, 0, 0, 0, 0.1, "Shard of the Shredded"),
		e("severed_hand", "Severed Hand", Rarity.COVERT, 18_000_000, 0, 0, 0, 0, 0.075, "Smite VII", "Smite 7"),
		e("warden_heart", "Warden Heart", Rarity.GOLD, 45_000_000, 0, 0, 0, 0, 0.02),
		e("matcha_dye", "Matcha Dye", Rarity.GOLD, 5_000, 0.00004, 0.0001, 0.0002, 0.0004, 0.001));
}
