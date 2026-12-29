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
import net.minecraft.world.item.ItemStack;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The CS2-style case opening. Four acts, all fullscreen over the vanilla blurred
 * background (like CS2: the world behind is blurred, the animation is sharp):
 * <ol>
 *   <li><b>Case</b> — a Revenant case with a zombie face sits closed, shakes with
 *       anticipation, then the lid lifts with a golden glow. Your loot is still hidden.</li>
 *   <li><b>Spin</b> — the odds-true reel races across the whole screen, braking
 *       through a long incremental crawl before it glides to a stop.</li>
 *   <li><b>Settle</b> — the stopped reel sits on the winner for a beat, glowing,
 *       so you can see what you got before the showcase.</li>
 *   <li><b>Showcase</b> — the winning item zooms in big and floats in a rarity glow
 *       with rings, sparkles and a flash, like the CS2 skin showcase. Worthy drops
 *       add a MAX WIN gold rain and stepped coin counter.</li>
 * </ol>
 * It is a real Screen, so you cannot walk or look around while it is up.
 */
public final class CaseScreen extends Screen {
	private static final int GOLD = 0xFFFFD700;
	private static final int POINTER = 0xFFF5F7FA;
	private static final String[] ROMAN = {"", " I", " II", " III", " IV", " V"};
	/** Extra seconds the finished showcase is held on screen before it closes itself. */
	private static final double SHOWCASE_HOLD = 1.3;
	/**
	 * MAX WIN values move on a readable 5M grid rather than arbitrary fractions of
	 * the item value. The exact estimated value is kept as the final stop so a drop
	 * whose worth is not divisible by 5M does not have its value changed.
	 */
	private static final long COIN_INCREMENT = 5_000_000L;
	private static final double COIN_START_SECONDS = 0.45;
	private static final double COIN_RISE_SECONDS = 0.42;
	private static final double COIN_HOLD_SECONDS = 0.80;
	private static final double COIN_CYCLE_SECONDS = COIN_RISE_SECONDS + COIN_HOLD_SECONDS;
	private static final double COIN_FINAL_HOLD_SECONDS = 1.25;
	private static final double COIN_POP_SECONDS = 0.48;
	private static final double COIN_BURST_SECONDS = 0.65;

	private final LootEntry winner;
	private final List<LootEntry> others;
	private final int tier;
	private final Config config;
	private final Runnable onReveal;
	private final Reel reel;

	private long startNanos = -1;
	private double skipped;
	private int lastCard = -1;
	private double lastTickAt = -1;
	private boolean revealed;
	private boolean lidSoundPlayed;
	private boolean settleSoundPlayed;
	private int lastCoinStop = -1;
	private float lastHealth = -1;

	// Reel geometry, recomputed every frame from the window size so the strip
	// fills the screen on any GUI scale (CS2-style) instead of a small centred box.
	private int cardW = 64;
	private int cardH = 66;
	private int step = 67;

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

	/** When the reel starts spinning (end of the case intro). */
	private double caseEnd() {
		return config.caseOpenSeconds;
	}

	/** When the reel stops (start of the settle beat). */
	private double spinEnd() {
		return config.caseOpenSeconds + config.spinSeconds;
	}

	/** When the showcase starts (end of the settle beat). */
	private double settleEnd() {
		return spinEnd() + config.settleSeconds;
	}

	/**
	 * A MAX WIN can have several 5M stops now, so its showcase gets enough time for
	 * every rise, hold and the final pop instead of being closed mid-count.
	 */
	private double showcaseDuration() {
		double duration = config.revealSeconds + SHOWCASE_HOLD;
		if (isMaxWin()) {
			duration = Math.max(duration, maxWinCounterEnd() + COIN_FINAL_HOLD_SECONDS);
		}
		return duration;
	}

	private String bossLabel() {
		int t = Math.max(0, Math.min(5, tier));
		return tier == 5 ? "ATONED HORROR V" : "REVENANT HORROR" + ROMAN[t];
	}

	private boolean isMaxWin() {
		return winner.value() > config.maxWinThreshold;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		if (elapsed() >= settleEnd() + showcaseDuration()) {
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
		// Enter opens the case instantly, then skips straight to the showcase, then dismisses it.
		// Esc closes the popup at any point.
		// Mouse clicks are ignored on purpose, because you are usually still
		// clicking when the boss dies.
		if (event.key() == 257 || event.key() == 335) {
			double now = elapsed();
			if (now < settleEnd()) {
				// Skip the case intro, the spin and the settle beat in one go.
				skipped += settleEnd() - now;
			} else {
				// The showcase is up: Enter dismisses it.
				onClose();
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
			if (isMaxWin()) {
				play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1.0F);
			} else if (winner.rarity().ordinal() >= Rarity.COVERT.ordinal()) {
				play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
			} else if (winner.rarity().ordinal() >= Rarity.RESTRICTED.ordinal()) {
				play(SoundEvents.PLAYER_LEVELUP, 1.0F, 0.8F);
			} else {
				play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.2F, 0.7F);
			}
		}
		onReveal.run();
	}

	/**
	 * The ratchet tick as each card passes the pointer. Silent during the opening
	 * blur (above 20 cards/sec it would just be noise); as the reel brakes, the
	 * ticks space out, drop in pitch and get louder — the slowing tick-tick-tick
	 * is what builds the anticipation at the end.
	 */
	private void tickSound(double progress, double time) {
		if (!config.sounds || time - lastTickAt < 0.045) {
			return;
		}
		double speed = reel.speedCardsPerSecond(progress, config.spinSeconds);
		if (speed > 20) {
			return;
		}
		lastTickAt = time;
		float capped = (float) Math.min(20, speed);
		float pitch = 0.78F + capped * 0.035F;
		float volume = 0.48F - capped / 20F * 0.30F;
		play(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume);
	}

