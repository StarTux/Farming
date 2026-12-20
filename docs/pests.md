# Pests and diseases

Ground crops implement everything below. Trees, glow berry vines and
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

- **Cause:** crowding, shade and long rain. Weeds nearby raise the risk.
  Extension advice against mildew is spacing, staking and weed control
  ([Minnesota](https://extension.umn.edu/diseases/powdery-mildew-cucurbits),
  [UMass](https://www.umass.edu/agriculture-food-environment/vegetable/fact-sheets/cucurbits-powdery-mildew)).
- **Spread:** to crowded neighbors of any crop that can catch it.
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

## Assignments by crop group

Every ground crop has pests except Midnight Dragonbloom, whose seed lore
says no pest touches it. Crops without a growing season run the pest check
whenever they grow, fruit or wait to be picked. Glow berry vines, seaweed
and trees come later.

- Cabbage, lettuce, radish: bugs, rabbits.
- Cucumber, squash, pumpkin, melons: bugs, fungus, withering.
- Tomato, potato, eggplant, pepper: bugs, fungus, withering.
- Onion, garlic, leek: fungus.
- Carrot, parsnip, beet: bugs, rabbits.
- Wheat, oat, corn, rice: crows, fungus.
- Strawberry and bush berries: crows, fungus, rabbits on strawberries.
- Grapes: crows, fungus.
- Tea, coffee: bugs, fungus. Coffee leaf rust is a famous real disease.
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

Mytems owns the items. `PESTICIDE` and `FUNGICIDE` are `PlantSpray`s with
eight uses. `WITHERED_CLIPPINGS`, `CROW_FEATHER` and `BUG` are plain items. Their
textures are placeholders. A merchant at spawn will sell the sprays, from
another plugin.

The resource pack bakes three damage variants of every crop texture:
mildew, chewed and nibbled. A hand-drawn `<model>_<variant>.png` next to
the crop texture replaces the generated one. The display selects a variant
by the first custom model data string, next to the tint color.

The markers and weeds need nothing from the pack. `PestMarker` displays the
`BUG` item and coarse dirt for the burrow. `Weed` displays vanilla blocks:
short dry grass, tall dry grass and a dead bush.

## Testing

`/farming pest <pest|clear|check>` infects or clears the targeted crop, or
runs its daily check now. `crows` steals a ripe harvest. `/farming weed`
sprouts a weed on the targeted bare farmland. `/farming condition` takes an
optional variant to preview the textures.

## Open questions

- Rates and thresholds. These belong in a balance simulation.
- Whether trees get problems, and whether birds take orchard fruit.
- What the Bug, the withered clippings and the crow feather are good for.
- Pests for glow berry vines and seaweed.
