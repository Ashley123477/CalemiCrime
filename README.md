# Calemi's Organized Crime

Custom content for the Organized Crime modpack on **Minecraft 1.21.1**, **NeoForge 21.1.262 or later**, and **Java 21**. Current source version: **2.0.81**.

Includes cannabis cultivation/genetics and discovery notebooks, drying and processing, drug effects, loot boxes, radiation equipment, plot availability, and personal FTB Quests progression.

## Installation

Install matching CalemiCrime versions on the client and server. The required integrations are CPlots (1.0.4+), FTB Teams/Quests (2101), Create (6.0.10 to below 6.1), Curios (9.5.1 to below 10), Storage Drawers (13.11.4 to below 14), Cosmetic Armor Reworked, Sophisticated Backpacks/Core, and Corpse. See `src/main/templates/META-INF/neoforge.mods.toml` for exact version ranges. Each integration also needs its own dependencies.

CEconomy (1.0.13+) enables trading/economy integration. JEI (19.21 to below 20) and Jade provide optional recipe and HUD integrations. Jade's API is needed to compile; the mod can run without Jade.

## Configuration and recovery

Settings live in the instance's `config/crime/calemicrime/` directory:

- `calemicrime-server.toml`: gameplay settings, synced by NeoForge.
- `calemicrime-client.toml`: local drug visuals and hallucination settings.
- `LootBoxLoot.json`: reward pools, groups, item IDs, counts and rarity indices (0–4).
- `RegionTeams.json`: retained standalone team data.
- `UnstuckLocations.json`: legacy markers retained for config migration; automatic unstuck no longer uses them.

On first load, these files, their `.bak` backups, and NeoForge's numbered TOML backups (such as `calemicrime-server-1.toml.bak`) move from the earlier locations into `config/crime/calemicrime/`. An existing file in the new directory wins, followed by `config/crime/`, then `config/calemicrime/`, then the original TOML location in `config/`. Duplicate copies are preserved beside the active file as `.legacy-N.bak`, so the old locations no longer contain active duplicates. Only the five files listed above are used; obsolete plot/rent configs are no longer loaded. Orphaned backups also migrate but are never promoted into active configs.

Both TOML templates and their backups also migrate within NeoForge's configured defaults directory, normally `defaultconfigs/`. The new template location is `<defaults directory>/crime/calemicrime/`; custom `defaultConfigPath` settings in `config/fml.toml` are respected. Templates remain separate from live settings, and NeoForge uses them when creating missing TOML configs. Existing live settings retain precedence.

World-specific gameplay overrides use `<world>/serverconfig/crime/calemicrime/calemicrime-server.toml`. When each world opens, its old override, `.bak`, and numbered TOML backups move automatically before NeoForge loads server settings. An existing override in the new location wins, followed by `serverconfig/crime/`, `serverconfig/calemicrime/`, then `serverconfig/`; duplicate copies become `.legacy-N.bak` beside the active override. This works for dedicated and single-player servers, including custom world locations. World overrides stay inside their own world, and worlds without an override continue to use the instance-wide config. No manual file move is needed.

JSON must be valid UTF-8, contain the expected array and valid entries, and cannot be empty or `null`. An empty array `[]` is valid. Invalid existing JSON stops initial startup with the affected filename; it is never replaced with defaults. During `/crime reload`, a rejected file keeps its last loaded values and reports an error in chat/console and the server log. Other valid files still reload.

JSON saves use a temporary file in the same directory and atomic replacement where supported. A `.json.bak` keeps the previous file; on filesystems without atomic moves, this backup is the recovery copy. Reads close their handles. A rejected file cannot be saved over until repaired and successfully reloaded. Repair the original or copy the `.bak` to the original filename while the server is stopped, then restart or reload. Automatic backup restoration is intentionally avoided so administrator edits remain available for inspection. Keep normal world/config backups as well.

## Commands and gameplay