	private void play(SoundEvent sound, float pitch, float volume) {
		if (config.sounds) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// The vanilla background: the world behind, blurred, with a soft gradient.
		// Exactly like CS2 — everything that is not the animation is blurred.
		super.extractBackground(g, mouseX, mouseY, partialTick);
		// A whisper of extra vignette top and bottom to seat the white/gold UI.
		int vh = Math.max(1, height / 4);
		g.fillGradient(0, 0, width, vh, 0x33000000, 0x00000000);
		g.fillGradient(0, height - vh, width, height, 0x00000000, 0x33000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		double time = elapsed();

		if (time < caseEnd()) {
			// Act 1: the closed case. The loot is never shown here.
			float p = (float) Math.max(0, Math.min(1, time / config.caseOpenSeconds));
			drawCase(g, p, time);
			return;
		}

		// Act 2: the reel, then Act 3: the settle beat on the stopped reel.
		double spinLocal = time - caseEnd();
		double progress = Math.max(0, Math.min(1, spinLocal / config.spinSeconds));
		boolean settled = time >= spinEnd();
		double settleLocal = settled ? time - spinEnd() : 0;
		drawSpin(g, progress, spinLocal, settled, settleLocal, time >= settleEnd());

		int middle = (int) Math.floor(reel.position(progress));
		if (middle != lastCard) {
			if (lastCard >= 0 && time < spinEnd()) {
				tickSound(progress, time);
			}
			lastCard = middle;
		}

		// The reel has landed: one deep thunk, then the winner glows under the pointer.
		if (settled && !settleSoundPlayed) {
			settleSoundPlayed = true;
			play(SoundEvents.UI_BUTTON_CLICK.value(), 0.5F, 0.9F);
		}

		// Act 4: the showcase. The frozen reel stays behind the dim so the item
		// zooms out of the winning card it just landed on.
		if (time >= settleEnd()) {
			reveal(true);
			double showcaseLocal = time - settleEnd();
			updateCoinStopSound(showcaseLocal);
			float showcaseT = (float) Math.max(0, Math.min(1, showcaseLocal / config.revealSeconds));
			drawShowcase(g, showcaseT, showcaseLocal);
		}
	}

	// ---------------------------------------------------------------- Act 1: the case

	/**
	 * The Revenant case: a steel box with gold trim and a zombie face on the front.
	 * It trembles, the lid creaks up with a golden glow, then the reel takes over.
	 * Nothing about your drop is visible yet — no spoilers.
	 */
	private void drawCase(GuiGraphicsExtractor g, float p, double time) {
		int cx = width / 2;
		int w = Math.min(360, Math.max(140, Math.min(width - 12, (int) (height * 1.6F))));
		int h = (int) (w * 0.64F);
		int top = height / 2 - h / 2 - 6;
		int left = cx - w / 2;
		int lidH = Math.max(14, (int) (h * 0.30F));

		// Lid opens between 30% and 70% of the intro, easing out as it lifts.
		float lidRaw = clamp01((p - 0.30F) / 0.40F);
		float lid = easeOutCubic(lidRaw);

		// Anticipation tremble while the lid is still shut.
		int shake = p < 0.30F ? (int) (Math.sin(time * 46) * 1.6 * (p / 0.30F)) : 0;
		int x0 = left + shake;

		// Ground shadow.
		g.fill(x0 + 10, top + h - 4, x0 + w - 10, top + h + 6, 0x80000000);

		// Title above the case.
		int titleY = Math.max(8, top - 50);
		scaled(g, bossLabel() + " CASE", cx, titleY, 2.3F, 0xFFFFFFFF);
		g.centeredText(font, tier > 0 ? "Tier " + ROMAN[Math.max(0, Math.min(5, tier))].trim() + " drop"
				: "Revenant Horror drop", cx, titleY + 24, 0xFFC8CDD8);

		// Golden glow spilling out as the lid lifts.
		int glowH = (int) (lidH * lid);
		if (glowH > 0) {
			int ga = (int) (lid * 215);
			g.fillGradient(x0 + 4, top + lidH - glowH, x0 + w - 4, top + lidH,
					(ga << 24) | (GOLD & 0x00FFFFFF),
					(Math.min(255, ga + 40) << 24) | 0x00FFFFFF);
			int coreH = Math.max(0, glowH - 8);
			if (coreH > 0) {
				g.fill(x0 + w / 4, top + lidH - coreH, x0 + 3 * w / 4, top + lidH,
						withAlpha(0xFFFFFFFF, (int) (lid * 230)));
			}
		}

		// Body.
		int bodyTop = top + lidH;
		g.fillGradient(x0, bodyTop, x0 + w, top + h, 0xFF363B47, 0xFF14161D);
		g.fill(x0, bodyTop, x0 + w, bodyTop + 2, GOLD);
		g.fill(x0, top + h - 3, x0 + w, top + h, GOLD);
		g.outline(x0 + 8, bodyTop + 8, w - 16, h - lidH - 16, 0xFF4A505E);

		// Corner rivets.
		rivet(g, x0 + 11, bodyTop + 11);
		rivet(g, x0 + w - 15, bodyTop + 11);
		rivet(g, x0 + 11, top + h - 15);
		rivet(g, x0 + w - 15, top + h - 15);

		// The zombie face stamped on the front.
		float faceScale = Math.max(3F, w * 0.021F);
		int faceY = bodyTop + (h - lidH) / 2 - 4;
		iconStack(g, Icons.zombieHead(), cx + shake, faceY, faceScale);

		// Name plate along the bottom.
		scaled(g, bossLabel(), cx + shake, top + h - 20, 0.85F, GOLD);

		// Lid: slides up and fades as it opens.
		int lidRise = (int) (lid * lidH * 1.25F);
		int lidTop = top - lidRise;
		int lidDrawH = Math.max(6, (int) (lidH * (1 - lid * 0.55F)));
		int lidAlpha = (int) (255 * (1 - lid * 0.45F));
		g.fillGradient(x0, lidTop, x0 + w, lidTop + lidDrawH,
				withAlpha(0xFF454B59, lidAlpha), withAlpha(0xFF20232B, lidAlpha));
		g.fill(x0, lidTop + lidDrawH - 2, x0 + w, lidTop + lidDrawH, withAlpha(GOLD, lidAlpha));
		// Handle.
		g.fill(cx + shake - 14, lidTop - 6, cx + shake + 14, lidTop, withAlpha(0xFF2B2F38, lidAlpha));
		// Glowing zombie eyes on the lid front, fading as it opens.
		if (lid < 0.9F) {
			int eyeA = (int) (230 * (1 - lid));
			int eyeY = lidTop + lidDrawH / 2 - 2;
			int spread = Math.max(6, w / 16);
			g.fill(cx + shake - spread - 3, eyeY, cx + shake - spread + 3, eyeY + 4, withAlpha(0xFF7DFF5A, eyeA));
			g.fill(cx + shake + spread - 3, eyeY, cx + shake + spread + 3, eyeY + 4, withAlpha(0xFF7DFF5A, eyeA));
		}

		// The satisfying creak as the lid starts to lift.
		if (lidRaw > 0 && !lidSoundPlayed) {
			lidSoundPlayed = true;
			play(SoundEvents.CHEST_OPEN, 0.9F, 0.9F);
		}

		// Pulsing prompt under the case.
		float pulse = 0.6F + 0.4F * (float) Math.sin(time * 5.0);
		g.centeredText(font, "Press ENTER to open the case", cx, top + h + 16,
				withAlpha(0xFFFFFFFF, (int) (pulse * 255)));
	}

	private static void rivet(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x, y, x + 4, y + 4, 0xFF8A909E);
	}

