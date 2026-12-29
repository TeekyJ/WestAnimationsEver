package com.slayerrng.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Time-based coin count for a MAX WIN showcase.
 *
 * <p>The displayed value is always derived from time, rather than advanced by a
 * fixed amount per frame. A high-power curve makes the opening deliberately
 * slow: zero stays at zero for a beat, small values creep upward, and the last
 * part of the count becomes very fast. The whole count remains bounded to a
 * short showcase instead of taking minutes to finish.</p>
 */
final class CoinCounter {
	static final double START_DELAY = 0.35;
	static final long MILESTONE_STEP = 5_000_000L;
	private static final double ACCELERATION_POWER = 6.0;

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
		double scaled = target * Math.pow(progress, ACCELERATION_POWER);
		// timeForValue uses a root; tolerate a few ULPs so evaluating at a
		// milestone's nominal time does not floor one coin below that milestone.
		long value = (long) Math.floor(scaled + Math.ulp(scaled) * 4.0);
		return Math.max(0, Math.min(target - 1, value));
	}

	/** Continuous 0..1 time progress used for the coin amount's gradual font growth. */
	double progressAt(double time) {
		if (target == 0 || time <= START_DELAY) {
			return 0;
		}
		if (time >= endTime()) {
			return 1;
		}
		return (time - START_DELAY) / duration;
	}

	List<Milestone> milestones() {
		return milestones;
	}

	/**
	 * Every 5M milestone crossed between two displayed values, in ascending order,
	 * followed by the exact final value when it is not already a 5M milestone.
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

	/** A milestone value and its nominal showcase time on the accelerating curve. */
	record Milestone(long value, double time) {
	}

	private static List<Milestone> createMilestones(long target, double duration) {
		if (target == 0) {
			return List.of();
		}
		List<Milestone> result = new ArrayList<>();
		for (long value = MILESTONE_STEP; value < target; ) {
			result.add(new Milestone(value, timeForValue(target, value, duration)));
			if (value > Long.MAX_VALUE - MILESTONE_STEP) {
				break;
			}
			value += MILESTONE_STEP;
		}
		// The final value gets its own celebration even when it is not a multiple
		// of 5M (and even when it is, so the exact target always lands with a pop).
		if (result.isEmpty() || result.get(result.size() - 1).value() != target) {
			result.add(new Milestone(target, START_DELAY + duration));
		}
		return List.copyOf(result);
	}

	private static double timeForValue(long target, long value, double duration) {
		if (value <= 0) {
			return START_DELAY;
		}
		if (value >= target) {
			return START_DELAY + duration;
		}
		double progress = Math.pow((double) value / (double) target, 1.0 / ACCELERATION_POWER);
		return START_DELAY + duration * progress;
	}

	/**
	 * Keep the count snappy and never longer than the previous small-value count.
	 * Larger values may use a little more time, but the whole counter stays below
	 * six seconds; the acceleration, rather than a long hold, creates the drama.
	 */
	static double durationFor(long target) {
		if (target <= 1_000_000L) {
			return 3.5;
		}
		double millions = (double) target / 1_000_000.0;
		return Math.max(4.0, Math.min(6.0, 3.5 + 0.75 * Math.log10(millions)));
	}
}
