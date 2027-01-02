# Farming prices, draft

Rubies open the way into farming, and Emerald Coins keep it running.
Starter seeds sell for rubies or Emerald Coins, all other seeds for
Emerald Coins and a few rubies. Crops sell for Emerald Coins only, so farming takes
rubies out of the game and never adds any. Every seed earns back more
coins than it costs, so a player who runs out of rubies can go on with
starters, and a
player without coins starts over with rubies. Prices are fixed. They
assume standard quality. Quality will only add.

The plugin reads its prices from `src/main/resources/farming_prices.json`
through `economy/FarmPrices`. [farming-prices.csv](farming-prices.csv)
shows the same prices with the numbers behind them, one row per variety.
After changing rules, tiers or the formula, regenerate all three with:

    mvn -o test -Dtest=PriceReport -Dfarming.prices=true

## Method

`economy/HarvestSimulation` in the test sources plants each variety at the
start of its local growing season in its favorite climate. The player
visits once a day, refills dry soil whenever possible and picks as soon as
something is ripe. Prices assume two hours a day, or the least hours that
reach a harvest for crops that need more. The CSV also shows the coins
earned at one and three hours a day at the same prices.

- Ground crops replay the order of `CropTick` with the real
  `CropProgress`, `GrowthClock` and `PlantWater`.
- Trees drink like a crop until the trunk appears. After that, every
  growth day in season counts, because a daily visit catches up a full
  day. A bearing tree has a 50% chance of fruit per attempt and four
  attempts a day, kept for a day as in `FruitTimer`. A banana bunch
  counts four fruit.
- Seaweed adds segments up to the seasonal limit, cut daily above the base.
- Glow berries are a rough guess at 25% per online hour. In the game a
  vine holds one berry at a time, so only picking speeds it up.
- No rain, pests, shade, missed visits or other loaders. A farming year
  has 30 days with windows of two and three days.

A plant's span runs from planting to its last harvest. Plants that keep
producing count two farming years from their first harvest. Lifetimes still
end perennials early. Where that window ends within a season moves a
perennial's count by up to one season's harvest.

`economy/PriceTable` in the test sources turns yields into prices. Its
constants sit at the top of the class. `FarmPricesTest` fails when the
shipped prices no longer match the current rules and formula.

- A small farm of 20 starter plots makes 10 rubies of crop value a day
  beyond its seeds, so a starter plot makes 0.50. This sets the scale of crop
  values. Seeds cost less than that in coins, see below.
- The tier multiplies that profit: starter 1, step 2, goal 4, tree 12.
- Difficulty multiplies it again: demanding crops by 1.25, very demanding
  ones by 1.5. It only makes up for the risk of losing the seed. Longer
  sessions already raise the yield of these crops. See below.
- A planting yields crops worth 2.5 times its seed value.

From those:

- Seed value = profit per day × span ÷ (2.5 − 1).
  It is rounded up to whole rubies. One starter seed costs its value in
  rubies.
- Crop factor = 2.5 ÷ items in the span. A crop is worth the rounded seed
  value × its factor.
- A crop pays its value ÷ `ShippingValue.CROP_VALUE_PER_COIN` (6) in
  Emerald Coins, `crop_coins` in the CSV.
- Seed price in Emerald Coins = coins the planting earns ÷ the return of
  the tier: starter 1⅔, step 2, goal 2.5, tree 2.5. `seed_return` in the
  CSV shows the return after rounding.
- Seeds worth less than five coins sell in bundles of four, since a single
  one has no fair price in whole coins. `seed_bundle` in the CSV counts
  the seeds. Four starter seeds cost as many coins as one costs rubies.
- `coins_per_day` subtracts the price of the seed in Emerald Coins. A
  starter bought with rubies earns more coins.

| Tier | Rubies | Emerald Coins | Crop value in rubies | Coins per plot per day |
| --- | ---: | ---: | ---: | ---: |
| Starter | 1–4 | 1–4 for four | 0.56–7.50 | 0.06–0.08 |
| Step, annual | +1 | 6–11 for four | 1.54–32.50 | 0.13–0.23 |
| Step, perennial | +1 | 9–14 | 1.15–7.88 | 0.13–0.14 |
| Goal | +5 | 22–42 | 1.42–69.00 | 0.33–0.50 |
| Tree | +10 | 45–71 | 3.49–39.49 | 1.00 |

