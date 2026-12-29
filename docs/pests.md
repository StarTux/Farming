# Pests and diseases

Ground crops and trees implement everything below. Glow berry vines and
seaweed have no pests yet. Each problem teaches one
habit, so the problems differ in cause, spread, damage and cure rather than
only in the medicine they need. See the [crop research](farming.md) for how
real advice turns into rules.

## Goals

- Small, varied gardens rarely see trouble. Risk grows with field size, crop
  monotony and neglect.
- Damage is gradual and visible before anything is lost. Only Withering can
  kill a plant.
- Unloaded farms are safe. Nothing is simulated for missed time.
- Prevention is a layout decision made once: companions, spacing, light,
  scarecrows, pets. Medicine is for when prevention fails.
- Green Thumb names the problem and hints at the cure. Admin commands can
  infect, clear and inspect.

## Three kinds of problem

- **Conditions** stay on a plant until cured: bugs, fungus, rabbits and
  Withering. They are stored on the root and shown with a tint, droop or a
  small display.
- **Incidents** happen once: crows. They leave a note on the plant until it
  next ripens or is picked.
- **Weeds** grow on bare soil. They are placements of their own.

The plant decides what it can catch. `CropGroup` lists the pests of its
crops, and `PlantVariety.getPests` removes immunities such as the False
Pickle's. `crop/CropPests` owns the behavior. Seed lore and Green Thumb read
the same list.

A loaded crop checks once per growth day of real time, while it grows,
fruits or waits to be picked. Missed checks are not made up. The rates in
`CropPests` are first estimates for playtesting.

## Field layout

Beds two plants wide, with a path between them and another crop in the
next bed, avoid most trouble. The Farmer's Almanac opens with this rule.

- A plant is crowded when all eight plots around it are planted. One open
  side is enough. Only mildew cares.
- Conditions spread to the eight touching plots, so a path of one block
  stops them. Bugs also stay within their crop group.
- Bug risk grows with each crop of the group within three blocks. There is
  no cutoff. Green Thumb warns from the risk of 20 plants, or 40 with
  flowers or a companion nearby.
- Rabbits need fewer than five neighbors, so a bed two wide is open to them
  only at its ends.

A loaded field of one crop gets new bugs about every ten hours at 3×3,
every two hours at 4×5 and every 20 minutes at 9×9. Consider a cap if
players find that too harsh.

## Bugs

Teaches crop mixing.

