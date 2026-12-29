package com.slayerrng.ui;

import com.slayerrng.loot.LootEntry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/** Vanilla items standing in for each SkyBlock drop. */
final class Icons {
	private static final Map<String, ItemStack> CACHE = new HashMap<>();

	private Icons() {
	}

	static ItemStack of(LootEntry entry) {
		return CACHE.computeIfAbsent(entry.id(), Icons::create);
	}

	private static ItemStack create(String id) {
		return switch (id) {
			case "revenant_flesh" -> stack(Items.ROTTEN_FLESH, false);
			case "foul_flesh" -> stack(Items.COAL, false);
			case "revenant_viscera" -> stack(Items.ROTTEN_FLESH, true);
			case "undead_catalyst" -> stack(Items.FERMENTED_SPIDER_EYE, false);
			case "revenant_catalyst" -> stack(Items.MAGMA_CREAM, true);
			case "revenant_shard" -> stack(Items.PRISMARINE_SHARD, false);
			case "pestilence_rune" -> stack(Items.DYE.green(), false);
			case "smite_vi" -> stack(Items.ENCHANTED_BOOK, false);
			case "beheaded_horror" -> stack(Items.ZOMBIE_HEAD, false);
			case "paragon_shard" -> stack(Items.ECHO_SHARD, true);
			case "snake_rune" -> stack(Items.SLIME_BALL, true);
			case "festering_maggot" -> stack(Items.PHANTOM_MEMBRANE, true);
			case "scythe_blade" -> stack(Items.DIAMOND_HOE, true);
			case "shredded_sinew" -> stack(Items.STRING, true);
			case "severed_hand" -> stack(Items.BONE, true);
			case "warden_heart" -> stack(Items.HEART_OF_THE_SEA, true);
			case "matcha_dye" -> stack(Items.DYE.lime(), true);
			default -> stack(Items.NETHER_STAR, false);
		};
	}

	/** The zombie face stamped on the Revenant case lid/body. */
	static ItemStack zombieHead() {
		return stack(Items.ZOMBIE_HEAD, true);
	}

	private static ItemStack stack(Item item, boolean glint) {
		ItemStack stack = new ItemStack(item);
		if (glint) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		return stack;
	}
}
