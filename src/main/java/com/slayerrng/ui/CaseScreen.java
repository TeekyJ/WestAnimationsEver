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
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The CS2-style case opening. Three acts, all fullscreen over the vanilla blurred
 * background (like CS2: the world behind is blurred, the animation is sharp):
 * <ol>
 *   <li><b>Case</b> — a Revenant case with a zombie face sits closed, shakes with
 *       anticipation, then the lid lifts with a golden glow. Your loot is still hidden.</li>
 *   <li><b>Spin</b> — the odds-true reel races across the whole screen.</li>
 *   <li><b>Reveal</b> — the winning item pops in big over a glowing dim.</li>
 * </ol>
 * It is a real Screen, so you cannot walk or look around while it is up.
 */
public final class CaseScreen extends Screen {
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
	private double lastTickAt = -1;
	private boolean revealed;
	private boolean lidSoundPlayed;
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

	/** When the reel stops (start of the reveal). */
	private double spinEnd() {
		return config.caseOpenSeconds + config.spinSeconds;
	}

	private String bossLabel() {
		int t = Math.max(0, Math.min(5, tier));
		return tier == 5 ? "ATONED HORROR V" : "REVENANT HORROR" + ROMAN[t];
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		if (elapsed() >= spinEnd() + config.revealSeconds) {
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
		// Enter opens the case instantly, then skips the spin. Esc closes.
		// Mouse clicks are ignored on purpose, because you are usually still
		// clicking when the boss dies.
		if (event.key() == 257 || event.key() == 335) {
			double now = elapsed();
			if (now < caseEnd()) {
				skipped += caseEnd() - now;
			} else if (now < spinEnd()) {
				skipped += spinEnd() - now;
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

		// Act 2: the reel.
		double spinLocal = time - caseEnd();
		double progress = Math.max(0, Math.min(1, spinLocal / config.spinSeconds));
		drawSpin(g, progress, spinLocal);

		int middle = (int) Math.floor(reel.position(progress));
		if (middle != lastCard) {
			if (lastCard >= 0 && time < spinEnd()) {
				tickSound(progress, time);
			}
			lastCard = middle;
		}

		// Act 3: the reveal.
		if (time >= spinEnd()) {
			reveal(true);
			drawResult(g, (float) Math.min(1, (time - spinEnd()) / 0.35));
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

	private void drawSpin(GuiGraphicsExtractor g, double progress, double spinLocal) {
		cardW = Math.max(58, Math.min(118, width / 13));
		cardH = (int) (cardW * 1.06F);
		step = cardW + 4;

		double position = reel.position(progress);
		int centre = width / 2;
		int reelTop = height / 2 - cardH / 2 - 4;
		int margin = Math.max(4, width / 22);
		int reelLeft = margin;
		int reelRight = width - margin;

		// Title sits high, like CS2, leaving the strip room to breathe.
		int titleY = Math.max(12, reelTop - 62);
		scaled(g, bossLabel() + " CASE", centre, titleY, 2.2F, 0xFFFFFFFF);
		g.centeredText(font, "Rolling your loot...", centre, reelTop - 30, 0xFF9AA1AF);

		// Strip backdrop with gold hairlines.
		g.fill(reelLeft, reelTop - 4, reelRight, reelTop + cardH + 4, 0xB30B0D12);
		g.fill(reelLeft, reelTop - 4, reelRight, reelTop - 2, 0x99FFD700);
		g.fill(reelLeft, reelTop + cardH + 2, reelRight, reelTop + cardH + 4, 0x99FFD700);

		g.enableScissor(reelLeft, reelTop, reelRight, reelTop + cardH);
		g.pose().pushMatrix();
		// Sub-pixel translation keeps the slow final crawl smooth.
		g.pose().translate((float) (centre - position * step), reelTop);
		int visible = (reelRight - reelLeft) / step / 2 + 2;
		int middle = (int) Math.floor(position);
		for (int i = Math.max(0, middle - visible); i <= Math.min(reel.cards.size() - 1, middle + visible); i++) {
			card(g, reel.cards.get(i), i * step + 2, 0);
		}
		g.pose().popMatrix();

		// Fade the edges of the strip into the blur.
		g.nextStratum();
		int fade = Math.min(72, (reelRight - reelLeft) / 6);
		for (int x = 0; x < fade; x += 4) {
			int color = (int) (200 * (1 - (float) x / fade)) << 24;
			g.fill(reelLeft + x, reelTop, reelLeft + x + 4, reelTop + cardH, color);
			g.fill(reelRight - x - 4, reelTop, reelRight - x, reelTop + cardH, color);
		}
		g.disableScissor();

		// Centre pointer.
		g.nextStratum();
		g.fill(centre - 1, reelTop - 9, centre + 1, reelTop + cardH + 9, GOLD);
		for (int i = 0; i < 5; i++) {
			g.fill(centre - 4 + i, reelTop - 12 + i, centre + 5 - i, reelTop - 11 + i, GOLD);
			g.fill(centre - 4 + i, reelTop + cardH + 11 - i, centre + 5 - i, reelTop + cardH + 12 - i, GOLD);
		}

		g.centeredText(font, "Enter: skip    Esc: close", centre, height - 22, 0xFF8A909E);

		// Brief golden flash as the case hands over to the reel.
		if (spinLocal < 0.25) {
			int a = (int) ((0.25 - spinLocal) / 0.25 * 110);
			g.fill(0, 0, width, height, (a << 24) | (GOLD & 0x00FFFFFF));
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

	// ---------------------------------------------------------------- Act 3: the reveal

	private void drawResult(GuiGraphicsExtractor g, float t) {
		float ease = easeOutBack(clamp01(t));
		int color = winner.rarity().color;
		int rgb = color & 0x00FFFFFF;
		int centre = width / 2;
		int w = Math.min(width - 24, 360);
		int h = 240;
		int top = (height - h) / 2;

		g.nextStratum();
		g.fill(0, 0, width, height, (int) (clamp01(t) * 175) << 24);

		g.pose().pushMatrix();
		float grow = 0.78F + 0.22F * ease;
		g.pose().translate(centre, height / 2F);
		g.pose().scale(grow, grow);
		g.pose().translate(-centre, -height / 2F);

		g.fill(centre - w / 2, top, centre + w / 2, top + h, 0xFF14161C);
		g.fillGradient(centre - w / 2, top, centre + w / 2, top + h, rgb, rgb | 0x66000000);
		g.outline(centre - w / 2, top, w, h, color);
		g.fill(centre - w / 2, top + h - 4, centre + w / 2, top + h, color);

		scaled(g, winner.rarity().label.toUpperCase(Locale.ROOT), centre, top + 12, 1.1F, color);
		icon(g, winner, centre, top + 66, 6.0F);
		scaled(g, winner.name(), centre, top + 122, Math.min(2.1F, (w - 14F) / font.width(winner.name())), 0xFFFFFFFF);

		if (tier > 0 && winner.chanceAt(tier) > 0) {
			DecimalFormat format = new DecimalFormat("0.#####", DecimalFormatSymbols.getInstance(Locale.ROOT));
			g.centeredText(font, "Base drop chance: " + format.format(winner.chanceAt(tier)) + "%", centre, top + 150, 0xFFB8BEC9);
		}
		if (!others.isEmpty()) {
			g.centeredText(font, "Also dropped:", centre, top + 166, 0xFF8A909E);
			int shown = Math.min(others.size(), 6);
			int x = centre - shown * 20 / 2;
			for (int i = 0; i < shown; i++) {
				LootEntry other = others.get(i);
				g.fill(x + i * 20 + 1, top + 202, x + i * 20 + 19, top + 204, other.rarity().color);
				g.item(Icons.of(other), x + i * 20 + 2, top + 182);
			}
		}
		g.pose().popMatrix();
	}

	// ---------------------------------------------------------------- helpers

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

	private static int withAlpha(int argb, int alpha) {
		int a = Math.max(0, Math.min(255, alpha));
		return (a << 24) | (argb & 0x00FFFFFF);
	}
}
