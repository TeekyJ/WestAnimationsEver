package com.slayerrng.detect;

import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.List;

/** Reads the text lines of the scoreboard on the right side of the screen. */
public final class Sidebar {
	private Sidebar() {
	}

	public static List<String> lines(Minecraft mc) {
		List<String> lines = new ArrayList<>();
		if (mc.level == null) {
			return lines;
		}
		Scoreboard board = mc.level.getScoreboard();
		Objective objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) {
			return lines;
		}
		for (PlayerScoreEntry entry : board.listPlayerScores(objective)) {
			PlayerTeam team = board.getPlayersTeam(entry.owner());
			// Hypixel puts the real text in the team prefix and suffix; the owner name is filler.
			String text = team != null
					? team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString()
					: entry.ownerName().getString();
			lines.add(ChatParser.strip(text));
		}
		return lines;
	}
}