Starters cost rubies for one seed or Emerald Coins for four. The other
tiers cost both, with the rubies charged per purchase, so a bundle of four
annuals costs one. These rubies are `SeedTier.extraRubies`. They are set by
hand, keep established farmers spending rubies, and count neither in the
returns nor in `coins_per_day`.

Every price fits within one stack of 99. Rounding up whole rubies
makes the cheapest starters earn up to half again their target, since a
radish seed worth 1 ruby anchors the scale.

The tiers are a draft in `economy/SeedTier`. Tier and difficulty
multipliers live in `SeedTier` and `CareDifficulty`.

- Starter: quick annuals.
- Step: slow annuals, berries, mushrooms, Red Pitaya, seaweed.
- Goal: coffee, tea, grapes, blueberry, gooseberry, Yellow Pitaya,
  pineapple.
- Tree: all trees.
- Loot: the fantasy crops with special requirements, plus the Nether and
  End crops, glowroot and glow berries. The vendor sells no seed. Their
  crop prices are set by hand, see below.

### Loot crops

`PriceTable.LOOT_COINS` sets what the bin pays for each item, in Emerald
Coins. Nobody can buy the seeds and harvests never return them, so the
number of seeds found limits the income, not the price.

`Loot` in Mytems hands out the seeds as prime loot, which Dungeons, the
daily game chest, Mob Arena and Hive share. Each round adds four random
kinds to the 24 other prizes, four seeds of a single-harvest crop or one
of a crop that keeps bearing. `LootSeedsTest` compares its lists with the
`LOOT` tier.

- Single harvest of about three items, which should feel like a find:
  Infernal Nether Wart 2, Ashen Nether Wart 3, Glowroot 3, Gloomrot
  Nether Wart 4, Ethereal Chorus Fruit 5.
- Keeps bearing, 0.7–1.6 coins per plant and day by effort, where a tree
  earns 1: Bright Glow Berry 1.5, Warpal Berry 0.75, Spicy Fig 2, Candy
  Grape 2, Turbo Coffee 1.5, Sunset Tea 0.5, Midnight Dragonbloom 1,
  Blueshell Banana 0.5, False Pickle 1. The simulation ignores special
  needs such as lightning or mob kills, so the real income is lower.

### Difficulty

Difficulty is the least days a week with a two-hour visit that reach a
harvest, on whichever weekday the crop is planted. It is `days_per_week`
in the CSV, where 4 means four or fewer and 8 that daily visits are too
short. Missed days matter far more than short ones, because a plant
catches up at most one day, and only as far as its water lasts.

| Difficulty | Days a week | Seeds in the shop |
| --- | ---: | --- |
| Easy | up to 4 | all others |
| Moderate | 5 | both grapes, pineapple, garlic, tomato, Red Potato, Russet |
| Demanding | 6–7 | coffee, blueberry, rice, eggplant, bell pepper, jalapeño |
| Very demanding | 7, for 3–4 hours | Piri, gooseberry |

Trees and seaweed count as easy without a simulation. Trees need water only
until the trunk appears, and seaweed never.

Demanding crops are intended. Players who stay online, idle or share a
farm can tend them, and others can buy their harvest. Seed lore says how
often a crop needs care, with a red warning on very demanding ones.
Difficulty
raises the price ballpark without matching the effort exactly. A crop is
a problem only if the seasons leave no time to reach a harvest, or if it
needs most of the day.

## Seed shop

`/farming seedshop [player]` opens the shop for yourself or an online
player. A chest menu shows each tier with seeds on offer. Clicking a tier
opens a trade menu with unlimited trades, cheapest seed first and one
trade per seed. Starters have two buttons: Starter Seeds sells one seed
for rubies, and Starter Bundles four for Emerald Coins. Clicking outside the
trade menu goes back to the tier menu.

`economy/SeedAvailability` decides the offer. A seed is offered when it
can be planted in the current window in some climate. Crops that start
over each season also need enough local season left for their first
harvest, counting the rest of the current window. Perennials, trees and
seaweed keep their growth, so they are offered for as long as they can be
planted. Loot is never sold.

