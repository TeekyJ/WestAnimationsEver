package com.slayerrng;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.slayerrng.detect.ChatParser;
import com.slayerrng.detect.KillTracker;
import com.slayerrng.detect.Sidebar;
import com.slayerrng.loot.ItemValueApi;
import com.slayerrng.loot.LootEntry;
import com.slayerrng.loot.RevenantLoot;
import com.slayerrng.ui.CaseScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class SlayerRngClient implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("slayerrng");

	/** Give up if another menu stays open this long after the kill. */
	private static final long OPEN_TIMEOUT_MS = 10000;
	/** Never keep a chat line hidden longer than this while no case is showing. */
	private static final long HOLD_TIMEOUT_MS = 5000;

	private final KillTracker tracker = new KillTracker();
	private final List<Component> heldMessages = new ArrayList<>();
	private long heldSince;
	private Config config;

	private CaseScreen waiting;
	private long waitingSince;
	private int ticks;

	@Override
	public void onInitializeClient() {
		config = Config.load();
		ItemValueApi.initialize(FabricLoader.getInstance().getConfigDir());

		ClientReceiveMessageEvents.ALLOW_GAME.register(this::onMessage);
		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			tracker.reset();
			waiting = null;
			heldMessages.clear();
		});
		registerCommands();
	}

	private static long now() {
		return System.nanoTime() / 1_000_000;
	}

	private boolean onMessage(Component message, boolean overlay) {
		if (overlay || !config.enabled) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		String name = mc.getUser().getName();
		boolean isDrop = false;
		// Some Hypixel messages bundle several lines into one component.
		for (String line : ChatParser.strip(message.getString()).split("\n")) {
			tracker.chat(line, name, now());
			isDrop |= ChatParser.drop(line, name) != null;
		}
		if (isDrop && config.hideSpoilers && tracker.onRevenantQuest(now())) {
			if (heldMessages.isEmpty()) {
				heldSince = now();
			}
			heldMessages.add(message);
			return false;
		}
		return true;
	}

	private void releaseMessages() {
		if (heldMessages.isEmpty()) {
			return;
		}
		List<Component> copy = List.copyOf(heldMessages);
		heldMessages.clear();
		Minecraft mc = Minecraft.getInstance();
		copy.forEach(mc.gui.hud.getChat()::addServerSystemMessage);
	}

	private void onTick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		long now = now();
		if (ticks++ % 5 == 0) {
			tracker.sidebar(Sidebar.lines(mc), now);
		}

		KillTracker.Kill kill = tracker.poll(now, config.lootDelayMs);
		if (kill != null && config.enabled) {
			queue(kill.tier(), kill.drops());
		}

		if (waiting != null) {
			// Never replace a menu (or your half-typed chat message); wait for it to close.
			if (mc.gui.screen() == null) {
				mc.gui.setScreen(waiting);
				waiting = null;
			} else if (now - waitingSince > OPEN_TIMEOUT_MS) {
				waiting = null;
			}
		}

		if (!heldMessages.isEmpty() && waiting == null && !tracker.isPending()
				&& !(mc.gui.screen() instanceof CaseScreen) && now - heldSince > HOLD_TIMEOUT_MS) {
			releaseMessages();
		}
	}

	private void queue(int tier, List<LootEntry> drops) {
		// The rarest drop is the case result; everything else appears as icons underneath.
		List<LootEntry> sorted = new ArrayList<>(drops);
		sorted.sort(Comparator.<LootEntry>comparingInt(e -> e.rarity().ordinal()).reversed()
				.thenComparingDouble(e -> e.chanceAt(5)));
		LootEntry winner = sorted.isEmpty() ? RevenantLoot.FLESH : sorted.removeFirst();
		if (!winner.availableAt(tier)) {
			tier = 0;
		}
		waiting = new CaseScreen(winner, sorted, tier, config, this::releaseMessages);
		waitingSince = now();
	}

	private void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> dispatcher.register(literal("slayerrng")
				.executes(c -> say(c.getSource(), "/slayerrng test [tier] [item] | toggle | spoilers | sounds | status"))
				.then(literal("test")
						.executes(c -> test(c.getSource(), 5, null))
						.then(argument("tier", IntegerArgumentType.integer(1, 5))
								.executes(c -> test(c.getSource(), IntegerArgumentType.getInteger(c, "tier"), null))
								.then(argument("item", StringArgumentType.greedyString())
										.executes(c -> test(c.getSource(), IntegerArgumentType.getInteger(c, "tier"),
												StringArgumentType.getString(c, "item"))))))
				.then(literal("toggle").executes(c -> {
					config.enabled = !config.enabled;
					config.save();
					releaseMessages();
					return say(c.getSource(), "Animation " + onOff(config.enabled));
				}))
				.then(literal("spoilers").executes(c -> {
					config.hideSpoilers = !config.hideSpoilers;
					config.save();
					releaseMessages();
					return say(c.getSource(), "Hiding drop messages until the reveal: " + onOff(config.hideSpoilers));
				}))
				.then(literal("sounds").executes(c -> {
					config.sounds = !config.sounds;
					config.save();
					return say(c.getSource(), "Sounds " + onOff(config.sounds));
				}))
				.then(literal("status").executes(c -> say(c.getSource(),
						"Animation " + onOff(config.enabled)
								+ ", Revenant quest on sidebar: " + (tracker.onRevenantQuest(now()) ? "yes, tier " + tracker.tier() : "no"))))));
	}

	private static String onOff(boolean value) {
		return value ? "ON" : "OFF";
	}

	private static int say(FabricClientCommandSource source, String text) {
		source.sendFeedback(Component.literal("[Slayer RNG] " + text));
		return 1;
	}

	/** Preview without killing anything. Picks a random item unless one is named. */
	private int test(FabricClientCommandSource source, int tier, String item) {
		List<LootEntry> pool = RevenantLoot.ALL.stream().filter(e -> e.availableAt(tier)).toList();
		LootEntry winner = item == null ? pool.get(new Random().nextInt(pool.size())) : ChatParser.byName(item);
		if (winner == null || !winner.availableAt(tier)) {
			return say(source, "That item does not drop at tier " + tier + ".");
		}
		// The chat box is still open here; the case appears as soon as it closes.
		queue(tier, winner == RevenantLoot.FLESH ? List.of() : List.of(winner));
		return 1;
	}
}
