# Slayer RNG (Fabric, Minecraft 26.2)

A CS2-style case opening that pops up when you kill a Revenant Horror on Hypixel SkyBlock.

## Build the jar
Needs an internet connection. You do not need to install Java or Gradle yourself.

- **Windows:** double-click `build-windows.bat`
- **macOS / Linux:** run `bash build.sh`

The jar appears in `build/libs/slayer-rng-1.0.0.jar`.

## Install
Put these in your `.minecraft/mods` folder:
1. `slayer-rng-1.0.0.jar`
2. **Fabric API** for 26.2 (from Modrinth or CurseForge)

Fabric Loader 0.19.5 or newer.

## Using it
It triggers on its own when your Zombie Slayer quest completes, any tier.
Keep the scoreboard visible so the mod can read the boss tier.

| Command | What it does |
| --- | --- |
| `/slayerrng test` | Preview a tier V case with a random result |
| `/slayerrng test 4 scythe blade` | Preview a specific tier and item |
| `/slayerrng toggle` | Turn the popup on/off |
| `/slayerrng spoilers` | Hide drop messages until the reveal (default on) |
| `/slayerrng sounds` | Sounds on/off |
| `/slayerrng status` | Shows whether your Revenant quest is detected |

While the case is up: **Enter** opens the case instantly / skips the spin, **Esc** closes.
Mouse clicks are ignored.

Settings are in `config/slayerrng.properties` (`caseOpenSeconds` = how long the closed case
sits before it opens, `spinSeconds` = reel length, default 8s, `revealSeconds`, and
`closeOnLowHealth`, which closes the popup if you take damage below 40% health). Restart
the game after editing. Note: an existing config file keeps its saved `spinSeconds` —
edit it there (e.g. `spinSeconds=8.0`) to get the new longer spin.

## How it behaves
- Like CS2, the whole screen is the animation: the world behind it is blurred (the vanilla
  menu blur), and only the case / reel / result are sharp. There is no dark box anymore.
- When a boss dies you first see the **Revenant case** — a steel case with a zombie face
  stamped on it. It trembles, the lid lifts with a golden glow and a chest creak, and only
  then does the reel start. Your loot stays hidden until the reel stops.
- The result is always your real drop, taken from the chat message. With several drops, the
  rarest is the case result and the rest are listed under it. With none, it lands on Revenant Flesh.
- The other cards on the reel are sampled with each item's **real drop chance** at that tier,
  so a 1% item appears about as often as a 1% item should, and commons dominate like they do
  in the actual drop table. (Revenant Flesh is a guaranteed drop, so it fills most of the reel.)
- The reel launches like CS2 — a fast blur, then a long deceleration, then a slow crawl over
  the last few cards before it settles dead-centre on the winner (never at the edge of the
  card). The tick sounds space out, deepen and get louder as it slows. The spin is drawn out
  on purpose (8s by default) because it will only play rarely, not on every kill.
- If a menu or the chat box is open, the case waits up to 10 seconds for you to close it.
- Item icons are vanilla stand-ins, not the SkyBlock textures.

## Changing it
- Drops, chances and colours: `src/main/java/com/slayerrng/loot/RevenantLoot.java`
- Chat message patterns: `src/main/java/com/slayerrng/detect/ChatParser.java`
- The case artwork and layout: `src/main/java/com/slayerrng/ui/CaseScreen.java`

This is a cosmetic, client-side mod that sends no input to the server. Hypixel allows no mod
officially, so use any mod at your own risk.