Corpses expire **60 real minutes after the saved death timestamp**, including time in unloaded chunks and server downtime. On expiry, their remaining main inventory, armour, offhand and additional mod items drop at the corpse's position before it disappears, preserving stack data. These become ordinary dropped items with normal item despawn behaviour. Expired saved corpses release their contents after their chunk finishes loading, even if the corpse is not entity-ticking; chunks are never force-loaded for cleanup. If another mod rejects an item spawn, that slot remains in the corpse for retry. Existing dated corpses follow the same rule immediately after upgrading. This replaces Corpse's loaded-tick `corpse.despawn.force_time`; skeletons appear after 15 real minutes, while CPlots can still promote PvP corpses early. Empty corpses retain Corpse's configured loaded-tick cleanup. Corpses without a valid death timestamp receive a saved fallback timestamp on first load. A backwards system-clock change delays expiry until the clock catches up.

- `/plots`: searchable plot availability and the player's CPlots team rentals; automatically refreshes while open. Pages fit the window. Browse with Previous/Next, the mouse wheel over the list, or Page Up/Page Down outside the search box. Search accepts words in any order, including tenant names, dimensions and coordinates. Sort by name, nearest (same dimension first), lowest rental price, or expiry. Bank rentals are accessible through By type and its explicit Bank filter; they are excluded from the unfiltered rental tabs and their totals. The By type view shows counts across all plots matching the search; select a type to browse its available plots, or rentals if none are available. Clear removes the search and type filter. Hover a plot for full details; visit its rent acceptor to rent or manage it.
- Click any plot in `/plots` to inspect a textured 3D snapshot of its building and exact linked rental volumes. Drag to rotate, right- or middle-drag to pan, and scroll to zoom toward the cursor (or use +/-). Horizontal wheel/trackpad scrolling also pans. Cutaway hides the roof and upper floors; Height +/- (or Shift-scroll) moves the cut by one block. Full building restores the surrounding structure. Back preserves the browser's search, type and page. Refresh takes a new snapshot. The scene includes the complete rental volume, 16 blocks of horizontal context on each side, eight blocks of lower building context, and extra roof context above it. Natural underground air pockets are filled in the preview with the surrounding terrain material; rooms bounded predominantly by building blocks and rental interiors remain open. The original snapshot and world blocks are unchanged. Large scenes transfer as compressed parts, each below the network payload limit. Scenes beyond 256 blocks per axis or 8 million cells return an explicit budget error instead of silently cropping. All 441 scoped server-reference plots fit these limits, including the 21 formerly cropped plots. Saved remote chunks are read without loading, ticking or generating them, and unavailable chunks are marked as partial. FramedBlocks restores its original block camo finishes (both sides of double blocks), glow/reinforcement flags and adjustable shape settings through detached visual block entities and its native model data. Only whitelisted appearance fields transfer; inventories, ownership and sign text are excluded. Other special block-entity renderers, entities and fluids remain omitted. This works for empty rental interiors because the building context is separate from the rental bounds. Show in world closes the browser and outlines the real plot in its dimension for two minutes (green for available, amber otherwise); Shift + Escape clears it early. Client and server must both use 2.0.81 (play protocol main:14).
- `/crime reload`: reload the three JSON files (permission level 3, including server console). TOML settings use NeoForge's configuration lifecycle.
- `/crime unstuck`: wait 30 seconds while stationary, then recover to the nearest safe open-sky surface within 16 blocks in the same dimension, with at most 4 blocks of vertical movement. Movement over 0.25 blocks, damage, death, logout, dimension changes, or entering a PvP zone cancel the request. PvP zones reject the command. No destination means no teleport; ask staff for help.
- `/crime unstuck cancel`: cancel a pending recovery. Automatic recovery replaces the old administrator marker system and `/crime unstuck add`.
- `/cannabis`: administrator inspection and genetics tools; tab completion lists available subcommands.

Use the cannabis field guide for discoveries and breeding references. Plants need farmland, light level 9+, and their required headroom to advance. Poor conditions pause growth and accumulate configurable harvest stress; healthy conditions pause stress accumulation. Unloaded time does not advance growth or stress. Existing pair commitments remain intact. Seed genetics do not lose quality from harvest stress.