	// ---------------------------------------------------------------- Act 2: the reel

	private void drawSpin(GuiGraphicsExtractor g, double progress, double spinLocal, boolean settled, double settleLocal, boolean showcase) {
		cardW = Math.max(58, Math.min(118, width / 13));
		cardH = (int) (cardW * 1.06F);
		step = cardW + 4;

		double position = reel.position(progress);
		int centre = width / 2;
		int reelTop = height / 2 - cardH / 2 - 4;
		int margin = Math.max(4, width / 22);
		int reelLeft = margin;
		int reelRight = width - margin;

		// Title sits high, like CS2, leaving the strip room to breathe. Once the
		// showcase takes over it owns the screen, so the ghosted reel keeps only its strip.
		if (!showcase) {
			int titleY = Math.max(12, reelTop - 62);
			scaled(g, bossLabel() + " CASE", centre, titleY, 2.2F, 0xFFFFFFFF);
			// Once the reel has stopped the line goes quiet on purpose: nothing is named
			// yet, the card under the pointer just glows and breathes, and the reveal
			// still belongs to the showcase.
			if (!settled) {
				g.centeredText(font, "Rolling your loot...", centre, reelTop - 30, 0xFF9AA1AF);
			}
		}

		// Strip backdrop with gold hairlines.
		g.fill(reelLeft, reelTop - 4, reelRight, reelTop + cardH + 4, 0xB30B0D12);
		g.fill(reelLeft, reelTop - 4, reelRight, reelTop - 2, 0x99FFD700);
		g.fill(reelLeft, reelTop + cardH + 2, reelRight, reelTop + cardH + 4, 0x99FFD700);

		g.enableScissor(reelLeft, reelTop, reelRight, reelTop + cardH);
		int visible = (reelRight - reelLeft) / step / 2 + 2;
		int middle = (int) Math.floor(position);
		g.pose().pushMatrix();
		// Sub-pixel translation keeps the slow final crawl smooth.
		g.pose().translate((float) (centre - position * step), reelTop);
		for (int i = Math.max(0, middle - visible); i <= Math.min(reel.cards.size() - 1, middle + visible); i++) {
			card(g, reel.cards.get(i), i * step + 2, 0);
		}
		g.pose().popMatrix();

		// Immediate-mode GUI has no real motion buffer, so fake it with translucent
		// trailing copies. The offset and opacity follow reel speed and disappear as
		// the cards settle, leaving the slow final crawl crisp and readable.
		double speed = reel.speedCardsPerSecond(progress, config.spinSeconds);
		float blur = settled ? 0F : (float) Math.max(0, Math.min(1, (speed - 1.5) / 24.0));
		if (blur > 0.01F) {
			drawReelGhosts(g, position, centre, reelTop, visible, middle, blur);
		}

		// Fade the edges of the strip into the blur.
		g.nextStratum();
		int fade = Math.min(72, (reelRight - reelLeft) / 6);
		for (int x = 0; x < fade; x += 4) {
			int color = (int) (200 * (1 - (float) x / fade)) << 24;
			g.fill(reelLeft + x, reelTop, reelLeft + x + 4, reelTop + cardH, color);
			g.fill(reelRight - x - 4, reelTop, reelRight - x, reelTop + cardH, color);
		}
		g.disableScissor();

		// Centre pointer: a crisp white hairline and a small inverted marker, rather
		// than a heavy gold bar with chunky arrows. The dark backing keeps it readable
		// over both bright and dark cards without adding another coloured element.
		g.nextStratum();
		if (settled) {
			float pulse = 0.5F + 0.5F * (float) Math.sin(settleLocal * 6.0);
			int halo = (int) (45 + pulse * 45);
			int haloRgb = winner.rarity().color & 0x00FFFFFF;
			g.fill(centre - 5, reelTop - 12, centre + 5, reelTop + cardH + 12, (halo << 24) | haloRgb);
		}
		g.fill(centre - 2, reelTop - 9, centre + 2, reelTop + cardH + 9, 0x70000000);
		g.fill(centre, reelTop - 8, centre + 1, reelTop + cardH + 8, POINTER);
		for (int i = 0; i < 5; i++) {
			g.fill(centre - 4 + i, reelTop - 13 + i, centre + 5 - i, reelTop - 12 + i, POINTER);
		}

		// Winner highlight while settled: the card under the pointer lifts out of the
		// strip with a rarity glow and a double outline, so your eyes land on it.
		if (settled) {
			int winnerX = (int) Math.round(centre - position * step + Reel.WINNER_INDEX * step + 2);
			float pulse = 0.6F + 0.4F * (float) Math.sin(settleLocal * 6.0);
			int rarity = winner.rarity().color;
			int glowA = (int) (90 + pulse * 70);
			g.fill(winnerX - 5, reelTop - 5, winnerX + cardW + 5, reelTop + cardH + 5,
					(glowA << 24) | (rarity & 0x00FFFFFF));
			g.outline(winnerX - 2, reelTop - 2, cardW + 4, cardH + 4, withAlpha(rarity, (int) (pulse * 255)));
			g.outline(winnerX, reelTop, cardW, cardH, rarity);
		}

		// The showcase draws its own hint, so skip this one then to avoid overlap.
		if (!showcase) {
			g.centeredText(font, "Enter: skip    Esc: close", centre, height - 22, 0xFF8A909E);
		}

		// Brief golden flash as the case hands over to the reel.
		if (spinLocal < 0.25) {
			int a = (int) ((0.25 - spinLocal) / 0.25 * 110);
			g.fill(0, 0, width, height, (a << 24) | (GOLD & 0x00FFFFFF));
		}
		// Soft rarity flash the moment the reel lands, fading over the first beat.
		if (settled && settleLocal < 0.3) {
			int a = (int) ((0.3 - settleLocal) / 0.3 * 70);
			g.fill(0, 0, width, height, (a << 24) | (winner.rarity().color & 0x00FFFFFF));
		}
	}

