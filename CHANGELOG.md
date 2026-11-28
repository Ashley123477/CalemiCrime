# Changelog
Minecraft 1.21.1, NeoForge 21.1.262 or later, Java 21. Changes for the 1.21.1 port, newest first; see `changelog.txt` for the original 1.18 history.

## 2.0.81
- `/plots`: Bank rentals no longer appear in the unfiltered rental tabs, searches, pagination or overview totals. They are available through By type by selecting Bank; clearing the filter returns to the normal lists.
- `/crime team rename` can no longer give a team a name that is already in use (this previously broke team loading on the next restart).
- Plot previews no longer show the inside of a neighbouring rented plot that the viewer is not allowed to preview.
- Loot box rewards now go straight into the inventory; any overflow drops locked to the player who opened the box.
- Added block drops for the drying rack, meth sheets, road lines, psilocybin mushroom and coca; immature wheat drops a seed again.
- Cannabis no longer stalls under grass, ferns or snow; the guide book now scrolls with the mouse wheel; `/crime unstuck` is stricter about exits that would pass through ceilings or walls.

## 2.0.80
- Plot previews: restored the eight blocks of lower building context and roof context, and fill natural underground air pockets with the surrounding terrain in the preview only. Basements and rental interiors stay open. No world blocks are changed.

## 2.0.79
- Plot previews: limited the lower building context to a single base layer (reverted in 2.0.80).

## 2.0.78
- Plot previews now show the complete rental volume with 16 blocks of surrounding context; large plots are no longer cropped. Scenes over 256 blocks per axis return a clear error instead of being cut off.
- FramedBlocks finishes (camo on both sides of double blocks, glow and reinforcement flags, adjustable shapes) are shown in previews when FramedBlocks is installed. Inventories, owners and sign text are never sent.
- Mouse controls: scroll to zoom toward the cursor, horizontal scroll or middle/right drag to pan.
- Large previews are sent in compressed parts. Client and server must both run this version.

## 2.0.77
- New plot building previews: click a plot in `/plots` to see a textured 3D snapshot with its rental volume, rotate/zoom/pan, a height-adjustable cutaway and a full-building view.
- "Show in world" outlines the real plot for two minutes (green for available, amber otherwise); Shift + Escape clears it.
- Previews only read saved or loaded chunk data and never load or generate chunks. Requests are rate limited.

## 2.0.76
- Corpse contents (main inventory, armour, offhand and extra mod slots) now drop when a corpse expires instead of vanishing. Slots another mod rejects are kept for retry.
- Expired corpses in unloaded chunks release their items once the chunk loads, without forcing chunks to load.

## 2.0.75
- The seed Shift tooltip and `/cannabis inspect` now say that adjacent plants can pair while flowering or ready to harvest, with roots at the same height.

## 2.0.74
- Cannabis plants can pair once each is flowering or ready to harvest. A ready plant can wait for a slower neighbour until it is harvested.
- Discovery chances and outcomes are unchanged; the Field Guide text is updated.

## 2.0.73
- Corpses now age in real time: skeleton after 15 real minutes, removal after 60 real minutes from the time of death, including time in unloaded chunks and while the server is offline. This replaces Corpse's loaded-tick despawn timer.

## 2.0.72
- New statistic "Successful cannabis breedings" (`calemicrime:cannabis_successful_breedings`) for FTB Quests Stat tasks. It counts each successful named-strain discovery once per grower and is kept across restarts.

## 2.0.71
- Cannabis fixes: shearing an unavailable ready parent keeps its committed offspring; long or namespaced legacy hybrid stock keeps its identity; harvests no longer lose items if reward preparation fails.
- Cannabis prices no longer apply to stock whose strain has been removed from the catalogue.
- Plants with a zero-THC baseline now grade correctly, and unfinished recovery seeds with invalid timers safely restart.

## 2.0.70
- New Admin Cannabis Field Guide: `/cannabis give_admin_guide` (operators only, permission level 2). It lists every strain with reference stats and breeding routes and does not change anyone's personal discoveries.