The last button opens the farming tools. Everyday care costs rubies: the
Green Thumb, the watering can, pesticide and fungicide. The two sprays
also sell for one Emerald Coin, so a farmer without rubies can still treat
pests. Upgrades and
treatments for the higher tiers cost Emerald Coins: the golden watering
can, which takes a watering can in trade, Root Tonic, the Pollinator
Brush, Blight Treatment and Bark Spray. The Farmer's Almanac costs one
ruby.

## Shipping bin

Players sell crops in a Shipping Bin, a placeable crate from the tools
menu for 5 rubies. Anything fits inside. At midnight server time, UTC−11
like the season calendar, the bin pays for every harvested crop,
loot crops included, at its `cropValue`, and keeps everything else.

- It pays whole Emerald Coins, one per `ShippingValue.CROP_VALUE_PER_COIN`
  rubies of crop value, and never rubies. Value short of a whole coin
  stays on the bin for the next payout.
- The payment goes into the bin. What does not fit goes to the owner by
  item mail, or drops at the bin without the Inventory plugin.
- A bin open at midnight pays once everyone closes it. A bin unloaded at
  midnight pays when it next ticks. Several missed midnights pay once.
- A label above the bin shows the pending payment, with fractions of a
  coin. It updates on close
  and at payout.
- Seed tooltips and Green Thumb show what a harvest sells for.
- Breaking the bin drops it with its contents, like a chest.
- `/farming ship` pays the targeted bin now.

The `care_cost` column estimates the Emerald Coins spent on treatments over
a planting, from `PriceTable.TREATMENTS_PER_YEAR`. Prices do not
compensate it, but `FarmPricesTest` checks that it stays below half the
Emerald Coins a planting earns.

## Findings

1. Crop values span over 100 times, from 0.56 rubies for a Portobello
   to 69 for a pineapple. Scarce output earns more per item. Pineapple
   and Yellow Pitaya used to pack a planting's value into two and five
   fruit, so a single bug or crow took half of it. Their harvests now
   give 2–3 and 4–6 fruit.
2. With fewer days of care than their difficulty asks for, crops may never
   reach a harvest and the seed is lost. Their seed lore says so.
3. A tree earns its return within two years. After that it keeps bearing
   forever at no seed cost. Limited
   perennials last 2–29 farming years, so they are nearly as endless.
   Fly Agaric, Morel, seaweed and the Nether and End crops never die.
4. Nether, End and cave crops grow at different speeds within each
   habitat. Infernal Nether Wart is ready within a day, Gloomrot and
   chorus fruit take three. Loot prices are set by hand.
5. Loot crops get their difficulty by hand in `PriceTable.LOOT_DIFFICULTY`,
   since special supplies, timing and slow growth are care that visits
   do not measure.

## Hours a day

`PriceReport.hours` writes [farming-hours.csv](farming-hours.csv): items per
planting for routines from half an hour to a farm loaded all day, and the
least hours a day for a first harvest, half and 90% of the all-day yield.

- Starters, most steps, seaweed, Nether, End and cave crops: half an
  hour a day is enough. One visit catches up a full day, so more hours add nothing.
- Thirsty crops grow only as far as their water lasts, and soil is
  refilled only while someone is there. A first harvest needs 1.5 hours
  for rice, Russet, eggplant, bell pepper, jalapeño and blueberry, three
  hours for Piri and four for gooseberry. Peppers, eggplant and Yellow
  Pitaya keep gaining up to three to eight hours. Rain is not counted.
- Teas, tomato, pitayas and blueberry gain from two hours on, by up to
  half again.
- Trees earn four fruit attempts a day and keep them for a day, so half
  an hour a day collects the full yield. Before this change they rolled
  every loaded hour, and an orchard loaded all day earned 12 times the
  two-hour yield.
- False Pickle, Dragonbloom, Warpal Berry and Spicy Fig ripen again
  within hours of a pick, so they reward a player who stays and picks.
  They do not reward AFK time, because nobody picks.

## Open questions

- Sinks for Emerald Coins. Income grows with the size of a farm, and
  crops are now a steady source.
- No merchant may sell rubies for Emerald Coins. Coins now grow without
  rubies and trees bear forever, so any rate turns farming into a ruby
  source. A small reward with a limit per farming year could work.
- Demand which rewards variety, such as rotating orders with a bonus. It
  should never pay less than the price in the tooltip.
- Whether prime loot hands out enough loot seeds. Raids could add more.
