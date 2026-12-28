# Saved data

Everything Farming leaves in worlds, entities, files and Redis. After
release, renaming or reinterpreting any of it needs a migration. Names
marked *self-healing* are rewritten on the next refresh and may change
freely.

## Block markers

Mytems stores placements with WorldMarker. The marker ID is the block type
ID and the tag is Mytems' persistent container.

- Block type IDs: crops, trees, seaweed and glow berry vines use the
  harvest item's Mytems ID, for example `imperator_carrot`. Weeds use
  `farming_weed` and shipping bins `farming_shipping_bin`. Renaming a harvest Mytem orphans its plants. Mytems
  keeps unknown types protected and untouched, so nothing is lost, but the
  plants stop working.
- `PlantVariety` and `CropGroup` names are not saved. They may change.
- Mytems' own keys: `mytems:parent`, `mytems:origin`,
  `mytems:placement_id`.

### Farming keys

All keys use the `mytems:` namespace from before the split. The container
belongs to Mytems, so the prefix stays for good.

`FarmingKeys`, by type:

- Int: `age`, `fruit_age`, `harvests`, `dormancies`, `growth_stage`,
  `pest_recovery`, `weed_age`, `seaweed_limit`, `seaweed_produced`,
  `vine_limit`, `berry_depth`, `blueshell_points`, `sugar`,
  `lightning_charge`, `withering_neighbors`.
- Boolean: `locked`, `hibernating`, `hydrated`, `watered`,
  `no_water_reserve`, `pollinated`. For Nether and End crops the drink in
  `watered`, `hydrated` and `last_drink` is Magma Cream or Popped Chorus
  Fruit. Glow berry vines keep them on the block they hang from.
- Epoch milliseconds: `growth_start`, `last_drink`, `last_season_check`,
  `next_fruit_attempt`, `pest_check`, `ripe_since`, `rain_millis`.
- String: `pest`, `pest_incident`. Values are `Pest` keys: `bugs`,
  `fungus`, `withering`, `rabbits`, `crows`, `root_rot`. Unknown values
  read as no pest.

Trees save no disease keys. Blight and bark beetles live in the block
materials of leaves and logs, and `pest_check` on the root times the
daily check.

Every key is in use. Each is always read with the type it is written
with.

Tree keys, kept with their classes:

- `orchard_tree`: tree UUID string. It seeds the tree's shape.
- `orchard_part`: `FruitTreeParts.Kind` name, for example `TRUNK`. An
  unknown name reads as no part.
- `orchard_children`: bit mask of the 26 neighbors.
- `orchard_remaining`, `tree_fruit`, `orchard_logs_grown`,
  `orchard_branch_misses`: int.
- `orchard_branch_tried`, `pending_tree_break`: boolean.
- `last_leaf_drop`: epoch milliseconds.
- `orchard_denied`: no longer written. Trees from before release saved
  planting permissions here. Loading the tree removes it.

Shipping bin keys, kept in `economy/ShippingBin`. The bin's contents
live here, so losing them loses players' items:

- `shipping_items`: byte array from Paper's `ItemStack.serializeItemsAsBytes`,
  54 slots. Absent when empty.
- `shipping_paid_day`: long, the epoch day in UTC−11 of the last payout.
- `shipping_credit`: double, crop value in rubies owed to the next payout,
  less than one Emerald Coin's worth.
- `shipping_owner`: UUID string of the player who placed it. Overflowing
  payment goes to them by item mail.

### Meaning frozen with the data

- `growth_stage` indexes a variety's stage list. Changing the number of
  stages moves plants to other models. It is clamped, so it cannot crash.
- `age` and `fruit_age` count growth days. Shorter growth times only make
  plants mature sooner.

## Entities

Display entities are bound to their placement with `mytems:renderer_root`,
`mytems:renderer_type` and `mytems:placement_id`.

- Crop displays carry the harvest item's ID through WorldMarker's
  `EntityMarker`. Pest markers do not, which is how the two are told
  apart.
- Item model keys are `mytems:` plus the `PlantModel` asset key.
  Self-healing.
- Custom model data holds the condition tint and the `PlantVariant` key.
  Self-healing.
- Pest markers hold the `BUG` Mytem icon or coarse dirt, and weeds hold
  block displays. Both are self-healing.

## Files and Redis

- `plugins/Farming/season-<group>.json` holds the season snapshot. Redis
  key `cavetale.farming.<group>.season` holds a copy. Both contain
  `SeasonWindow` names. Unreadable data is replaced by a new cycle, which
  restarts the current year.

## Decisions

- Tree growth ignores claims, like vanilla trees. Planting still needs
  build permission on the soil and the two blocks above. A tree's reach
  follows from its UUID and the current `FruitTreeProfile`, so profiles
  may be tuned after release.
- Keys keep the `mytems:` namespace.