## 2.0.69
- Completed breeding pairs keep their result and route even if the strain catalogue changes; routes reappear when the entries return.
- Damaged saved genomes are repaired from the plant's recorded strain instead of being discarded.
- Very long breeding histories are supported without silent truncation, and a cross that would exceed the limit is refused.

## 2.0.68
- Discovery history is no longer lost when the catalogue changes, and bookmarks or comparisons for unavailable strains can be removed.
- Radiation projectors reject malformed saved data and render safely at extreme settings.
- Taniun washing consumes the correct hand and re-checks the lava source at completion; a vanished source gives no output and uses no seed.

## 2.0.67
- Coca: `cocaPlantRequireBonemeal=true` now stops natural growth (bonemeal still works); the default grows naturally. Extreme growth settings are safe.
- Loot box previews keep cape patterns, custom names and components; an oversized preview leaves the box unused.
- Commercial cannabis item colours follow the strain, including hybrids.
- Drug timers can no longer overflow to negative values from extreme settings (capped at 1,073,741,823 ticks).
- `/plots` By type pages through all types, so none are unreachable.

## 2.0.66
- Interrupted loot boxes now still award their reward, which is also settled automatically after about 10 seconds, on logout and on shutdown. Rewards cannot be duplicated.
- Zero-strength radiation no longer deals damage, applies effects or plays Geiger sounds.
- `Drugs.Mushroom.mushroomGrowTime` now actually controls psilocybin mushroom spread (default 1 in 150).
- Fixed an FTB Quests login-ordering error for new players.

## 2.0.65
- `/crime unstuck` is stricter about destinations: at least eight solid blocks beneath the exit, a clear path to the exit, and no crossing of fences, walls, gates, bars or glass panes. Recovery onto the rim of a deep hole still works. Unloaded chunks are never loaded.

## 2.0.64
- `/crime unstuck` rework: a 30-second stationary countdown, then recovery to the nearest safe open-sky surface within 16 blocks and at most 4 blocks vertically. Moving, damage, death, logout, dimension change or entering a PvP zone cancels it; `/crime unstuck cancel` aborts it. Staff markers and `/crime unstuck add` are retired, and the old blindness and paralysis penalties are gone.
- `/plots` browser overhaul: pages fit the window, mouse wheel and Page Up/Down paging, search by words in any order (names, tenants, dimensions, coordinates), sorting by name, nearest, price or expiry, and a clearer By type view with hover details.

## 2.0.63
- Restored the cosmetic, cape and hat loot box reward pools (a prepared `LootBoxLoot.json` is supplied). Loot rewards can carry custom data, such as cape patterns.
- An invalid pool now shows an error to the player and does not consume the box.

## 2.0.62
- Configuration moved to `config/crime/calemicrime/` (server and client TOML, `LootBoxLoot.json`, `RegionTeams.json`, `UnstuckLocations.json`). Existing files, `.bak` backups and per-world overrides migrate automatically on first load; duplicates are kept as `.legacy-N.bak`. Default config templates move to `crime/calemicrime/` in the defaults directory.
- Obsolete plot and rent configs are no longer loaded.

## 2.0.61
- Poor-condition stress for cannabis is now saved every tick, so it can no longer roll back after a restart.
- Removed a duplicate Corpse compatibility mixin (CPlots already provides it).

## 2.0.60
- Harvest stress timing is now per plant, scaled to its own growth and flowering genes. New server settings `poorConditionsGracePercent` (default 10) and `poorConditionsPercentPerGrade` (default 25) replace `poorConditionsGraceSeconds` and `poorConditionsSecondsPerGrade`.
- Jade countdowns match the new thresholds.

## 2.0.59
- Config safety: JSON files are validated strictly (UTF-8, required fields). An invalid file stops startup with the file named and is never overwritten with defaults. A rejected `/crime reload` keeps the previous values and reports the error.
- JSON saves are atomic with a `.json.bak` backup, and save failures are reported.
- `/crime reload` now works from the server console.
- Added rate limits on field guide preference changes and `/plots` requests.

