package com.slayerrng.ui;

import com.slayerrng.Config;
import com.slayerrng.loot.LootEntry;
import com.slayerrng.loot.Rarity;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** The case opening popup. It is a real Screen, so you cannot walk or look around while it is up. */
public final class CaseScreen extends Screen {
	private static final int CARD_W = 64;
	private static final int CARD_H = 66;
	private static final int STEP = CARD_W + 3;
	private static final int GOLD = 0xFFFFD700;
	private static final String[] ROMAN = {"", " I", " II", " III", " IV", " V"};

	private final LootEntry winner;
	private final List<LootEntry> others;
	private final int tier;
	private final Config config;
	private final Runnable onReveal;
	private final Reel reel;

	private long startNanos = -1;
	private double skipped;
	private int lastCard = -1;
	private boolean revealed;
	private float lastHealth = -1;

	/** @param others extra drops from the same kill; @param onReveal runs once, when the result is shown or the popup closes */
	public CaseScreen(LootEntry winner, List<LootEntry> others, int tier, Config config, Runnable onReveal) {
		super(Component.literal("Slayer RNG"));
		this.winner = winner;
		this.others = others;
		this.tier = tier;
		this.config = config;
		this.onReveal = onReveal;
		this.reel = new Reel(winner, tier, new Random());
	}