	private void card(GuiGraphicsExtractor g, LootEntry entry, int x, int y) {
		int color = entry.rarity().color;
		g.fill(x, y, x + cardW, y + cardH, 0xFF23262F);
		g.fillGradient(x, y + cardH / 4, x + cardW, y + cardH - 4, color & 0x00FFFFFF, (color & 0x00FFFFFF) | 0x70000000);
		g.fill(x, y + cardH - 4, x + cardW, y + cardH, color);
		icon(g, entry, x + cardW / 2, y + (int) (cardH * 0.34F), Math.max(1.5F, cardW / 30F));

		// Name on one or two lines, shrunk to fit.
		String name = entry.name();
		String first = name;
		String second = null;
		int space = name.lastIndexOf(' ');
		if (font.width(name) * 0.9F > cardW - 4 && space > 0) {
			first = name.substring(0, space);
			second = name.substring(space + 1);
		}
		int widest = Math.max(font.width(first), second == null ? 0 : font.width(second));
		float scale = widest <= 0 ? 1.0F : Math.min(1.05F, (cardW - 6F) / widest);
		int baseY = y + cardH - 20;
		scaled(g, first, x + cardW / 2, second == null ? baseY : baseY - 9, scale, 0xFFFFFFFF);
		if (second != null) {
			scaled(g, second, x + cardW / 2, baseY + 1, scale, 0xFFFFFFFF);
		}
	}

	/** Translucent trailing cards used only while the reel is moving quickly. */
	private void drawReelGhosts(GuiGraphicsExtractor g, double position, int centre, int reelTop, int visible, int middle, float blur) {
		int layers = 5;
		float maxOffset = blur * cardW * 0.9F;
		for (int layer = layers; layer >= 1; layer--) {
			float offset = maxOffset * layer / layers;
			int alpha = (int) (blur * (12 + (layers - layer) * 4));
			if (alpha <= 0) {
				continue;
			}
			g.pose().pushMatrix();
			// The reel travels left as position increases, so its trail is to the right.
			g.pose().translate((float) (centre - position * step + offset), reelTop);
			for (int i = Math.max(0, middle - visible); i <= Math.min(reel.cards.size() - 1, middle + visible); i++) {
				ghostCard(g, reel.cards.get(i), i * step + 2, 0, alpha);
			}
			g.pose().popMatrix();
		}
	}

	/** A deliberately simplified card: enough shape for a trail, without opaque icons or text. */
	private void ghostCard(GuiGraphicsExtractor g, LootEntry entry, int x, int y, int alpha) {
		int color = entry.rarity().color;
		g.fill(x, y, x + cardW, y + cardH, withAlpha(0xFF23262F, alpha));
		g.fillGradient(x, y + cardH / 4, x + cardW, y + cardH - 4,
				withAlpha(color, alpha / 3), withAlpha(color, alpha / 5));
		g.fill(x, y + cardH - 4, x + cardW, y + cardH, withAlpha(color, alpha));
		int iconSize = Math.max(2, cardW / 5);
		int iconX = x + (cardW - iconSize) / 2;
		int iconY = y + (int) (cardH * 0.25F);
		g.fill(iconX, iconY, iconX + iconSize, iconY + iconSize, withAlpha(0xFFFFFFFF, alpha / 2));
		g.fill(x + 5, y + cardH - 17, x + cardW - 5, y + cardH - 15, withAlpha(0xFFFFFFFF, alpha / 3));
	}

	// ---------------------------------------------------------------- Act 4: the showcase