## 2.0.58
- Cannabis pairing now requires both plants to have farmland, enough light (9+) and clear headroom. Conditions lost after pairing pause growth but never cancel or reroll the pair.
- Optional Jade support shows growth stage, progress, pause reasons and harvest stress. It reveals no genetics or breeding data.

## 2.0.57
- Existing cannabis plants are no longer destroyed by darkness or lost farmland. Poor light (under 9), missing farmland or obstructed height pauses growth; fixing the problem resumes it.
- New harvest stress: time spent in poor conditions can lower the final bud grade. Server settings `poorConditionsQualityLoss`, grace and per-grade intervals are configurable.

## 2.0.56
- Cannabis items shown by JEI now use generic names (such as "Fresh Cannabis Bud") and no longer show a misleading default strain or a "Legacy item" warning.

## 2.0.55
- New statistic "Cannabis strains discovered" (`calemicrime:cannabis_strains_discovered`) for FTB Quests Stat tasks. It counts each strain once per player and backfills existing discoveries at login.

## 2.0.54
- Fixed the `/plots` overview being blurred by FancyMenu while its buttons stayed sharp.

## 2.0.53
- `/plots` opens a read-only overview: your team's rentals, available plots, all rentals and counts by type, with search, paging and live countdowns.
- Cannabis visual potency now follows five grade bands instead of three, with stronger effects at higher grades.
- Meth visuals are stronger and sharper. Good mushroom trips show more floating friendly apparitions; the client setting `goodTripApparitions` (0-32, default 15) sets the cap.
- Client and server must run matching versions.

## 2.0.52
- Fixed a bag exploit where a legacy recipe produced a default-strain cannabis bag. Filled bags now always keep their strain, grade and origin.
- Leaf byproducts read "Made from leaves - THC not tested; standard quality". Removed a leftover operator note from the field guide.
- Sale error messages from the trading screen are now specific (for example, a missing wallet).
- Inventory-click selling at buying posts, with titles such as "Blue Cheese - Superior", needs CEconomy 1.0.15 or later.

## 2.0.51
- Cannabis breeding attempt tracking now uses compact tickets, so long-running farms no longer grow save data with every completed attempt. Existing history is kept.

## 2.0.50
- Fixed drug visual effects clashing with other post-processing. They now use their own shader chain, clean up on expiry, death and logout, and rebuild after resource reloads.
- Field guide cover is now exported at 256x256 for sharper artwork.

## 2.0.49
- New cannabis field guide, crafted from a book and green dye. Discovery is stored per player on the server: seeds reveal name and look, finished flowering reveals reference values, successful breeding reveals that pair and result. Bookmarks and comparisons are saved.
- JEI shows only seeds you have acquired and routes you have learned.
- Operator commands: `/cannabis knowledge <player> inspect|reset|grant_seed|grant_cultivation|grant_route` and `/cannabis assign_grower`.
- Filled bags read "Teenth of {strain} cannabis".

## 2.0.48
- Removed the crafting-grid bud-to-ground-cannabis recipe and removed dried leaf to bud conversion. Dried buds are ground in Create crushing wheels (one bud to one ground cannabis), keeping strain and grade.
- Optional Jade shows a drying rack's item, grade, progress and time left; dried buds have a new muted texture.

## 2.0.47
- Commercial cannabis stock now carries its named strain, THC grade and byproduct origin through drying, bagging, grinding and blunts. Mixed ground stock cannot be combined into one blunt.
- Breeding stays automatic between adjacent flowering plants and always stays within each strain's range. Removing an immature plant keeps one recovery seed with the locked offspring.
- Growth saves partial timing and defaults to 60 seconds per step. It requires a loaded, lit area with no nearby player and does not catch up while offline.
- A CEconomy buying post can accept mixed strains and grades with per-item prices (CEconomy 1.0.9 or later).
- Five fixed legacy KubeJS recipes must be removed using the supplied script.

## 2.0.46
- Mushroom trips reroll good or bad on every dose (default 30% bad), including drugged food. A good redose now replaces a bad high.
- Trips feature an evolving cast: floating animals, wandering peaceful mobs, remembered players (bad trips only), hostile pursuers and stalkers. None can deal damage or exist on the server.
- Good-trip rainbows are now translucent in-world geometry that fades and is hidden by terrain.
- The server remembers player names and skins on join so they can appear in bad trips.