	private double elapsed() {
		if (startNanos < 0) {
			startNanos = System.nanoTime();
		}
		return (System.nanoTime() - startNanos) / 1e9 + skipped;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		if (elapsed() >= config.spinSeconds + config.revealSeconds) {
			onClose();
			return;
		}
		if (config.closeOnLowHealth && minecraft.player != null) {
			float health = minecraft.player.getHealth();
			if (lastHealth >= 0 && health < lastHealth && health < minecraft.player.getMaxHealth() * 0.4F) {
				onClose();
				return;
			}
			lastHealth = health;
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Enter skips to the result. Esc closes. Mouse clicks are ignored on purpose,
		// because you are usually still clicking when the boss dies.
		if (event.key() == 257 || event.key() == 335) {
			double now = elapsed();
			if (now < config.spinSeconds) {
				skipped += config.spinSeconds - now;
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		reveal(false);
		super.removed();
	}

	private void reveal(boolean playSound) {
		if (revealed) {
			return;
		}
		revealed = true;
		if (playSound) {
			if (winner.rarity().ordinal() >= Rarity.COVERT.ordinal()) {
				play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
			} else if (winner.rarity().ordinal() >= Rarity.RESTRICTED.ordinal()) {
				play(SoundEvents.PLAYER_LEVELUP, 1.0F, 0.8F);
			} else {
				play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.2F, 0.7F);
			}
		}
		onReveal.run();
	}

	private void play(SoundEvent sound, float pitch, float volume) {
		if (config.sounds) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fill(0, 0, width, height, 0xB0000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		double time = elapsed();
		double position = reel.position(time / config.spinSeconds);

		int panelW = Math.min(width - 12, 430);
		int panelH = 144;
		int left = (width - panelW) / 2;
		int top = (height - panelH) / 2;
		int right = left + panelW;
		int centre = width / 2;

		g.fill(left, top, right, top + panelH, 0xF0121419);
		g.outline(left, top, panelW, panelH, 0xFF3A3F4B);
		g.fill(left, top, right, top + 2, GOLD);

		String boss = tier == 5 ? "ATONED HORROR V" : "REVENANT HORROR" + ROMAN[tier];
		scaled(g, boss + " CASE", centre, top + 9, 1.4F, 0xFFFFFFFF);
		g.centeredText(font, "Rolling your loot...", centre, top + 25, 0xFF8A909E);

		int reelTop = top + 45;
		int reelLeft = left + 6;
		int reelRight = right - 6;
		g.fill(reelLeft, reelTop - 3, reelRight, reelTop + CARD_H + 3, 0xFF07080B);

		g.enableScissor(reelLeft, reelTop, reelRight, reelTop + CARD_H);
		g.pose().pushMatrix();
		// Sub-pixel translation keeps the slow final crawl smooth.
		g.pose().translate((float) (centre - position * STEP), reelTop);
		int visible = (reelRight - reelLeft) / STEP / 2 + 2;
		int middle = (int) Math.floor(position);
		for (int i = Math.max(0, middle - visible); i <= Math.min(reel.cards.size() - 1, middle + visible); i++) {
			card(g, reel.cards.get(i), i * STEP + 1, 0);
		}
		g.pose().popMatrix();

		// Fade the edges of the strip.
		g.nextStratum();
		for (int i = 0; i < 10; i++) {
			int color = (220 - i * 22) << 24;
			g.fill(reelLeft + i * 5, reelTop, reelLeft + i * 5 + 5, reelTop + CARD_H, color);
			g.fill(reelRight - i * 5 - 5, reelTop, reelRight - i * 5, reelTop + CARD_H, color);
		}
		g.disableScissor();

		// Centre pointer.
		g.nextStratum();
		g.fill(centre, reelTop - 5, centre + 1, reelTop + CARD_H + 5, GOLD);
		for (int i = 0; i < 4; i++) {
			g.fill(centre - 3 + i, reelTop - 8 + i, centre + 4 - i, reelTop - 7 + i, GOLD);
			g.fill(centre - 3 + i, reelTop + CARD_H + 7 - i, centre + 4 - i, reelTop + CARD_H + 8 - i, GOLD);
		}

		g.centeredText(font, "Enter: skip   Esc: close", centre, top + panelH - 14, 0xFF5E6471);

		if (middle != lastCard) {
			if (lastCard >= 0 && time < config.spinSeconds) {
				play(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.3F);
			}
			lastCard = middle;
		}

		if (time >= config.spinSeconds) {
			reveal(true);
			drawResult(g, (float) Math.min(1, (time - config.spinSeconds) / 0.35));
		}
	}

	private void card(GuiGraphicsExtractor g, LootEntry entry, int x, int y) {
		int color = entry.rarity().color;
		g.fill(x, y, x + CARD_W, y + CARD_H, 0xFF22252E);
		g.fillGradient(x, y + 16, x + CARD_W, y + CARD_H - 4, color & 0x00FFFFFF, (color & 0x00FFFFFF) | 0x70000000);
		g.fill(x, y + CARD_H - 4, x + CARD_W, y + CARD_H, color);
		icon(g, entry, x + CARD_W / 2, y + 23, 2.0F);

		// Name on one or two lines, shrunk to fit.
		String name = entry.name();
		String first = name;
		String second = null;
		int space = name.lastIndexOf(' ');
		if (font.width(name) * 0.75F > CARD_W - 4 && space > 0) {
			first = name.substring(0, space);
			second = name.substring(space + 1);
		}
		int widest = Math.max(font.width(first), second == null ? 0 : font.width(second));
		float scale = Math.min(0.75F, (CARD_W - 4F) / widest);
		scaled(g, first, x + CARD_W / 2, y + (second == null ? 48 : 44), scale, 0xFFFFFFFF);
		if (second != null) {
			scaled(g, second, x + CARD_W / 2, y + 52, scale, 0xFFFFFFFF);
		}
	}

	private void drawResult(GuiGraphicsExtractor g, float t) {
		float ease = 1 - (1 - t) * (1 - t) * (1 - t);
		int color = winner.rarity().color;
		int rgb = color & 0x00FFFFFF;
		int centre = width / 2;
		int w = Math.min(width - 24, 240);
		int h = 176;
		int top = (height - h) / 2;

		g.nextStratum();
		g.fill(0, 0, width, height, (int) (ease * 190) << 24);

		g.pose().pushMatrix();
		float grow = 0.75F + 0.25F * ease;
		g.pose().translate(centre, height / 2F);
		g.pose().scale(grow, grow);
		g.pose().translate(-centre, -height / 2F);

		g.fill(centre - w / 2, top, centre + w / 2, top + h, 0xFF14161C);
		g.fillGradient(centre - w / 2, top, centre + w / 2, top + h, rgb, rgb | 0x66000000);
		g.outline(centre - w / 2, top, w, h, color);
		g.fill(centre - w / 2, top + h - 4, centre + w / 2, top + h, color);

		scaled(g, winner.rarity().label.toUpperCase(Locale.ROOT), centre, top + 10, 1.0F, color);
		icon(g, winner, centre, top + 58, 4.5F);
		scaled(g, winner.name(), centre, top + 106, Math.min(1.7F, (w - 12F) / font.width(winner.name())), 0xFFFFFFFF);

		if (tier > 0 && winner.chanceAt(tier) > 0) {
			DecimalFormat format = new DecimalFormat("0.#####", DecimalFormatSymbols.getInstance(Locale.ROOT));
			g.centeredText(font, "Base drop chance: " + format.format(winner.chanceAt(tier)) + "%", centre, top + 126, 0xFFB8BEC9);
		}
		if (!others.isEmpty()) {
			g.centeredText(font, "Also dropped:", centre, top + 141, 0xFF8A909E);
			int shown = Math.min(others.size(), 6);
			int x = centre - shown * 20 / 2;
			for (int i = 0; i < shown; i++) {
				LootEntry other = others.get(i);
				g.fill(x + i * 20 + 1, top + 166, x + i * 20 + 19, top + 168, other.rarity().color);
				g.item(Icons.of(other), x + i * 20 + 2, top + 150);
			}
		}
		g.pose().popMatrix();
	}

	private void icon(GuiGraphicsExtractor g, LootEntry entry, int centreX, int centreY, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(centreX, centreY);
		g.pose().scale(scale, scale);
		g.item(Icons.of(entry), -8, -8);
		g.pose().popMatrix();
	}

	private void scaled(GuiGraphicsExtractor g, String text, int centreX, int y, float scale, int color) {
		g.pose().pushMatrix();
		g.pose().translate(centreX, y);
		g.pose().scale(scale, scale);
		g.centeredText(font, text, 0, 0, color);
		g.pose().popMatrix();
	}
}