	/**
	 * The CS2-style skin showcase: the winning item zooms out of its reel card, pops
	 * big with a rarity flash, then floats in a glowing halo with expanding rings and
	 * rising sparkles while the rarity, name and chance fade in underneath. Rarer
	 * drops get a bigger flash, more rings and more sparkles — the celebration scales
	 * with the prize.
	 */
	private void drawShowcase(GuiGraphicsExtractor g, float t01, double showcaseLocal) {
		boolean maxWin = isMaxWin();
		int rarity = winner.rarity().color;
		int rgb = rarity & 0x00FFFFFF;
		int ordinal = winner.rarity().ordinal();
		float rarityBoost = 0.6F + ordinal * 0.15F;
		int centre = width / 2;
		int itemCentreY = Math.max(56, height / 2 - 30);

		// The item grows straight out of the reel card it landed on: same icon size,
		// same spot, then zooms up to showcase size with a little overshoot.
		float targetPx = Math.min(168F, height * 0.32F);
		float finalScale = Math.max(4F, Math.min(10F, targetPx / 16F));
		float startScale = Math.max(1.5F, cardW / 30F);
		float startY = height / 2F - cardH / 2F - 4 + cardH * 0.34F;
		float zoom = easeOutBack(clamp01(t01 / 0.22F));
		float scale = lerp(startScale, finalScale, zoom);
		float itemPx = 16F * scale;
		// Once landed, the item floats gently instead of sitting dead still.
		float bob = (float) Math.sin(showcaseLocal * 1.9) * 3F * clamp01((t01 - 0.15F) / 0.2F);
		float itemY = lerp(startY, itemCentreY + bob, clamp01(zoom));

		g.nextStratum();
		// Dim the frozen reel behind, so the item is the only sharp thing on screen.
		int dimA = (int) (easeOutCubic(clamp01(t01 / 0.25F)) * 232);
		g.fill(0, 0, width, height, dimA << 24);
		// Rarity ambient bleeding in from the top and bottom edges: the stage tint.
		int ambient = (int) (easeOutCubic(clamp01(t01 / 0.35F)) * 60);
		if (ambient > 0) {
			g.fillGradient(0, 0, width, height / 3, (ambient << 24) | rgb, 0x00000000);
			g.fillGradient(0, height - height / 3, width, height, 0x00000000, (ambient << 24) | rgb);
		}
		if (maxWin) {
			drawGoldRain(g, showcaseLocal);
		}

		// The landing flash: rarity-tinted, strongest for the rarest drops.
		int[] flashStrength = {55, 70, 90, 110, 130, 160};
		int flashA = (int) ((1 - clamp01(t01 / 0.18F)) * flashStrength[Math.min(ordinal, flashStrength.length - 1)]);
		if (flashA > 0) {
			g.fill(0, 0, width, height, (flashA << 24) | rgb);
			g.fill(0, 0, width, height, ((flashA / 2) << 24) | 0x00FFFFFF);
		}

		float glowP = easeOutCubic(clamp01((t01 - 0.06F) / 0.30F));
		float pulse = 0.85F + 0.15F * (float) Math.sin(showcaseLocal * 2.4);

		// Radial glow, built from stacked discs so it falls off all the way to nothing.
		glowDisc(g, centre, (int) itemY, itemPx * 1.75F, rgb,
				(int) Math.min(70, glowP * pulse * 40 * rarityBoost), 9);
		glowDisc(g, centre, (int) itemY, itemPx * 0.85F, rgb,
				(int) Math.min(90, glowP * pulse * 62 * rarityBoost), 6);

		// Cross of light behind the item: the little lens-flare streak CS2 loves, tapered
		// so it fades out towards the tips instead of ending in a hard edge.
		int crossA = (int) Math.min(80, glowP * pulse * 46 * rarityBoost);
		if (crossA > 0) {
			float crossW = Math.min(itemPx * 2.6F, width * 0.66F);
			float crossH = Math.max(2F, itemPx * 0.09F);
			crossBeam(g, centre, (int) itemY, crossW, crossH, rgb, crossA, true);
			crossBeam(g, centre, (int) itemY, crossW * 0.8F, crossH, rgb, crossA, false);
		}

		// Circular shockwave rings rolling out from the item, one after another.
		int ringCount = ordinal >= Rarity.COVERT.ordinal() ? 3 : ordinal >= Rarity.RESTRICTED.ordinal() ? 2 : 1;
		for (int k = 0; k < ringCount; k++) {
			double phase = fract(showcaseLocal * 0.85 + k * (1.0 / ringCount));
			float r = lerp(itemPx * 0.70F, Math.min(itemPx * 1.55F, width * 0.34F), easeOutCubic((float) phase));
			int a = (int) ((1 - phase) * 80 * glowP * rarityBoost);
			ringOutline(g, centre, (int) itemY, r, rgb, a);
		}

		// Showcase pedestal: a glowing line under the floating item (stays put while it bobs).
		float pedY = itemCentreY + itemPx / 2 + 10;
		float pedW = itemPx * 1.8F;
		int pedA = (int) Math.min(200, glowP * 180 * rarityBoost);
		if (pedA > 0) {
			g.fill((int) (centre - pedW / 2), (int) pedY, (int) (centre + pedW / 2), (int) pedY + 2, (pedA << 24) | rgb);
			g.fill((int) (centre - pedW / 4), (int) pedY + 4, (int) (centre + pedW / 4), (int) pedY + 8, 0x60000000);
		}

		// Rising sparkles for Restricted and above; the rarest drops sparkle hardest.
		int sparkles = ordinal >= Rarity.COVERT.ordinal() ? 16 : ordinal >= Rarity.CLASSIFIED.ordinal() ? 10
				: ordinal >= Rarity.RESTRICTED.ordinal() ? 6 : 0;
		for (int i = 0; i < sparkles; i++) {
			double h1 = hash01(i * 3 + 1);
			double h2 = hash01(i * 3 + 2);
			double h3 = hash01(i * 3 + 3);
			double cycle = fract(showcaseLocal * (0.12 + h2 * 0.18) + h3);
			float x = (float) (centre + (h1 - 0.5) * itemPx * 2.0);
			float y = (float) (itemY + itemPx * 0.5 - cycle * itemPx * 1.6);
			int size = 2 + (int) (h2 * 2);
			int a = (int) (Math.sin(Math.PI * cycle) * 140 * glowP);
			if (a <= 0) {
				continue;
			}
			int sparkRgb = i % 3 == 0 ? (GOLD & 0x00FFFFFF) : i % 3 == 1 ? rgb : 0xFFFFFF;
			g.fill((int) x, (int) y, (int) x + size, (int) y + size, (a << 24) | sparkRgb);
		}

		// The item itself, floating over its halo.
		icon(g, winner, centre, (int) itemY, scale);

		// Rarity, name and chance fade in one after another, rising slightly as they land.
		// A MAX WIN gets an immediate gold title instead of the ordinary rarity label.
		float rarityFade = stageFade(t01, 0.28F);
		if (maxWin) {
			float maxFade = clamp01((float) (showcaseLocal / 0.25));
			if (maxFade > 0) {
				int y = Math.max(8, (int) (itemCentreY - itemPx / 2 - 34 - (1 - maxFade) * 8));
				scaled(g, "MAX WIN", centre, y, 2.1F, withAlpha(GOLD, (int) (maxFade * 255)));
			}
		} else if (rarityFade > 0) {
			int y = Math.max(8, (int) (itemCentreY - itemPx / 2 - 34 - (1 - rarityFade) * 8));
			scaled(g, winner.rarity().label.toUpperCase(Locale.ROOT), centre, y, 1.7F,
					withAlpha(rarity, (int) (rarityFade * 255)));
		}
		float nameFade = maxWin ? clamp01((float) (showcaseLocal / 0.35)) : stageFade(t01, 0.38F);
		int nameY = (int) (itemCentreY + itemPx / 2 + 16);
		if (nameFade > 0) {
			int y = nameY - (int) ((1 - nameFade) * 8);
			float nameScale = Math.min(2.4F, (width - 20F) / Math.max(1, font.width(winner.name())));
			scaled(g, winner.name(), centre, y, nameScale, withAlpha(0xFFFFFFFF, (int) (nameFade * 255)));
		}
		int infoY = nameY + 28;
		boolean hasChance = tier > 0 && winner.chanceAt(tier) > 0;
		if (maxWin) {
			// Give the counter its own row. Every rise is followed by a real hold;
			// the hold is when the number pops and throws off its gold burst.
			float valueFade = clamp01((float) (showcaseLocal / 0.15));
			if (valueFade > 0) {
				int valueY = Math.min(infoY, height - 58);
				CoinCounterFrame counter = coinCounterAt(showcaseLocal);
				if (counter.holdTime() >= 0) {
					drawCoinStopBurst(g, centre, valueY + 18, counter.holdTime(), counter.stopIndex());
				}
				g.centeredText(font, "ITEM VALUE (COINS)", centre, valueY,
						withAlpha(GOLD, (int) (valueFade * 255)));
				float pop = coinPop(counter.holdTime());
				float valueScale = 1.65F * pop;
				// Scale around the middle of the text rather than letting it grow downward.
				int amountY = valueY + 13 - Math.round((valueScale - 1.65F) * 4.5F);
				int amountAlpha = (int) (valueFade * 255);
				if (counter.riseProgress() >= 0) {
					drawCoinRise(g, formatCoins(counter.value()), formatCoins(counter.nextValue()),
							centre, amountY, valueScale, amountAlpha, counter.riseProgress());
				} else {
					int amountColor = counter.holdTime() >= 0 && counter.holdTime() < 0.35
							? 0xFFFFFFFF : 0xFFFFF3B0;
					scaled(g, formatCoins(counter.value()), centre, amountY, valueScale,
							withAlpha(amountColor, amountAlpha));
				}
			}
		} else {
			float chanceFade = stageFade(t01, 0.52F);
			if (hasChance && chanceFade > 0) {
				DecimalFormat format = new DecimalFormat("0.#####", DecimalFormatSymbols.getInstance(Locale.ROOT));
				g.centeredText(font, "Base drop chance: " + format.format(winner.chanceAt(tier)) + "%", centre, infoY,
						withAlpha(0xFFB8BEC9, (int) (chanceFade * 255)));
			}
		}
		if (!others.isEmpty() && !maxWin) {
			float alsoFade = stageFade(t01, 0.66F);
			if (alsoFade > 0) {
				int labelY = infoY + (hasChance ? 14 : 0);
				g.centeredText(font, "Also dropped:", centre, labelY, withAlpha(0xFF8A909E, (int) (alsoFade * 255)));
				if (alsoFade > 0.5F) {
					int shown = Math.min(others.size(), 6);
					int x = centre - shown * 20 / 2;
					for (int i = 0; i < shown; i++) {
						LootEntry other = others.get(i);
						g.fill(x + i * 20 + 1, labelY + 36, x + i * 20 + 19, labelY + 38, other.rarity().color);
						g.item(Icons.of(other), x + i * 20 + 2, labelY + 16);
					}
				}
			}
		}
		float hintFade = stageFade(t01, 0.82F);
		if (hintFade > 0) {
			g.centeredText(font, "Esc: close", centre, height - 22, withAlpha(0xFF8A909E, (int) (hintFade * 255)));
		}
	}

