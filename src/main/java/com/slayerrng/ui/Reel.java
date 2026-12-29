package com.slayerrng.ui;

import com.slayerrng.loot.LootEntry;
import com.slayerrng.loot.Rarity;
import com.slayerrng.loot.RevenantLoot;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The strip of cards and the motion curve. Positions are measured in cards. */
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
		for (int i = 0; i < LENGTH; i++) {
			cards.add(filler(pool, random));
		}
		cards.set(WINNER_INDEX, winner);

		// The CS "so close" moment: a very rare card sitting right next to where it stops.
		List<LootEntry> rares = pool.stream()
				.filter(e -> e.rarity().ordinal() >= Rarity.COVERT.ordinal() && !e.equals(winner))
				.toList();
		double jitter = (random.nextDouble() - 0.5) * 0.86;
		if (!rares.isEmpty() && random.nextInt(100) < 45) {
			// Put it on the side the pointer stops closest to.
			int side = jitter >= 0 ? 1 : -1;
			cards.set(WINNER_INDEX + side, rares.get(random.nextInt(rares.size())));
		}
		end = WINNER_INDEX + 0.5 + jitter;
	}

	private static LootEntry filler(List<LootEntry> pool, Random random) {
		int total = 0;
		for (Rarity r : Rarity.values()) {
			if (pool.stream().anyMatch(e -> e.rarity() == r)) {
				total += r.reelWeight;
			}
		}
		int roll = random.nextInt(total);
		for (Rarity r : Rarity.values()) {
			List<LootEntry> tierPool = pool.stream().filter(e -> e.rarity() == r).toList();
			if (tierPool.isEmpty()) {
				continue;
			}
			roll -= r.reelWeight;
			if (roll < 0) {
				return tierPool.get(random.nextInt(tierPool.size()));
			}
		}
		return RevenantLoot.FLESH;
	}

	/** @param progress 0 (start) to 1 (stopped). @return the position under the centre pointer */
	public double position(double progress) {
		double p = Math.max(0, Math.min(1, progress));
		return START + (end - START) * (1 - Math.pow(1 - p, EASE_POWER));
	}
}