Operators can use `/cannabis give_admin_guide` to receive an **Admin Cannabis Field Guide** (`calemicrime:admin_cannabis_field_guide`). It shows every current cultivar, canonical trait reference, breeding route and catalogue success chance without granting personal discoveries, cultivation credit or quest statistics. Opening it requires permission level 2 each time, including after the item is transferred. Admin bookmarks and comparison choices last only for the open guide; the ordinary field guide stays personal. Reopen the admin guide after a catalogue reload to refresh its reference data. This item has no crafting recipe and is obtained through operator commands.

Unstuck checks the destination when the countdown completes. It requires eight consecutive full solid blocks beneath the exit, standing headroom, no overhead blocks (including glass), no nearby fluids or common hazards, the world border, and already loaded chunks. Thin roofs, decks and overhangs fail the support check. A standing-body trace at the exit's elevation rejects crossing walls or other obstacles; a separate check rejects fences, walls, gates, bars and glass panes between the original and exit elevations, so a raised exit cannot skip a lower fence. These are destination and barrier checks, not a walking path from the player: recovery onto the rim of a four-block-deep hole remains possible without climbing out. No staff markers are needed. Terrain with shallow caves and some otherwise safe exits can be rejected conservatively.

Every local CPlots protector region is excluded, including untyped, unowned and overlapping regions regardless of rule priority or membership; global residential/commercial regions are also excluded. Generic global city rules are allowed unless their effective PvP rule permits combat. Existing blindness/paralysis penalties and saved-marker fallback teleports are removed. Geometry cannot label every roof: a structure with eight solid blocks beneath its top can resemble terrain, so exceptional restricted structures still need CPlots protection. Deep underground or fully enclosed traps may require staff assistance.

Stress timing is specific to each plant's inherited growth and flowering genes. Its full healthy seed-to-harvest duration is `(growTime + flowerTime + 3) * growthStepSeconds` seconds, including one seedling and two mature steps. `Cannabis.poorConditionsGracePercent` defaults to 10% of that duration; `poorConditionsPercentPerGrade` defaults to another 25% per lost grade. The first grade is lost at 35% cumulative poor-condition exposure, followed by 60%, 85% and 110% with these defaults. Slower plants tolerate longer exposure, and changing growth speed scales both timers. Jade uses the same thresholds. Tolerance uses the full lifecycle at every stage, including ready plants and recovered/replanted cycles.

These percentage settings replace `poorConditionsGraceSeconds` and `poorConditionsSecondsPerGrade`; old fixed-second settings no longer control stress. Existing saved exposure is retained in loaded ticks and evaluated against the plant-specific thresholds, so an existing plant's displayed penalty can change after upgrading or changing timing settings. No world reset is required.

Loot-box rewards settle once when the animation finishes or its screen is replaced. A missing client claim settles automatically after 200 server ticks (normally ten seconds), using the overworld clock across dimension changes. Logout and orderly shutdown also settle pending rewards; late or repeated claims cannot duplicate them.

Radiation strength zero disables damage, Irradiated, hazmat wear and geiger audio. Psilocybin mushrooms use `Drugs.Mushroom.mushroomGrowTime` for their spread chance: each random block tick rolls one chance in the configured value (default 150; smaller values spread faster). Version 2.0.66 activates this previously unused setting while keeping the registered block ID and properties.

## Building

Use a Java 21 JDK. The build needs CPlots, CEconomy and Jade jars, which can be passed in:

```powershell
.\gradlew.bat build -PskipWorkspacePublish '-PcplotsJar=C:/dependencies/cplots.jar' '-PceconomyJar=C:/dependencies/ceconomy.jar' '-PjadeJar=C:/dependencies/jade.jar'
```

`check` and `build` run the unit tests and the GameTest server. Add `-PskipGameTests` for a quicker build. The jar ends up in `build/libs/`.

The GitHub workflow downloads those jars using the repository variables `CPLOTS_JAR_URL`, `CPLOTS_JAR_SHA256`, `CECONOMY_JAR_URL`, `CECONOMY_JAR_SHA256`, `JADE_JAR_URL` and `JADE_JAR_SHA256`.