	/** Deterministic falling gold streaks; no particle entity or frame-state is needed. */
	private void drawGoldRain(GuiGraphicsExtractor g, double time) {
		float fade = clamp01((float) (time / 0.25));
		if (fade <= 0) {
			return;
		}
		int count = Math.max(28, Math.min(64, width / 10));
		for (int i = 0; i < count; i++) {
			double h1 = hash01(i * 11 + 101);
			double h2 = hash01(i * 11 + 102);
			double h3 = hash01(i * 11 + 103);
			double cycle = fract(time * (0.18 + h2 * 0.28) + h3);
			int x = (int) (h1 * width + Math.sin(time * 1.3 + i) * 6);
			int y = (int) (cycle * (height + 40)) - 20;
			if (x < 0 || x >= width || y < 0 || y >= height) {
				continue;
			}
			int length = 4 + (int) (h2 * 10);
			int endY = Math.min(height, y + length);
			int alpha = (int) (fade * (80 + h2 * 130));
			int rgb = i % 3 == 0 ? 0xFFFFF3B0 : i % 3 == 1 ? (GOLD & 0x00FFFFFF) : 0xFFFFE080;
			g.fill(x, y, x + 2, endY, (alpha << 24) | rgb);
			if (i % 4 == 0) {
				g.fill(x - 1, y + 2, x + 3, y + 4, ((alpha / 2) << 24) | rgb);
			}
		}
	}

