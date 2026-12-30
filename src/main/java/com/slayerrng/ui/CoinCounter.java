package com.slayerrng.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Time-based coin count for the item-value showcase.
 *
 * <p>Each early range has its own linear pace: 0–1K, 1K–10K, 10K–100K and
 * 100K–1M take 1.5 seconds each, and 1M–10M takes 2.5 seconds. The high-value
 * range is deliberately slower: 10M–100M takes 18 seconds (5M coins/second),
 * and counting above 100M continues at that same rate. This gives rare drops
 * time to build anticipation instead of jumping from 10M to their final value.
 * If the item ends partway through a range, the counter stops at that exact
 * item value instead of continuing to the boundary.</p>
 */
final class CoinCounter {
	/** No hidden delay: the requested segment durations include the whole count. */
	static final double START_DELAY = 0.0;

	private static final long[] VALUE_BOUNDARIES = {
			0L, 1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L, 100_000_000L
	};
	private static final double HIGH_VALUE_COINS_PER_SECOND = 5_000_000.0;
	private static final double[] SEGMENT_SECONDS = {
			1.5, 1.5, 1.5, 1.5, 2.5,
			(100_000_000.0 - 10_000_000.0) / HIGH_VALUE_COINS_PER_SECOND
	};

	/** The requested early payday values; after 200M, each new 100M is a payday. */
	private static final long[] MILESTONE_VALUES = {
			1_000_000L, 5_000_000L, 20_000_000L, 50_000_000L,
			100_000_000L, 150_000_000L, 200_000_000L
	};
	private static final long HIGH_MILESTONE_STEP = 100_000_000L;
	private static final long FIRST_HIGH_MILESTONE = 300_000_000L;

	private final long target;
	private final double duration;
	private final List<Segment> segments;
	private final List<Milestone> milestones;

	CoinCounter(long target) {
		if (target < 0) {
			throw new IllegalArgumentException("Coin value cannot be negative");
		}
		this.target = target;
		this.segments = createSegments(target);
		this.duration = durationOf(segments);
		this.milestones = createMilestones();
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
		double countTime = time - START_DELAY;
		for (Segment segment : segments) {
			if (countTime < segment.endTime()) {
				double progress = (countTime - segment.startTime())
						/ (segment.endTime() - segment.startTime());
				double scaled = segment.startValue()
						+ (segment.endValue() - segment.startValue()) * progress;
				// Tolerate a few ULPs at segment boundaries so evaluating at a
				// milestone's nominal time does not floor one coin below it.
				long value = (long) Math.floor(scaled + Math.ulp(scaled) * 4.0);
				return Math.max(0, Math.min(target - 1, value));
			}
		}
		return Math.max(0, target - 1);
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
	 * The configured payday milestones crossed between two displayed values, in
	 * ascending order, followed by the exact final value when it is not already
	 * one of those milestones. Every item price therefore gets a final pop, even
	 * when it is not a scheduled milestone.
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

	/** A milestone value and its nominal showcase time on the piecewise timeline. */
	record Milestone(long value, double time) {
	}

	private List<Milestone> createMilestones() {
		List<Milestone> result = new ArrayList<>();
		if (target == 0) {
			// Even a zero-valued test item gets its final pop at the showcase start.
			return List.of(new Milestone(0L, endTime()));
		}
		for (long value : MILESTONE_VALUES) {
			if (value >= target) {
				break;
			}
			result.add(new Milestone(value, timeForValue(value)));
		}
		for (long value = FIRST_HIGH_MILESTONE; value < target; ) {
			result.add(new Milestone(value, timeForValue(value)));
			if (value > Long.MAX_VALUE - HIGH_MILESTONE_STEP) {
				break;
			}
			value += HIGH_MILESTONE_STEP;
		}
		// The exact target always gets one pop. If it is already a scheduled
		// milestone, the loop above deliberately stopped before adding it again.
		if (result.isEmpty() || result.get(result.size() - 1).value() != target) {
			result.add(new Milestone(target, endTime()));
		}
		return List.copyOf(result);
	}

	private double timeForValue(long value) {
		if (value <= 0) {
			return START_DELAY;
		}
		if (value >= target) {
			return endTime();
		}
		for (Segment segment : segments) {
			if (value <= segment.endValue()) {
				double progress = (double) (value - segment.startValue())
						/ (double) (segment.endValue() - segment.startValue());
				return START_DELAY + segment.startTime()
						+ (segment.endTime() - segment.startTime()) * progress;
			}
		}
		return endTime();
	}

	/**
	 * Build the timeline up to the item's target. Segment times are relative to
	 * the start of the count; the final segment is clipped to the exact target.
	 */
	private static List<Segment> createSegments(long target) {
		if (target <= 0) {
			return List.of();
		}
		List<Segment> result = new ArrayList<>();
		double startTime = 0.0;
		for (int i = 0; i < SEGMENT_SECONDS.length; i++) {
			long startValue = VALUE_BOUNDARIES[i];
			long endValue = VALUE_BOUNDARIES[i + 1];
			if (target <= startValue) {
				break;
			}
			long segmentEnd = Math.min(target, endValue);
			double fraction = (double) (segmentEnd - startValue) / (double) (endValue - startValue);
			double endTime = startTime + SEGMENT_SECONDS[i] * fraction;
			result.add(new Segment(startValue, segmentEnd, startTime, endTime));
			startTime = endTime;
			if (target <= endValue) {
				break;
			}
		}

		long highValueStart = VALUE_BOUNDARIES[VALUE_BOUNDARIES.length - 1];
		if (target > highValueStart) {
			double endTime = startTime + (double) (target - highValueStart) / HIGH_VALUE_COINS_PER_SECOND;
			result.add(new Segment(highValueStart, target, startTime, endTime));
		}
		return List.copyOf(result);
	}

	private static double durationOf(List<Segment> segments) {
		return segments.isEmpty() ? 0.0 : segments.get(segments.size() - 1).endTime();
	}

	/** Total count duration for a target, including a clipped final segment. */
	static double durationFor(long target) {
		if (target < 0) {
			throw new IllegalArgumentException("Coin value cannot be negative");
		}
		return durationOf(createSegments(target));
	}

	/** One linear portion of the counter's value-versus-time timeline. */
	private record Segment(long startValue, long endValue, double startTime, double endTime) {
	}
}
