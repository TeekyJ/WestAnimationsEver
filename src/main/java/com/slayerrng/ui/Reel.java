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
 *
 * <p>The motion is a hand-tuned CS2-style curve (see {@link #CURVE_X}): a blistering
 * launch, a long steady deceleration through readable cards, then a long incremental
 * crawl over the last few cards so the winning card visibly creeps into the centre pointer
 * and eases to a dead stop. The early part is a monotone cubic (PCHIP); the final tail
 * is one cubic Hermite curve with a zero end tangent. That gives the reel a long,
 * continuously decreasing final crawl instead of a sudden stop at the last few pixels.</p>
 */
public final class Reel {
	public static final int WINNER_INDEX = 105;
	private static final int LENGTH = WINNER_INDEX + 14;
	private static final double START = 5.5;

	/**
	 * Early motion curve control points: fraction of spin time -> fraction of travel.
	 * The first fifth of the time covers the blur (almost half the cards), and the
	 * middle brakes steadily. The .78 point is a tangent helper for the PCHIP join at
	 * .68; from there a single cubic tail handles the long, gentle final crawl.
	 */
	private static final double[] CURVE_X = {0.00, 0.04, 0.12, 0.25, 0.40, 0.55, 0.68, 0.78};
	private static final double[] CURVE_Y = {0.00, 0.20, 0.42, 0.62, 0.76, 0.86, 0.92, 0.955};
	private static final int TAIL_START_INDEX = 6;
	/** PCHIP derivatives at the control points, computed once. */
	private static final double[] CURVE_M = derivatives(CURVE_X, CURVE_Y);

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

		// Land dead centre on the winner card — never near its beginning or end edge.
		// The tiny ±0.12 card jitter is only there so repeated openings don't stop on
		// the exact same pixel; the pointer always ends inside the middle of the card.
		double jitter = (random.nextDouble() - 0.5) * 0.24;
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
		return START + (end - START) * curve(clamp01(progress));
	}

	/**
	 * How fast the reel is moving at this point of the spin, in cards per second.
	 * Used to shape the tick sounds: silent during the opening blur, then ticking
	 * slower, deeper and louder as the reel brakes towards the stop.
	 */
	public double speedCardsPerSecond(double progress, double spinSeconds) {
		if (spinSeconds <= 0) {
			return 0;
		}
		return Math.max(0, derivative(clamp01(progress)) * (end - START) / spinSeconds);
	}

	// ---------------------------------------------------------------- motion curve (PCHIP + Hermite tail)

	private static double clamp01(double v) {
		return Math.max(0, Math.min(1, v));
	}

	private static int segment(double p) {
		for (int i = 0; i < CURVE_X.length - 1; i++) {
			if (p <= CURVE_X[i + 1] || i == CURVE_X.length - 2) {
				return i;
			}
		}
		return CURVE_X.length - 2;
	}

	private static double curve(double p) {
		p = clamp01(p);
		if (p >= CURVE_X[TAIL_START_INDEX]) {
			return tailCurve(p);
		}
		int i = segment(p);
		double h = CURVE_X[i + 1] - CURVE_X[i];
		double t = (p - CURVE_X[i]) / h;
		double t2 = t * t;
		double t3 = t2 * t;
		double h00 = 2 * t3 - 3 * t2 + 1;
		double h10 = t3 - 2 * t2 + t;
		double h01 = -2 * t3 + 3 * t2;
		double h11 = t3 - t2;
		return h00 * CURVE_Y[i] + h10 * h * CURVE_M[i] + h01 * CURVE_Y[i + 1] + h11 * h * CURVE_M[i + 1];
	}

	/** d(curve)/d(progress) — a speed multiplier relative to the reel's average speed. */
	private static double derivative(double p) {
		p = clamp01(p);
		if (p >= CURVE_X[TAIL_START_INDEX]) {
			return tailDerivative(p);
		}
		int i = segment(p);
		double h = CURVE_X[i + 1] - CURVE_X[i];
		double t = (p - CURVE_X[i]) / h;
		double dh00 = 6 * t * t - 6 * t;
		double dh10 = 3 * t * t - 4 * t + 1;
		double dh01 = -6 * t * t + 6 * t;
		double dh11 = 3 * t * t - 2 * t;
		return (dh00 * CURVE_Y[i] + dh10 * h * CURVE_M[i]
				+ dh01 * CURVE_Y[i + 1] + dh11 * h * CURVE_M[i + 1]) / h;
	}

	/**
	 * The final 32% of the spin is one cubic Hermite segment. Its incoming tangent
	 * is the PCHIP tangent at .68, so there is no kick at the join; its outgoing
	 * tangent is zero, so the reel eases into the stop over the whole tail.
	 */
	private static double tailCurve(double p) {
		double x0 = CURVE_X[TAIL_START_INDEX];
		double h = 1.0 - x0;
		double t = (p - x0) / h;
		double t2 = t * t;
		double t3 = t2 * t;
		double h00 = 2 * t3 - 3 * t2 + 1;
		double h10 = t3 - 2 * t2 + t;
		double h01 = -2 * t3 + 3 * t2;
		return h00 * CURVE_Y[TAIL_START_INDEX] + h10 * h * CURVE_M[TAIL_START_INDEX] + h01;
	}

	private static double tailDerivative(double p) {
		double x0 = CURVE_X[TAIL_START_INDEX];
		double h = 1.0 - x0;
		double t = (p - x0) / h;
		double dh00 = 6 * t * t - 6 * t;
		double dh10 = 3 * t * t - 4 * t + 1;
		double dh01 = -6 * t * t + 6 * t;
		return (dh00 * CURVE_Y[TAIL_START_INDEX] + dh10 * h * CURVE_M[TAIL_START_INDEX] + dh01) / h;
	}

	/** Fritsch-Carlson monotone cubic derivatives (PCHIP): smooth, and never overshoots a segment. */
	private static double[] derivatives(double[] x, double[] y) {
		int n = x.length;
		double[] h = new double[n - 1];
		double[] delta = new double[n - 1];
		for (int i = 0; i < n - 1; i++) {
			h[i] = x[i + 1] - x[i];
			delta[i] = (y[i + 1] - y[i]) / h[i];
		}
		double[] m = new double[n];
		for (int i = 1; i < n - 1; i++) {
			if (delta[i - 1] * delta[i] <= 0) {
				m[i] = 0;
			} else {
				double w1 = 2 * h[i] + h[i - 1];
				double w2 = h[i] + 2 * h[i - 1];
				m[i] = (w1 + w2) / (w1 / delta[i - 1] + w2 / delta[i]);
			}
		}
		m[0] = endpointDerivative(h[0], h[1], delta[0], delta[1]);
		m[n - 1] = endpointDerivative(h[n - 2], h[n - 3], delta[n - 2], delta[n - 3]);
		return m;
	}

	private static double endpointDerivative(double h0, double h1, double delta0, double delta1) {
		double d = ((2 * h0 + h1) * delta0 - h0 * delta1) / (h0 + h1);
		if (d * delta0 <= 0) {
			return 0;
		}
		if (delta0 * delta1 < 0 && Math.abs(d) > Math.abs(3 * delta0)) {
			return 3 * delta0;
		}
		return d;
	}
}
