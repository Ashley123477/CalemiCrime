# Loot-box compatibility evidence

`loot-boxes.tsv` contains only the six loot-box names, legacy item payloads and
expected complete `minecraft:custom_data` compounds from the read-only
BlockMigrator `reports/connected-trades-2026-10-04/full-pass-after.json` snapshot.
The snapshot agrees with CEconomy's test-only owned sheet fixture and the actual
`ItemLootBox` / `ItemStackData` implementation. No trade prices, URLs, spreadsheet
settings or production trade definitions are included. This source set and its
resources are excluded from CalemiCrime's release JAR.