- **Cause:** a daily chance, higher in large patches of one crop group.
  Flowers nearby lower it, since flower borders feed the predators that eat
  aphids ([Cornell](https://ulster.cce.cornell.edu/resources/companion-planting-and-flower-borders),
  [Arizona](https://extension.arizona.edu/sites/default/files/attachment/VegetablePests.pdf)).
- **Spread:** to neighbors of the same crop group.
- **Damage:** eats the next harvest. The lost harvest releases a silverfish.
  Bugs on End crops leave as endermites, on Nether crops as magma cubes.
- **Cure:** pesticide. One time in ten the sprayed bug drops as a Bug item,
  a collectible. Otherwise it flees as a silverfish. Released animals are
  small and not persistent, so they despawn like wild mobs. Players may
  catch them, for example with a Pocket Mob, and a caught one keeps its
  size.
- **Look:** chewed leaves and a small bug display on the plant.
- **Companions:** onions protect carrots. In trials, four rows of onions per
  row of carrots reduced carrot fly
  ([RHS](https://rhs.org.uk/advice/grow-your-own/features/companion-planting)).
  Radishes can act as a trap crop that draws bugs away from cabbage.
- Real pests by group: cabbage worms and flea beetles on brassicas, squash
  bugs and cucumber beetles on cucurbits, potato beetles and flea beetles on
  nightshades, carrot fly on carrots
  ([Minnesota](https://extension.umn.edu/vegetables/common-insects-vegetable-crops),
  [Rutgers](https://njaes.rutgers.edu/fs1123/)).

## Fungus

Teaches air and light.

- **Cause:** plants on all eight sides, shade and long rain. Weeds nearby raise the risk.
  Extension advice against mildew is spacing, staking and weed control
  ([Minnesota](https://extension.umn.edu/diseases/powdery-mildew-cucurbits),
  [UMass](https://www.umass.edu/agriculture-food-environment/vegetable/fact-sheets/cucurbits-powdery-mildew)).
- **Spread:** to touching neighbors of any crop that can catch it.
- **Damage:** stalls growth.
- **Cure:** fungicide, or it fades on its own after a few dry, sunny days.
- **Look:** a pale grey tint, droop and mildew speckles.
- Later, fertilizer can raise fungus and bug risk. High nitrogen favors
  powdery mildew.

## Withering

Teaches catching things early. Modeled loosely on the soil-borne wilts that
make tomatoes and potatoes collapse.

- **Cause:** soul sand, soul soil and wither roses near the plant.
- **Spread:** through the soil to nearby plants.
- **Damage:** sets the plant back a stage at a time and eventually kills it.
  Each daily check has an even chance of damage.
- **Cure:** cut the withered growth with shears or Scissors. This stops it at
  the cost of one stage. The cut drops withered clippings.
- **Look:** the brown `SICK` tint and droop.
- **False Pickle:** immune itself. It fruits only with at least three
  withering neighbors and spreads withering to them.
- Tainted soil is dropped for now.

## Rabbits

Teach keeping pets and companions. Rabbits live under the plant like bugs,
so no mobs roam the farm.

- **Cause:** a daily chance for edge plants, those with few planted
  neighbors. Real damage concentrates at the edges of a garden
  ([Missouri Botanical Garden](https://missouribotanicalgarden.org/gardens-gardening/your-garden/help-for-the-home-gardener/advice-tips-resources/pests-and-problems/animals/rabbits)).
- **Prevention:** a tamed wolf or cat nearby, which also flushes out a
  rabbit already there. Alliums nearby cut the risk. That is a game rule
  only. Rabbits pass over onions and leeks, but no source shows that onions
  protect other crops. Fences are the real defense
  ([Iowa State](https://yardandgarden.extension.iastate.edu/how-to/how-protect-gardens-rabbits)),
  but a single post would be hard to tell from a real enclosure.
- **Spread:** none.
- **Damage:** nibbles the plant back a stage, never to death.
- **Cure:** fill the burrow with a shovel. A rabbit hops out and runs off. It
  despawns like a wild mob if nobody catches it.
- **Look:** nibbled leaf tops and a small burrow beside the plant.
- **Targets:** lettuce, cabbage, beets, carrots, strawberries. Not tomatoes,
  potatoes, onions, leeks or squash
  ([UF/IFAS](https://gardeningsolutions.ifas.ufl.edu/design/gardening-with-wildlife/rabbits/),
  [Iowa State](https://yardandgarden.extension.iastate.edu/faq/how-do-i-prevent-rabbits-damaging-plants-vegetable-garden)).

## Crows

Teach prompt picking.

- **Cause:** a ripe crop left unpicked for about one growth day. The chance
  grows with field size.
- **Prevention:** a scarecrow, which is any visible armor stand wearing a
  helmet or player head and a chestplate. Roll first, then look for a
  scarecrow, so the check stays cheap.
- **Damage:** takes the ripe harvest. It does not count as a pick. Single
  harvest crops lose a stage instead of disappearing.
- **Evidence:** a Crow Feather drops where the fruit was and a caw plays
  nearby. The feather is meant as a collectible too.
  Green Thumb reports the theft until the plant next ripens or is picked.
- **Targets:** grains, corn, berries, grapes, strawberries, pitaya.

## Weeds

Teach keeping beds full.

- **Cause:** a crop's tick has a small chance to sprout a weed on bare
  farmland next to it.
- **Damage:** drains the soil's stored water, blocks planting, raises fungus
  risk nearby. A weed left long enough goes to seed and spreads.
- **Cure:** pull it by hand.
- **Look:** three display stages: sprout, grown and gone to seed.
- Planting on a weed tells the player to pull it first.

## Root rot

Teaches drainage. Real root rot comes from water molds such as
*Phytophthora* and *Pythium* in waterlogged soil. The plant wilts although
the soil is wet, and it spreads through the soil. Growers pull the plant
and keep that crop off the spot for a while. Phosphite drenches save
plants caught early.

- **Cause:** a daily chance while water, or a waterlogged block, lies
  within four blocks of the soil at its level or one below. That is the
  reach of water hydrating vanilla farmland, so the vanilla irrigation
  layout is exactly what these crops dislike.
- **Targets:** perennial berries, grapes, tea and coffee.
- **Spread:** through the soil to neighbors which can catch it.
- **Damage:** stalls growth.
- **Cure:** Root Tonic, or for free, cut the plant back to its first stage
  with shears or Scissors. It keeps its harvest count and lifetime but
  grows up again from the start, which costs a perennial its years of
  growth but not the seed. Pulling the plant instead spoils the soil,
  which turns to coarse dirt.
- **Look:** the brown `SICK` tint and droop.

## Blight

Trees only. Modeled on fire blight of apples and pears, where leaves and
shoots turn brown-black as if scorched, and on leaf blights in general.
Growers cut infected wood well below the damage, and spray copper.

- **Cause:** a daily chance while it rains on the tree.
- **Spread:** a scorched leaf scorches leaves within two blocks, more
  often in the rain. That includes leaves of other fruit trees.
- **Damage:** scorched leaves turn to pale oak leaves. They bear no fruit
  and do not count as daylit, which lowers the fruit chance.
- **Cure:** Blight Treatment on any part of the tree restores every leaf.
  For free, cut every pale leaf. One left behind keeps spreading.
  Shedding in fall drops pale leaves with the others.

## Bark beetles

Trees only. The bark beetle of fruit trees is the shothole borer
(*Scolytus rugulosus*). Beetles fly in late spring and summer, attack
bigger trees, and breed through stands of one species. Growers cut out
infested wood and keep the trees vigorous.

- **Cause:** a daily chance during late spring and summer, per healthy
  log, so bigger trees see more beetles.
- **Spread:** along the wood of the tree, and in flight to a tree of the
  same variety within 16 blocks. Mixed and spaced orchards contain it.
- **Damage:** infested logs turn into stripped logs. Everything beyond
  them starves: no fruit, no daylit leaves, no growth. A tree short of
  daylit leaves stops growing and fruiting altogether.
- **Cure:** Bark Spray on any part of the tree restores the wood. For
  free, cut the stripped logs and lose everything they carry. The soil
  log is never infested, so beetles never kill a tree outright.

Tree diseases live in the block materials, so they need no saved data.
`tree/TreeDiseases` checks once per growth day of real time outside leaf
shedding.

## Pollination

Not a pest, but the same kind of care. Some crops flower while they
fruit, and a harvest from unpollinated flowers is smaller. Blueberries
depend on bees, and many pitayas are pollinated by hand at night. Coffee
gains from bees. Grapes and tea mostly pollinate themselves. Pollinated
pineapples grow hard seeds, so they are left out.

- Loss without pollination: blueberry and pitaya 50%, raspberry,
  blackberry and gooseberry 30%, coffee 25%, grapes and tea 10%.
- A bee within 12 blocks pollinates a flowering plant for free.
- A Pollinator Brush pollinates by hand, with 32 uses.
- One pollination covers one harvest. `pollinated` is cleared with the
  fruit.

## Assignments by crop group

Every ground crop has pests except Midnight Dragonbloom, whose seed lore
says no pest touches it. Crops without a growing season run the pest check
whenever they grow, fruit or wait to be picked. Every fruit tree catches
blight and bark beetles. Glow berry vines and seaweed come later.

- Cabbage, lettuce, radish: bugs, rabbits.
- Cucumber, squash, pumpkin, melons: bugs, fungus, withering.
- Tomato, potato, eggplant, pepper: bugs, fungus, withering.
- Onion, garlic, leek: fungus.
- Carrot, parsnip, beet: bugs, rabbits.
- Wheat, oat, corn, rice: crows, fungus.
- Strawberry and bush berries: crows, fungus, rabbits on strawberries,
  root rot on bush berries.
- Grapes: crows, fungus, root rot.
- Tea, coffee: bugs, fungus, root rot. Coffee leaf rust is a famous real
  disease.
- Pineapple: bugs, fungus. Think mealybugs and heart rot.
- Pitaya: crows, fungus. Birds peck the ripe fruit and stem canker rots the
  plant.
- Mushrooms: bugs. Think fungus gnats. They need shade, so fungus would
  strike often and never fade without fungicide.
- Glowroot: bugs. Silverfish suit a cave plant. Fungus would never fade in
  the dark.
- Ethereal Chorus Fruit, Warpal Berry: bugs, which flee as endermites.
- Nether warts, Spicy Fig: bugs, which flee as magma cubes. Nether warts
  grow on soul sand, so withering would never leave them.

## Items and art

Mytems owns the items. `PESTICIDE`, `FUNGICIDE`, `ROOT_TONIC`,
`BLIGHT_TREATMENT` and `BARK_SPRAY` are `PlantSpray`s with eight uses, and
`POLLINATOR_BRUSH` one with 32. `WITHERED_CLIPPINGS`, `CROW_FEATHER` and
`BUG` are plain items. Their textures are placeholders. The seed shop
sells the sprays and the brush: the everyday sprays for rubies or one Emerald
Coin, the others for Emerald Coins.

The Farmer's Almanac, `FARMERS_ALMANAC`, is a book about the pests above:
causes, prevention and cures. Farming registers its behavior and owns the
text in `FarmersAlmanac`, so the book always opens with the current
content. The shop sells it for one ruby, in case a player loses theirs.

The resource pack bakes three damage variants of every crop texture:
mildew, chewed and nibbled. A hand-drawn `<model>_<variant>.png` next to
the crop texture replaces the generated one. The display selects a variant
by the first custom model data string, next to the tint color.

The markers and weeds need nothing from the pack. `PestMarker` displays the
`BUG` item and coarse dirt for the burrow. `Weed` displays vanilla blocks:
short dry grass, tall dry grass and a dead bush.

## Testing

`/farming pest <pest|clear|check>` infects or clears the targeted crop, or
runs its daily check now. On a tree it takes `blight`, `bark_beetles` or
`clear`. `crows` steals a ripe harvest. `/farming weed`
sprouts a weed on the targeted bare farmland. `/farming condition` takes an
optional variant to preview the textures.

## Open questions

- Rates and thresholds. These belong in a balance simulation.
- Whether birds take orchard fruit.
- What the Bug, the withered clippings and the crow feather are good for.
- Pests for glow berry vines and seaweed.