	/**
	 * The value and transition state of the MAX WIN counter. During a rise, value
	 * and nextValue are the two round numbers being rolled between; during a hold,
	 * they are the same exact value.
	 */
	private record CoinCounterFrame(long value, long nextValue, int stopIndex, double holdTime, double riseProgress) {
	}

	private static CoinCounterFrame coinHold(long value, int stopIndex, double holdTime) {
		return new CoinCounterFrame(value, value, stopIndex, holdTime, -1);
	}

	private static CoinCounterFrame coinRise(long from, long to, double progress) {
		return new CoinCounterFrame(from, to, -1, -1, progress);
	}

	/**
	 * Round stops on a 5M grid. The final entry is the actual estimated value;
	 * intermediate entries are 5M, 10M, 15M, and so on. In particular, a 45M
	 * Warden Heart pauses at 10M instead of stopping at an arbitrary fraction.
	 */
	private List<Long> maxWinStops() {
		if (!isMaxWin()) {
			return List.of(winner.value());
		}
		long target = winner.value();
		List<Long> stops = new ArrayList<>();
		long value = COIN_INCREMENT;
		while (value < target) {
			stops.add(value);
			if (target - value <= COIN_INCREMENT) {
				break;
			}
			value += COIN_INCREMENT;
		}
		stops.add(target);
		return stops;
	}

	private double maxWinCounterEnd() {
		return COIN_START_SECONDS + maxWinStops().size() * COIN_CYCLE_SECONDS;
	}

	/**
	 * A rise rolls directly from one round stop to the next over
	 * {@link #COIN_RISE_SECONDS}, then the exact target remains on screen for
	 * {@link #COIN_HOLD_SECONDS}. There is no interpolated 7M or 33M readout:
	 * only the two round endpoints are visible during the roll.
	 */
	private CoinCounterFrame coinCounterAt(double time) {
		if (!isMaxWin()) {
			return coinHold(winner.value(), -1, -1);
		}
		List<Long> stops = maxWinStops();
		if (time <= COIN_START_SECONDS) {
			return coinHold(0, -1, -1);
		}
		double elapsed = time - COIN_START_SECONDS;
		int index = (int) (elapsed / COIN_CYCLE_SECONDS);
		if (index >= stops.size()) {
			return coinHold(stops.get(stops.size() - 1), -1, -1);
		}
		double local = elapsed - index * COIN_CYCLE_SECONDS;
		long target = stops.get(index);
		if (local >= COIN_RISE_SECONDS) {
			return coinHold(target, index, local - COIN_RISE_SECONDS);
		}

		long from = index == 0 ? 0L : stops.get(index - 1);
		double progress = clamp01((float) (local / COIN_RISE_SECONDS));
		return coinRise(from, target, progress);
	}

	/** Play one ascending note when a new hold begins, never once per frame. */
	private void updateCoinStopSound(double showcaseLocal) {
		if (!isMaxWin()) {
			return;
		}
		CoinCounterFrame counter = coinCounterAt(showcaseLocal);
		if (counter.stopIndex() < 0 || counter.stopIndex() == lastCoinStop) {
			return;
		}
		lastCoinStop = counter.stopIndex();
		float pitch = (float) Math.min(1.8, 0.85 + counter.stopIndex() * 0.075);
		play(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 0.62F);
	}

	/** Roll between the two round endpoints without ever showing an arbitrary value. */
	private void drawCoinRise(GuiGraphicsExtractor g, String from, String to, int cx, int y, float scale,
			int alpha, double progress) {
		float p = clamp01((float) progress);
		float eased = p * p * (3 - 2 * p);
		int offset = (int) (20 * eased);
		int fromAlpha = (int) (alpha * (1 - eased));
		int toAlpha = (int) (alpha * eased);
		if (fromAlpha > 0) {
			scaled(g, from, cx, y - offset, scale, withAlpha(0xFFFFF3B0, fromAlpha));
		}
		if (toAlpha > 0) {
			scaled(g, to, cx, y + 20 - offset, scale, withAlpha(0xFFFFFFFF, toAlpha));
		}
		int lineWidth = Math.min(120, width / 3);
		int lineY = Math.min(y + 22, height - 30);
		g.fill(cx - lineWidth / 2, lineY, cx - lineWidth / 2 + (int) (lineWidth * eased), lineY + 2,
				withAlpha(GOLD, (int) (alpha * 0.7F)));
	}

	/** A short overshoot and settle for the number at the start of each hold. */
	private static float coinPop(double holdTime) {
		if (holdTime < 0 || holdTime >= COIN_POP_SECONDS) {
			return 1;
		}
		float p = (float) (holdTime / COIN_POP_SECONDS);
		return 1 + 0.48F * (float) Math.sin(Math.PI * p) * (1 - 0.2F * p);
	}

	/** Gold rings, a soft halo and sparks make each paused value feel like a payday. */
	private void drawCoinStopBurst(GuiGraphicsExtractor g, int cx, int cy, double holdTime, int stopIndex) {
		if (holdTime < 0 || holdTime > COIN_BURST_SECONDS) {
			return;
		}
		float p = (float) Math.min(1.0, holdTime / COIN_BURST_SECONDS);
		float fade = 1 - p;
		if (fade <= 0) {
			return;
		}
		int rgb = GOLD & 0x00FFFFFF;
		glowDisc(g, cx, cy, 34 + p * 42, rgb, (int) (55 * fade), 5);
		ringOutline(g, cx, cy, 24 + p * 92, rgb, (int) (190 * fade));
		if (p > 0.12) {
			float q = (p - 0.12F) / 0.88F;
			ringOutline(g, cx, cy, 18 + q * 70, rgb, (int) (100 * (1 - q)));
		}
		for (int i = 0; i < 10; i++) {
			double h1 = hash01(i * 17 + stopIndex * 31 + 1);
			double h2 = hash01(i * 17 + stopIndex * 31 + 2);
			double h3 = hash01(i * 17 + stopIndex * 31 + 3);
			double angle = h1 * Math.PI * 2;
			double distance = 24 + p * (45 + h2 * 55);
			int x = cx + (int) (Math.cos(angle) * distance);
			int y = cy + (int) (Math.sin(angle) * distance * 0.45);
			int size = 1 + (int) (h3 * 2);
			int alpha = (int) (fade * 210);
			g.fill(x, y, x + size, y + size, (alpha << 24) | rgb);
		}
		// A restrained edge flash adds a screen-wide payday beat without washing out
		// the item or the number in the middle of the showcase.
		int edgeAlpha = (int) (35 * fade);
		if (edgeAlpha > 0) {
			g.fillGradient(0, 0, width, height / 3, (edgeAlpha << 24) | rgb, 0);
			g.fillGradient(0, height - height / 3, width, height, 0, (edgeAlpha << 24) | rgb);
		}
	}