## 2.0.45
- Every drug has a distinct visual experience, and LSD, mushrooms and black tar heroin have major new effects (melting scenery, hallucinations, camera shake, worsening visual collapse).
- Mushroom trips are rolled on the server: good (default 70%) or bad (30%), set with `Drugs.Mushroom.mushroomBadTripChance`. Hallucinations are client-side visuals only.
- New client settings in `calemicrime-client.toml`: `drugVisualMotion` and `drugHallucinations` (alongside `drugVisualIntensity`).

## 2.0.44
- New custom shader effects for ten drugs (Taniun, Kush, LSD, mushrooms, meth, biker meth, ketamine, cocaine, heroin, black tar heroin) that ease in and out.
- Client settings: `drugVisualIntensity` (0 to 1, default 0.75; 0 disables) and `drugVisualMotion`.

## 2.0.43
- Loot box screen: the label text no longer overlaps the item carousel. It shows exactly three lines (rarity, item name, mod name), shortening long names with an ellipsis and adapting to small windows.

## 2.0.42
- Radiation projector edits are now checked on the server: operator creative access, valid values and reach are required.
- The guide book is synced from server to client, so server-side guide data and `/reload` changes appear on dedicated servers.
- Fixed a crash when the mushroom growth chance was set to 0 (minimum is now 1), the region wand not syncing, and loot boxes failing when a pool lacked some rarities.
- Fixed drug shaders clearing other mods' effects and loot box animation log spam.
- Minimum NeoForge version is now 21.1.255.

## 2.0.41
- The built-in buy and sell quest task types are removed from CalemiCrime. Their task IDs (`calemicrime:buy` and `calemicrime:sell`) are now provided by the CrimeQuestAddons mod, which existing quests need.

## 2.0.40
- FTB quest progress is individual per player by default. Quest completion, rewards and task progress use each player's personal record; joining or leaving a party does not merge or copy progress.
- Setting `individualQuestProgression` (server config, default true, restart required) restores shared FTB behaviour when false.
- Legacy `/crime team` changes are hidden while FTB Teams is installed.
- Install on both server and clients. Old task screens bound to a party need rebinding.

## 2.0.39
- FTB Teams compatibility: CalemiCrime's own FTB party eviction handler was removed so party membership works natively.

## 2.0.38
- Retired the old CalemiCrime plot, rent and mine systems (blocks, menus, protection, rent and mine handling, and the `/crime plots` commands). CPlots now provides these; use `/cplots plots get`, `/cplots plots rent add` and CPlots' reload controls.
- Requires CPlots 1.0.4 or later and CEconomy 1.0.3 or later.
- `/crime reload` no longer reloads plot files. `/crime unstuck` now uses CPlots' profile lookup, and logout penalties are controlled by CPlots.
- Teams, `/crime team`, the region wand for Radiation Projectors, cannabis, drugs, loot, capes, radiation, hazmat and roads are unchanged.

## 2.0.37
- CEconomy 1.0.2 or later is now required (package renamed to `com.ashley.ceconomy`). Loot box trade items convert correctly from legacy trade data, including custom pool names.
- Minimum NeoForge version is now 21.1.253.

## 2.0.36
- First 1.21.1 NeoForge release with the reworked cannabis genetics and breeding system.
- Strain tiers now follow each strain's depth in the breeding tree (Tier 1 to 5) rather than a fixed value. Quality is scored relative to the strain's own baseline: Standard, Selected, Superior, Elite and Exceptional.
- Manual pollination and the old F1/S1/BX breeding were removed. Flowering neighbouring plants now pair automatically and conserve seeds exactly. Same-strain pairs breed selectively, recipe pairs can discover named strains, and other pairs produce hybrid lines.
- Tooltips show tier and quality (and genetic differences with Shift). `/cannabis inspect` prints the full data.
- The guide's cannabis section was replaced with 12 new entries.
