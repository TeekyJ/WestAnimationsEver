package com.slayerrng.loot;

/** SkyBlock item rarities. Colours are ARGB and follow SkyBlock's chat colours. */
public enum Rarity {
	COMMON("Common", 0xFFFFFFFF),
	UNCOMMON("Uncommon", 0xFF55FF55),
	RARE("Rare", 0xFF5555FF),
	EPIC("Epic", 0xFFAA00AA),
	LEGENDARY("Legendary", 0xFFFFAA00),
	MYTHIC("Mythic", 0xFFFF55FF),
	DIVINE("Divine", 0xFF55FFFF);

	public final String label;
	public final int color;

	Rarity(String label, int color) {
		this.label = label;
		this.color = color;
	}
}
