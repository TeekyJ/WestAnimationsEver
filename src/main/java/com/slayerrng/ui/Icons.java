package com.slayerrng.ui;

import com.slayerrng.SlayerRngClient;
import com.slayerrng.loot.LootEntry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Bundled, original 16×16 pixel-art renditions of the SkyBlock drops.
 *
 * <p>The PNGs are loaded once and drawn as rectangles in the GUI. This keeps the
 * artwork crisp at every showcase scale and avoids depending on a server-provided
 * resource pack. Vanilla stacks remain only as a fallback if an asset is missing.</p>
 */
final class Icons {
	private static final int SIZE = 16;
	private static final Map<String, LoadedIcon> CACHE = new HashMap<>();

	private Icons() {
	}

	static void draw(GuiGraphicsExtractor g, LootEntry entry, int centreX, int centreY, float scale) {
		draw(g, entry.id(), centreX, centreY, scale);
	}

	static void drawZombieHead(GuiGraphicsExtractor g, int centreX, int centreY, float scale) {
		draw(g, "zombie_head", centreX, centreY, scale);
	}

	private static void draw(GuiGraphicsExtractor g, String id, int centreX, int centreY, float scale) {
		LoadedIcon icon = CACHE.computeIfAbsent(id, Icons::load);
		g.pose().pushMatrix();
		g.pose().translate(centreX, centreY);
		g.pose().scale(scale, scale);
		if (icon.pixels() == null) {
			g.item(icon.fallback(), -8, -8);
		} else {
			drawPixels(g, icon.pixels());
		}
		g.pose().popMatrix();
	}

	/** Draw horizontal runs instead of issuing 256 separate fills for every icon. */
	private static void drawPixels(GuiGraphicsExtractor g, int[] pixels) {
		for (int y = 0; y < SIZE; y++) {
			int x = 0;
			while (x < SIZE) {
				int color = pixels[y * SIZE + x];
				int end = x + 1;
				while (end < SIZE && pixels[y * SIZE + end] == color) {
					end++;
				}
				if ((color >>> 24) != 0) {
					g.fill(x - 8, y - 8, end - 8, y - 7, color);
				}
				x = end;
			}
		}
	}

	private static LoadedIcon load(String id) {
		ItemStack fallback = fallback(id);
		String path = "/assets/slayerrng/textures/item/" + id + ".png";
		try (InputStream in = Icons.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IOException("Missing texture resource " + path);
			}
			BufferedImage image = ImageIO.read(in);
			if (image == null || image.getWidth() != SIZE || image.getHeight() != SIZE) {
				throw new IOException("Expected a 16×16 texture at " + path);
			}
			int[] pixels = new int[SIZE * SIZE];
			for (int y = 0; y < SIZE; y++) {
				for (int x = 0; x < SIZE; x++) {
					pixels[y * SIZE + x] = image.getRGB(x, y);
				}
			}
			return new LoadedIcon(pixels, fallback);
		} catch (IOException | RuntimeException e) {
			SlayerRngClient.LOGGER.warn("Could not load custom item texture {}", id, e);
			return new LoadedIcon(null, fallback);
		}
	}

	private record LoadedIcon(int[] pixels, ItemStack fallback) {
	}

	/** Last-resort icons; normal gameplay uses the bundled PNGs above. */
	private static ItemStack fallback(String id) {
		return switch (id) {
			case "revenant_flesh" -> stack(Items.ROTTEN_FLESH, false);
			case "foul_flesh" -> stack(Items.COAL, false);
			case "revenant_viscera" -> stack(Items.ROTTEN_FLESH, true);
			case "undead_catalyst" -> stack(Items.FERMENTED_SPIDER_EYE, false);
			case "revenant_catalyst" -> stack(Items.MAGMA_CREAM, true);
			case "revenant_shard" -> stack(Items.PRISMARINE_SHARD, false);
			case "pestilence_rune" -> stack(Items.GREEN_DYE, false);
			case "smite_vi" -> stack(Items.ENCHANTED_BOOK, false);
			case "beheaded_horror" -> stack(Items.ZOMBIE_HEAD, false);
			case "paragon_shard" -> stack(Items.ECHO_SHARD, true);
			case "snake_rune" -> stack(Items.SLIME_BALL, true);
			case "festering_maggot" -> stack(Items.PHANTOM_MEMBRANE, true);
			case "scythe_blade" -> stack(Items.DIAMOND_HOE, true);
			case "shredded_sinew" -> stack(Items.STRING, true);
			case "severed_hand" -> stack(Items.BONE, true);
			case "warden_heart" -> stack(Items.HEART_OF_THE_SEA, true);
			case "matcha_dye" -> stack(Items.LIME_DYE, true);
			case "zombie_head" -> stack(Items.ZOMBIE_HEAD, true);
			default -> stack(Items.NETHER_STAR, false);
		};
	}

	private static ItemStack stack(Item item, boolean glint) {
		ItemStack stack = new ItemStack(item);
		if (glint) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		return stack;
	}
}
