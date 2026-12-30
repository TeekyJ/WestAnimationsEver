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
sits before it opens, `spinSeconds` = reel length, default 10s, `settleSeconds` = how long the
stopped reel sits on the winner before the showcase, `revealSeconds` = base showcase duration
(the showcase extends it for the continuous coin count), `maxWinThreshold` = coin value above which the MAX WIN gold/ingot celebration plays (default 10,000,000; the coin counter is shown for every item),
and `closeOnLowHealth`, which closes the popup if you take damage below 40% health). Restart the
game after editing. Note: an existing config file keeps its saved values —
edit them there (e.g. `spinSeconds=10.0`) to get the longer spin and the settle beat.

## How it behaves
- The case, reel and result play over an **opaque near-black stage**. The blurred gameplay
  background is not rendered, so dropped items on the ground cannot reveal themselves during
  the animation.
- When a boss dies you first see the **Revenant case** — a steel case with a zombie face
  stamped on it. It trembles, the lid lifts with a golden glow and a chest creak, and only
  then does the reel start. Your loot stays hidden until the reel stops.
- The result is always your real drop, taken from the chat message. With several drops, the
  rarest is the case result and the rest appear as icons under it. With none, it lands on Revenant Flesh.
- The other cards on the reel are sampled with each item's **real drop chance** at that tier,
  so a 1% item appears about as often as a 1% item should, and commons dominate like they do
  in the actual drop table. (Revenant Flesh is a guaranteed drop, so it fills most of the reel.)
- The reel launches like CS2 — a fast blur, then a long, incremental deceleration over the
  final stretch, creeping into the stop and gliding to a dead stop, dead-centre on the winner
  (never at the edge of the card). The tick sounds space out, deepen and get louder
  as it slows. Large cards and a wide stride keep only a handful of items visible at once.
  The spin is drawn out on purpose (10s by default) because it will only play rarely, not on every kill.
- When the reel lands, a deep vanilla **bass-drum beat drop** plays. Rewards valued **strictly below
  10,000,000 coins** also get a comedic slime-squish fart-like sound. Only vanilla sound effects are
  used; no copyrighted music is bundled.
- After it stops, the reel **stays put for a beat** (`settleSeconds`, 1.5s by default): the
  pointer breathes, a rarity-coloured halo pulses behind it and the winning card lifts out of
  the strip in its rarity colour. Nothing is named yet on purpose — the showcase does the reveal.
- Then the CS2-style **showcase**: the item zooms out of its card with a rarity-tinted flash,
  floats over a glowing halo with crisp light beams, a pedestal line and rising sparkles.
  The winning item's name and coin value are the only text; the surrounding titles, rarity and
  chance labels, and control hints are removed. Item names remain on the reel cards, and any
  additional drops appear as icons only. There are no expanding circle effects. Rarer drops get
  a bigger flash and more sparkles.
- **Every item** gets a continuous coin counter and a pop at its exact final price. Drops worth
  **more than 10,000,000 coins** additionally get the **MAX WIN** falling-gold celebration. The
  value starts at **0** and follows these linear ranges:
  - **0–1,000:** 1.5 seconds; **1,000–10,000:** 1.5 seconds; **10,000–100,000:** 1.5 seconds;
    **100,000–1M:** 1.5 seconds.
  - **1M–10M:** 2.5 seconds; **10M–100M:** 18 seconds (**5M coins/second**). Above 100M,
    counting continues at **5M coins/second**. In particular, 10M→49M takes about 7.8 seconds
    instead of rushing to the final value. If the item ends partway through a range, the counter
    stops at its exact value.
  - The gold amount gets an explosive pop, shake, angular gold shards and a layered challenge
    fanfare at **1M, 5M, 20M, 50M, 100M, 150M and 200M**, then at **every 100M after 200M**.
    The exact final item price gets that pop too, even when it is not one of those milestones.
    The amount rocks back and forth by about one degree with a very small idle shake, while the
    pop and shard burst ease over roughly **1.8** and **2.4 seconds**. The numeric count keeps
    its existing speed and keeps rising without stops. The amount is larger and gold, grows
    gradually within a bounded size, and has **no progress bar**. For an item worth **strictly more than
    50,000,000 coins**, full-screen gold-ingot rain starts when the displayed amount reaches
    **25,000,000**. The showcase stays open for the whole count and final celebration.
- Item coin amounts come from the public, keyless [SkyCofl NEU price feed](https://sky.coflnet.com/api/prices/neu).
  Its flat market snapshot supplies one value per item, not player-specific sell/buy quotes.
  The feed is fetched asynchronously, cached in `config/slayerrng-prices.json`, and refreshed
  periodically. If it is unavailable, the editable fallback estimates in `RevenantLoot.java`
  keep the showcase working offline. Runes, books and shards use their NEU market keys.
- If a menu or the chat box is open, the case waits up to 10 seconds for you to close it.
- Item icons are original 16×16 pixel-art textures bundled with the mod, drawn to resemble the
  SkyBlock drops. Vanilla items are used only if a texture is missing.

## Changing it
- Drops, chances, colours and offline fallback coin values: `src/main/java/com/slayerrng/loot/RevenantLoot.java`
- Live item-price keys, API caching and fallbacks: `src/main/java/com/slayerrng/loot/ItemValueApi.java`
- Chat message patterns: `src/main/java/com/slayerrng/detect/ChatParser.java`
- The case artwork and layout: `src/main/java/com/slayerrng/ui/CaseScreen.java`

This is a cosmetic, client-side mod that sends no input to the server. Hypixel allows no mod
officially, so use any mod at your own risk.
