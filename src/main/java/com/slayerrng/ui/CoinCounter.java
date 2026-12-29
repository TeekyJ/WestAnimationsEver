package com.slayerrng.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Time-based coin count for a MAX WIN showcase.
 *
 * <p>The displayed value is always derived from time, rather than advanced by a
 * fixed amount per frame. It therefore keeps increasing through intermediate
 * values even when a milestone pops, shakes or plays a sound. The quadratic
 * curve starts slowly and accelerates as the value gets larger.</p>
 */
final class CoinCounter {
	static final double START_DELAY = 0.45;

	/*
	 * Deliberate payday milestones rather than a pause at every 5M. The exact
	 * item value is always appended as the final milestone.
	 */
	private static final long[] MILESTONE_VALUES = {
		5_000_000L, 10_000_000L, 20_000_000L, 30_000_000L, 40_000_000L,
		50_000_000L, 75_000_000L, 100_000_000L, 150_000_000L, 200_000_000L,
		250_000_000L, 500_000_000L, 750_000_000L, 1_000_000_000L,
		2_000_000_000L, 5_000_000_000L, 10_000_000_000L
	};

	private final long target;
	private final double duration;
	private final List<Milestone> milestones;

	CoinCounter(long target) {
		if (target < 0) {
			throw new IllegalArgumentException("Coin value cannot be negative");
		}
		this.target = target;
		this.duration = durationFor(target);
		this.milestones = createMilestones(target, this.duration);
	}

	/** Seconds from the start of the showcase until the exact value is reached. */
	double endTime() {
		return START_DELAY + duration;
	}

	/**
	 * The value at a point in the showcase. Before the end it is deliberately
	 * capped at target - 1; the exact target belongs to the final frame/hold.
	 */
	long valueAt(double time) {
		if (target == 0 || time <= START_DELAY) {
			return 0;
		}
		if (time >= endTime()) {
			return target;
		}
		double progress = (time - START_DELAY) / duration;
		double scaled = target * progress * progress;
		// timeForValue uses sqrt; tolerate a few ULPs so evaluating at a
		// milestone's nominal time does not floor one coin below that milestone.
		long value = (long) Math.floor(scaled + Math.ulp(scaled) * 4.0);
		return Math.max(0, Math.min(target - 1, value));
	}

	/** Continuous 0..1 count progress used for the coin amount's gradual font growth. */
	double progressAt(double time) {
		if (target == 0 || time <= START_DELAY) {
			return 0;
		}
		if (time >= endTime()) {
			return 1;
		}
		double progress = (time - START_DELAY) / duration;
		return progress * progress;
	}

	List<Milestone> milestones() {
		return milestones;
	}

	/**
	 * Every milestone crossed between two displayed values, in ascending order.
	 *
	 * <p>This is intentionally based on values rather than wall-clock timestamps:
	 * a slow frame can jump over several milestones, and none of those events may
	 * be lost. The half-open/closed bounds also prevent an event from firing twice
	 * when the same value is rendered on consecutive frames.</p>
	 */
	List<Milestone> crossedMilestones(long previousValue, long currentValue) {
		if (currentValue <= previousValue) {
			return List.of();
		}
		List<Milestone> crossed = new ArrayList<>();
		for (Milestone milestone : milestones) {
			if (milestone.value() > previousValue && milestone.value() <= currentValue) {
				crossed.add(milestone);
			}
		}
		return List.copyOf(crossed);
	}

	/** A milestone value and its nominal showcase time on the quadratic curve. */
	record Milestone(long value, double time) {
	}

	private static List<Milestone> createMilestones(long target, double duration) {
		if (target == 0) {
			return List.of();
		}
		List<Milestone> result = new ArrayList<>();
		for (long value : MILESTONE_VALUES) {
			if (value < target) {
				result.add(new Milestone(value, timeForValue(target, value, duration)));
			}
		}
		// The final value gets its own celebration even when it is not round.
		result.add(new Milestone(target, START_DELAY + duration));
		return List.copyOf(result);
	}

	private static double timeForValue(long target, long value, double duration) {
		if (value == target) {
			return START_DELAY + duration;
		}
		double progress = Math.sqrt((double) value / (double) target);
		return START_DELAY + duration * progress;
	}

	/** Longer counts get more time, while the curve itself always accelerates. */
	static double durationFor(long target) {
		if (target <= 1_000_000L) {
			return 3.5;
		}
		double millions = (double) target / 1_000_000.0;
		return Math.max(4.0, Math.min(9.0, 3.5 + 1.75 * Math.log10(millions)));
	}
}
