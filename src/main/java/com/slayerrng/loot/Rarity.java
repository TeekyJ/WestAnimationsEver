package com.slayerrng.loot;

/** Counter-Strike style rarity tiers. Colours are ARGB. */
public enum Rarity {
	CONSUMER("Token Drop", 0xFFB0C3D9, 30),
	MIL_SPEC("Mil-Spec", 0xFF4B69FF, 30),
	RESTRICTED("Restricted", 0xFF8847FF, 20),
	CLASSIFIED("Classified", 0xFFD32CE6, 11),
	COVERT("Covert", 0xFFEB4B4B, 6),
	GOLD("RNGesus", 0xFFFFD700, 3);

	public final String label;
	public final int color;
	/** How often this tier shows up as filler on the reel. Cosmetic only: it never affects your loot. */
	public final int reelWeight;

	Rarity(String label, int color, int reelWeight) {
		this.label = label;
		this.color = color;
		this.reelWeight = reelWeight;
	}
}