	private static String formatCoins(long value) {
		DecimalFormat format = new DecimalFormat("#,###", DecimalFormatSymbols.getInstance(Locale.ROOT));
		return format.format(value).replace(',', ' ');
	}

	// ---------------------------------------------------------------- helpers

	/**
	 * A soft circular glow, drawn as stacked discs: the biggest disc is the faintest and
	 * every layer inward adds a little more, so the falloff is round and smooth instead of
	 * a visible box. Used for the showcase halo.
	 */
	private void glowDisc(GuiGraphicsExtractor g, int cx, int cy, float radius, int rgb, int peakAlpha, int layers) {
		if (radius < 2 || peakAlpha <= 0) {
			return;
		}
		int perLayer = Math.max(1, peakAlpha / layers);
		for (int k = layers; k >= 1; k--) {
			float r = radius * k / layers;
			int step = Math.max(2, Math.round(r / 40F));
			for (int y = (int) (cy - r); y < cy + r; y += step) {
				double dy = (y + step * 0.5 - cy) / r;
				double chord = 1 - dy * dy;
				if (chord <= 0) {
					continue;
				}
				int half = (int) (r * Math.sqrt(chord));
				g.fill(cx - half, y, cx + half, y + step, (perLayer << 24) | rgb);
			}
		}
	}

	/** One tapered beam of light (half of the showcase cross), fading out towards both tips. */
	private void crossBeam(GuiGraphicsExtractor g, int cx, int cy, float length, float thickness, int rgb, int alpha, boolean horizontal) {
		int segments = 8;
		for (int i = 0; i < segments; i++) {
			float inner = length * 0.5F * i / segments;
			float outer = length * 0.5F * (i + 1) / segments;
			float fade = 1 - (i + 1F) / segments;
			int a = Math.round(alpha * fade * fade);
			if (a <= 0) {
				continue;
			}
			int argb = (a << 24) | rgb;
			int half = Math.max(1, (int) (thickness * 0.5F));
			if (horizontal) {
				g.fill(cx + (int) inner, cy - half, cx + (int) outer, cy + half, argb);
				g.fill(cx - (int) outer, cy - half, cx - (int) inner, cy + half, argb);
			} else {
				g.fill(cx - half, cy + (int) inner, cx + half, cy + (int) outer, argb);
				g.fill(cx - half, cy - (int) outer, cx + half, cy - (int) inner, argb);
			}
		}
	}

	/** A circular shockwave ring: only the rim, drawn as short row segments so it is round. */
	private void ringOutline(GuiGraphicsExtractor g, int cx, int cy, float radius, int rgb, int alpha) {
		if (radius < 2 || alpha <= 0) {
			return;
		}
		int step = Math.max(2, Math.round(radius / 60F));
		int thick = Math.max(1, Math.round(radius / 45F));
		for (int y = (int) (cy - radius); y < cy + radius; y += step) {
			double dy = (y + step * 0.5 - cy) / radius;
			double chord = 1 - dy * dy;
			if (chord <= 0) {
				continue;
			}
			int half = (int) (radius * Math.sqrt(chord));
			g.fill(cx - half, y, cx - half + thick, y + step, (alpha << 24) | rgb);
			g.fill(cx + half - thick, y, cx + half, y + step, (alpha << 24) | rgb);
		}
	}

	private void icon(GuiGraphicsExtractor g, LootEntry entry, int centreX, int centreY, float scale) {
		iconStack(g, Icons.of(entry), centreX, centreY, scale);
	}

	private void iconStack(GuiGraphicsExtractor g, ItemStack stack, int centreX, int centreY, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(centreX, centreY);
		g.pose().scale(scale, scale);
		g.item(stack, -8, -8);
		g.pose().popMatrix();
	}

	private void scaled(GuiGraphicsExtractor g, String text, int centreX, int y, float scale, int color) {
		g.pose().pushMatrix();
		g.pose().translate(centreX, y);
		g.pose().scale(scale, scale);
		g.centeredText(font, text, 0, 0, color);
		g.pose().popMatrix();
	}

	private static float clamp01(float v) {
		return Math.max(0F, Math.min(1F, v));
	}

	private static float easeOutCubic(float t) {
		float u = 1 - t;
		return 1 - u * u * u;
	}

	private static float easeOutBack(float t) {
		float c = 1.70158F;
		float u = t - 1;
		return 1 + (c + 1) * u * u * u + c * u * u;
	}

	/** Fade for one showcase stage: starts at {@code start}, fully in 15% of the showcase later. */
	private static float stageFade(float t01, float start) {
		return easeOutCubic(clamp01((t01 - start) / 0.15F));
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static double fract(double v) {
		return v - Math.floor(v);
	}

	/** Deterministic 0..1 hash for sparkle placement, so particles do not jump around. */
	private static double hash01(int seed) {
		double h = Math.sin(seed * 12.9898) * 43758.5453;
		return h - Math.floor(h);
	}

	private static int withAlpha(int argb, int alpha) {
		int a = Math.max(0, Math.min(255, alpha));
		return (a << 24) | (argb & 0x00FFFFFF);
	}
}
