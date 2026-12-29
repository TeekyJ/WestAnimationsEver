package com.slayerrng.ui;

import com.slayerrng.loot.LootEntry;
import com.slayerrng.loot.RevenantLoot;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The strip of cards and the motion curve. Positions are measured in cards.
 *
 * <p>Filler cards are sampled with each item's <em>real</em> drop chance at this tier,
 * so an item with a 1% drop rate shows up on the reel about as rarely as it drops.
 * The one forced card is the winner itself (inserted at {@link #WINNER_INDEX}); every
 * other card, including the ones right next to the winner, is an honest weighted roll.</p>
 */
public final class Reel {
	public static final int WINNER_INDEX = 55;
	private static final int LENGTH = WINNER_INDEX + 12;
	private static final double START = 5.5;
	/** Higher = faster start and a longer, slower crawl at the end. */
	private static final double EASE_POWER = 3.4;

	public final List<LootEntry> cards = new ArrayList<>(LENGTH);
	private final double end;

	public Reel(LootEntry winner, int tier, Random random) {
		List<LootEntry> pool = RevenantLoot.ALL.stream().filter(e -> e.availableAt(tier)).toList();

		// Weight each item by its real drop chance at this boss tier. When the tier is
		// unknown (0), fall back to the tier V table so chances keep their proportions.
		double[] weights = new double[pool.size()];
		double total = 0;
		for (int i = 0; i < pool.size(); i++) {
			LootEntry entry = pool.get(i);
			double chance = tier >= 1 && tier <= 5 ? entry.chanceAt(tier) : entry.chances()[4];
			weights[i] = Math.max(0, chance);
			total += weights[i];
		}

		for (int i = 0; i < LENGTH; i++) {
			cards.add(pick(pool, weights, total, random));
		}
		cards.set(WINNER_INDEX, winner);

		// Stop somewhere inside the winner card, like CS2.
		double jitter = (random.nextDouble() - 0.5) * 0.86;
		end = WINNER_INDEX + 0.5 + jitter;
	}

	/** Weighted pick: an item's share of the reel matches its share of the real drop table. */
	private static LootEntry pick(List<LootEntry> pool, double[] weights, double total, Random random) {
		if (total <= 0) {
			return pool.get(random.nextInt(pool.size()));
		}
		double roll = random.nextDouble() * total;
		for (int i = 0; i < pool.size(); i++) {
			roll -= weights[i];
			if (roll < 0) {
				return pool.get(i);
			}
		}
		return pool.get(pool.size() - 1);
	}

	/** @param progress 0 (start) to 1 (stopped). @return the position under the centre pointer */
	public double position(double progress) {
		double p = Math.max(0, Math.min(1, progress));
		return START + (end - START) * (1 - Math.pow(1 - p, EASE_POWER));
	}
}
