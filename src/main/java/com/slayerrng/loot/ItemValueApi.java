package com.slayerrng.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slayerrng.SlayerRngClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;

/**
 * Live, keyless SkyBlock prices used by the case counter.
 *
 * <p>SkyCofl's public {@code /api/prices/neu} feed contains both Bazaar and
 * auction-market values and uses NEU's market keys for runes, books and shards.
 * Its flat response supplies one market-snapshot value per item; no player-scoped
 * sell/buy quote is used. The response is fetched off the render thread and cached
 * in the mod config directory. If the feed is unavailable, the editable estimates
 * in {@link RevenantLoot} remain available so an offline game still works.</p>
 */
public final class ItemValueApi {
	public static final String PRICES_URL = "https://sky.coflnet.com/api/prices/neu";
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
	private static final long REFRESH_NANOS = Duration.ofMinutes(10).toNanos();
	private static final long RETRY_NANOS = Duration.ofMinutes(1).toNanos();

	private static final HttpClient CLIENT = HttpClient.newBuilder()
			.connectTimeout(CONNECT_TIMEOUT)
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	private static volatile Map<String, Long> livePrices = Map.of();
	private static volatile Path cacheFile;
	private static volatile long notBefore = Long.MIN_VALUE;
	private static volatile boolean loading;

	private ItemValueApi() {
	}

	/** Load the last good snapshot, if present, and start a background refresh. */
	public static synchronized void initialize(Path configDirectory) {
		cacheFile = configDirectory.resolve("slayerrng-prices.json");
		loadCache();
		refreshIfNeeded();
	}

	/** Return the live per-item value, or the entry's estimate when no price exists. */
	public static long valueFor(LootEntry entry) {
		refreshIfNeeded();
		Long live = livePrices.get(marketKey(entry));
		return live == null ? Math.max(0, entry.value()) : live;
	}

	/** Whether the current snapshot has a real market value for this entry. */
	public static boolean hasLiveValue(LootEntry entry) {
		return livePrices.containsKey(marketKey(entry));
	}

	/** Start one refresh at most; callers may invoke this from any game thread. */
	public static synchronized void refreshIfNeeded() {
		long now = System.nanoTime();
		if (loading || now < notBefore) {
			return;
		}
		loading = true;
		HttpRequest request = HttpRequest.newBuilder(URI.create(PRICES_URL))
				.timeout(REQUEST_TIMEOUT)
				.header("Accept", "application/json")
				.header("User-Agent", "SlayerRng/1.0")
				.GET()
				.build();
		CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenApply(response -> {
					if (response.statusCode() != 200) {
						throw new IllegalStateException("Price API returned HTTP " + response.statusCode());
					}
					return new Snapshot(parsePrices(response.body()), response.body());
				})
				.whenComplete((snapshot, error) -> {
					loading = false;
					if (error != null) {
						notBefore = System.nanoTime() + RETRY_NANOS;
						SlayerRngClient.LOGGER.warn("Could not refresh SkyBlock item prices; using cached/estimated values",
								unwrap(error));
						return;
					}
					livePrices = snapshot.prices();
					notBefore = System.nanoTime() + REFRESH_NANOS;
					saveCache(snapshot.json());
					SlayerRngClient.LOGGER.info("Updated SkyBlock item prices from the public SkyCofl API ({} items)",
							livePrices.size());
				});
	}

	/**
	 * Map our icon IDs to the keys used by SkyCofl/NEU. These special keys matter:
	 * the in-game item ID alone is not enough for runes, enchanted books and shards.
	 */
	public static String marketKey(LootEntry entry) {
		return switch (entry.id()) {
			case "revenant_flesh" -> "REVENANT_FLESH";
			case "foul_flesh" -> "FOUL_FLESH";
			case "revenant_viscera" -> "REVENANT_VISCERA";
			case "undead_catalyst" -> "UNDEAD_CATALYST";
			case "revenant_catalyst" -> "REVENANT_CATALYST";
			case "revenant_shard" -> "SHARD_REVENANT";
			case "pestilence_rune" -> "RUNE_ZOMBIE_SLAYER_1";
			case "smite_vi" -> "SMITE;6";
			case "beheaded_horror" -> "BEHEADED_HORROR";
			case "paragon_shard" -> "SHARD_PARAGON";
			case "snake_rune" -> "RUNE_SNAKE_1";
			case "festering_maggot" -> "FESTERING_MAGGOT";
			case "scythe_blade" -> "SCYTHE_BLADE";
			case "shredded_sinew" -> "SHARD_OF_THE_SHREDDED";
			case "severed_hand" -> "SEVERED_HAND";
			case "warden_heart" -> "WARDEN_HEART";
			case "matcha_dye" -> "DYE_MATCHA";
			default -> entry.id().toUpperCase(Locale.ROOT);
		};
	}

	/** Parse both the current flat SkyCofl response and wrapped price feeds. */
	static Map<String, Long> parsePrices(String json) {
		JsonElement parsed = JsonParser.parseString(json);
		if (!parsed.isJsonObject()) {
			throw new IllegalArgumentException("Price API did not return a JSON object");
		}
		JsonObject object = parsed.getAsJsonObject();
		if (object.has("prices") && object.get("prices").isJsonObject()) {
			object = object.getAsJsonObject("prices");
		}
		Map<String, Long> result = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			try {
				double value = entry.getValue().getAsDouble();
				if (Double.isFinite(value) && value > 0) {
					result.put(entry.getKey(), Math.max(1L, Math.round(value)));
				}
			} catch (RuntimeException ignored) {
				// Metadata fields and malformed entries must not invalidate the feed.
			}
		}
		if (result.isEmpty()) {
			throw new IllegalArgumentException("Price API returned no usable prices");
		}
		return Map.copyOf(result);
	}

	private static void loadCache() {
		Path file = cacheFile;
		if (file == null || !Files.isRegularFile(file)) {
			return;
		}
		try {
			livePrices = parsePrices(Files.readString(file));
			SlayerRngClient.LOGGER.info("Loaded cached SkyBlock item prices");
		} catch (IOException | RuntimeException e) {
			SlayerRngClient.LOGGER.warn("Could not read cached SkyBlock item prices", e);
		}
	}

	private static void saveCache(String json) {
		Path file = cacheFile;
		if (file == null) {
			return;
		}
		try {
			Files.createDirectories(file.getParent());
			Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temporary, json);
			try {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			SlayerRngClient.LOGGER.warn("Could not save cached SkyBlock item prices", e);
		}
	}

	private static Throwable unwrap(Throwable error) {
		return error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
	}

	private record Snapshot(Map<String, Long> prices, String json) {
	}
}
