package com.slayerrng.loot;

/** Counter-Strike style rarity tiers. Colours are ARGB. */
public enum Rarity {
	CONSUMER("Token Drop", 0xFFB0C3D9),
	MIL_SPEC("Mil-Spec", 0xFF4B69FF),
	RESTRICTED("Restricted", 0xFF8847FF),
	CLASSIFIED("Classified", 0xFFD32CE6),
	COVERT("Covert", 0xFFEB4B4B),
	GOLD("RNGesus", 0xFFFFD700);

	public final String label;
	public final int color;

	Rarity(String label, int color) {
		this.label = label;
		this.color = color;
	}
}
