package com.cavetale.farming;

import com.cavetale.core.command.AbstractCommand;
import com.cavetale.core.command.CommandArgCompleter;
import com.cavetale.core.command.CommandNode;
import com.cavetale.core.command.CommandWarn;
import com.cavetale.core.event.block.PlayerBlockAbilityQuery;
import com.cavetale.core.struct.Vec3i;
import com.cavetale.farming.crop.CropBlock;
import com.cavetale.farming.crop.CropPests;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.farming.crop.PlantWater;
import com.cavetale.farming.economy.SeedShop;
import com.cavetale.farming.economy.ShippingBin;
import com.cavetale.farming.economy.ShippingValue;
import com.cavetale.farming.inspection.PlantDebug;
import com.cavetale.farming.pest.Pest;
import com.cavetale.farming.pest.Weed;
import com.cavetale.farming.season.SeasonCalendar;
import com.cavetale.farming.season.SeasonCycle;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.segment.PlantSegments;
import com.cavetale.farming.tree.FruitTree;
import com.cavetale.farming.tree.FruitTreeRules;
import com.cavetale.mytems.block.BlockPlacements;
import com.cavetale.mytems.block.PlacedBlock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import static com.cavetale.farming.stats.FarmStats.stats;
import static com.cavetale.mytems.block.BlockRegistry.blockRegistry;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.*;

public final class FarmingCommand extends AbstractCommand<JavaPlugin> {
    private static final int MAX_PLANT_RADIUS = 16;
    private static final int UNTIL_RIPE = -1;
    private static final int MAX_TREE_STALL = 200;

    FarmingCommand(final JavaPlugin plugin) {
        super(plugin, "farming");
    }

    @Override
    protected void onEnable() {
        rootNode.addChild("lockgrowth").denyTabCompletion().description("Toggle decorative mode for the targeted plant")
            .playerCaller(this::lockGrowth);
        rootNode.addChild("condition").arguments("<condition> [variant]")
            .completers(CommandArgCompleter.enumLowerList(PlantCondition.class),
                        CommandArgCompleter.enumLowerList(PlantVariant.class))
            .description("Preview a condition on the targeted crop until its next check")
            .playerCaller(this::condition);
        rootNode.addChild("inspect").denyTabCompletion().description("Inspect the crop or tree you are looking at")
            .playerCaller(this::inspect);
        rootNode.addChild("cheatgrowth").arguments("[days] [radius]")
            .description("Advance a targeted plant or all plants within a radius of you")
            .playerCaller(this::cheatGrowth);
        rootNode.addChild("plant").arguments("<plant> [stage|days|ripe] [radius]")
            .completers(CommandArgCompleter.list(plantArguments()),
                        CommandArgCompleter.list(stageArguments()),
                        CommandArgCompleter.integer(i -> i > 0 && i <= MAX_PLANT_RADIUS))
            .description("Plant locked crops at a stage or a locked tree at an age, regardless of season and climate")
            .playerCaller(this::plant);
        rootNode.addChild("setstage").arguments("<stage|ripe> [radius]")
            .completers(CommandArgCompleter.list(stageArguments()),
                        CommandArgCompleter.integer(i -> i > 0 && i <= 64))
            .description("Lock the targeted crop, or all of its kind within a radius, at a growth stage")
            .playerCaller(this::setStage);
        rootNode.addChild("growtree").arguments("[days|ripe]")
            .completers(CommandArgCompleter.list("ripe", "30", "90", "180"))
            .description("Lock the targeted tree and grow it, regardless of season and climate")
            .playerCaller(this::growTree);
        rootNode.addChild("setwater").arguments("<dry|due|full>")
            .completers(CommandArgCompleter.list("dry", "due", "full"))
            .description("Dry out, end the current drink of, or fill the targeted plant")
            .playerCaller(this::setWater);
        rootNode.addChild("pest").arguments("<pest|clear|check>")
            .completers(CommandArgCompleter.list(pestArguments()))
            .description("Infect, clear or run the daily pest check of the targeted crop")
            .playerCaller(this::pest);
        rootNode.addChild("ship").denyTabCompletion().description("Pay the targeted shipping bin now")
            .playerCaller(this::ship);
        rootNode.addChild("weed").denyTabCompletion().description("Sprout a weed on the targeted bare farmland")
            .playerCaller(this::weed);
        rootNode.addChild("calendar").arguments("[next]")
            .completers(CommandArgCompleter.list("next"))
            .description("Show the planned farming year for this month or next month")
            .senderCaller(this::calendar);
        rootNode.addChild("seedshop").arguments("[player]")
            .completers(CommandArgCompleter.ONLINE_PLAYERS)
            .description("Open the seed shop for yourself or an online player")
            .senderCaller(this::seedShop);
        final List<String> windows = new ArrayList<>();
        for (final SeasonWindow window : SeasonWindow.values()) windows.add(window.name().toLowerCase(Locale.ROOT));
        final List<String> windowsAndAuto = new ArrayList<>(windows);
        windowsAndAuto.add("auto");
        final CommandNode seasonNode = rootNode.addChild("season").description("Farming season commands");
        seasonNode.addChild("get").denyTabCompletion()
            .description("Show the current farming season and when it changes")
            .senderCaller(this::getSeason);
        seasonNode.addChild("set").arguments("<window|auto>")
            .completers(CommandArgCompleter.list(windowsAndAuto))
            .description("Override the season until the next window or resume the calendar")
            .senderCaller(this::setSeason);
        seasonNode.addChild("fake").arguments("<window>")
            .completers(CommandArgCompleter.list(windows))
            .description("Hold one window until the month ends, then start the year in early spring")
            .senderCaller(this::fakeSeason);
        final CommandNode statsNode = rootNode.addChild("stats").description("Show a summary of the farming statistics")
            .senderCaller(this::showStats)
            // The caller turned completion of the subcommand off.
            .completers(CommandArgCompleter.list("export"));
        statsNode.addChild("export").denyTabCompletion()
            .description("Write all farming statistics to a zip file on the server")
            .senderCaller(this::exportStats);
    }

    private static void requireStats() {
        if (!stats().isEnabled()) throw new CommandWarn("Farming statistics are off. They need the SQL plugin.");
    }

    private void showStats(final CommandSender sender) {
        requireStats();
        stats().summarize(lines -> {
                if (lines == null) {
                    sender.sendMessage(text("Reading the statistics failed. See the server log.", RED));
                    return;
                }
                sender.sendMessage(text("Farming statistics", GREEN));
                for (final String line : lines) sender.sendMessage(text(line, GRAY));
            });
    }

    private void exportStats(final CommandSender sender) {
        requireStats();
        sender.sendMessage(text("Exporting the statistics...", YELLOW));
        stats().export(path -> sender.sendMessage(path == null
                                                  ? text("The export failed. See the server log.", RED)
                                                  : text("Exported to " + path, GREEN)));
    }

    private void getSeason(final CommandSender sender) {
        final Instant now = Instant.now();
        final SeasonCycle.Window current = Farming.seasons().current(now);
        if (current == null) throw new CommandWarn("Waiting for the authoritative farming season.");
        final SeasonWindow scheduled = Farming.seasons().scheduledSeason();
        final Duration remaining = Duration.between(now, current.endsAt());
        final String timeLeft = remaining.toMinutes() == 0
            ? "less than a minute"
            : remaining.toDays() + "d " + remaining.toHoursPart() + "h " + remaining.toMinutesPart() + "m";
        sender.sendMessage(textOfChildren(
                               text(current.season().getDisplayName(), GREEN),
                               text(" · " + timeLeft + " remaining", YELLOW),
                               text(" · " + Farming.seasons().nextSeason().getDisplayName() + " next", GRAY)));
        if (Farming.seasons().isFake()) {
            sender.sendMessage(text("Fake season until the month ends · Scheduled " + scheduled.getDisplayName()
                                    + " · /farming season set auto", GOLD));
        } else if (current.season() != scheduled) {
            sender.sendMessage(text("Test override · Scheduled " + scheduled.getDisplayName() + " · /farming season set auto", GOLD));
        }
    }

    private boolean calendar(final CommandSender sender, final String[] args) {
        if (args.length > 1 || (args.length == 1 && !args[0].equalsIgnoreCase("next"))) return false;
        final SeasonCycle cycle = Farming.seasons();
        if (cycle.current(Instant.now()) == null) throw new CommandWarn("Waiting for the authoritative farming season.");
        final SeasonCalendar calendar = cycle.calendar(args.length == 1);
        sender.sendMessage(text("Farming calendar · " + calendar.month(), GREEN));
        for (final SeasonWindow window : SeasonWindow.values()) {
            final int first = calendar.start(window).getDayOfMonth();
            final int last = calendar.end(window).getDayOfMonth();
            sender.sendMessage(text(first + "–" + last + " · " + window.getDisplayName(),
                                    args.length == 0 && window == cycle.scheduledSeason() ? YELLOW : GRAY));
        }
        return true;
    }

    private boolean seedShop(final CommandSender sender, final String[] args) {
        if (args.length > 1) return false;
        final Player target;
        if (args.length == 1) {
            target = CommandArgCompleter.requirePlayer(args[0]);
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            throw new CommandWarn("Name a player.");
        }
        if (!SeedShop.open(target)) throw new CommandWarn("Waiting for the authoritative farming season.");
        if (target != sender) sender.sendMessage(text("Opened the seed shop for " + target.getName(), YELLOW));
        return true;
    }

    private boolean setSeason(final CommandSender sender, final String[] args) {
        if (args.length != 1) return false;
        final SeasonWindow window = args[0].equalsIgnoreCase("auto") ? null : CommandArgCompleter.requireEnum(SeasonWindow.class, args[0]);
        final Instant now = Instant.now();
        try {
            Farming.setSeason(window, now);
        } catch (IllegalStateException error) {
            throw new CommandWarn(error.getMessage());
        }
        getSeason(sender);
        return true;
    }

    private boolean fakeSeason(final CommandSender sender, final String[] args) {
        if (args.length != 1) return false;
        final SeasonWindow window = CommandArgCompleter.requireEnum(SeasonWindow.class, args[0]);
        try {
            Farming.fakeSeason(window, Instant.now());
        } catch (IllegalStateException error) {
            throw new CommandWarn(error.getMessage());
        }
        getSeason(sender);
        return true;
    }

    private PlacedBlock targetPlant(final Player player) {
        final Location eye = player.getEyeLocation();
        final double reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE).getValue();
        final RayTraceResult hit = player.getWorld().rayTrace(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER,
                                                            false, 0.0, entity -> entity instanceof Interaction && PlantSegments.target(entity) != null);
        if (hit == null) throw new CommandWarn("Look at a plant or its support.");
        final PlacedBlock part = hit.getHitEntity() != null
            ? PlantSegments.target(hit.getHitEntity())
            : blockRegistry().getPlacements().findAt(hit.getHitBlock());
        if (part == null || !(part.type().behavior() instanceof PlantBehavior)) throw new CommandWarn("No plant here.");
        return part;
    }

    private boolean condition(final Player player, final String[] args) {
        if (args.length < 1 || args.length > 2) return false;
        final PlantCondition condition = CommandArgCompleter.requireEnum(PlantCondition.class, args[0]);
        final PlantVariant variant = args.length == 2 ? CommandArgCompleter.requireEnum(PlantVariant.class, args[1]) : PlantVariant.NORMAL;
        final Block root = targetPlant(player).root();
        if (root == null) throw new CommandWarn("Plant root is unavailable.");
        final PlacedBlock placement = PlacedBlock.at(root);
        final PlantBehavior plant = (PlantBehavior) placement.type().behavior();
        final boolean shown = variant == PlantVariant.NORMAL
            ? plant.showCondition(placement, condition)
            : plant.showCondition(placement, condition, variant);
        if (!shown) {
            throw new CommandWarn("This plant cannot show a condition yet.");
        }
        player.sendMessage(text("Condition set to " + condition.name().toLowerCase(Locale.ROOT) + ".", YELLOW));
        return true;
    }

    private static List<String> pestArguments() {
        final List<String> result = new ArrayList<>();
        for (final Pest pest : Pest.values()) result.add(pest.getKey());
        result.add("clear");
        result.add("check");
        return result;
    }

    private boolean pest(final Player player, final String[] args) {
        if (args.length != 1) return false;
        final Block block = targetPlant(player).root();
        if (block == null) throw new CommandWarn("Plant root is unavailable.");
        final PlacedBlock root = PlacedBlock.at(block);
        if (root.type().behavior() instanceof FruitTree tree) return treePest(player, tree, root, args[0]);
        if (!(root.type().behavior() instanceof CropBlock crop)) throw new CommandWarn("Only crops and trees get pests.");
        requireEntitiesLoaded(block);
        final Instant now = Instant.now();
        stats().markTest(root);
        switch (args[0]) {
        case "clear" -> {
            root.editTag(tag -> {
                    CropPests.setCondition(tag, null);
                    FarmingKeys.PEST_INCIDENT.remove(tag);
                    return true;
                });
            crop.refreshCondition(root, now);
        }
        case "check" -> CropPests.check(crop, root, now, true);
        case "crows" -> {
            if (!CropPests.steal(crop, root)) throw new CommandWarn("Crows only take a ripe harvest.");
        }
        default -> {
            final Pest pest = Pest.ofKey(args[0]);
            if (pest == null) throw new CommandWarn("Unknown pest: " + args[0]);
            CropPests.setPest(root, pest);
        }
        }
        final PlacedBlock after = PlacedBlock.at(block);
        if (after == null || after.type() != root.type()) {
            player.sendMessage(text("The plant died.", YELLOW));
            return true;
        }
        final Pest pest = CropPests.of(after.getTag());
        final Pest incident = CropPests.incident(after.getTag());
        player.sendMessage(text("Pest: " + (pest == null ? "none" : pest.getKey())
                                + (incident == null ? "" : " · Incident: " + incident.getKey()), YELLOW));
        return true;
    }

    private boolean treePest(final Player player, final FruitTree tree, final PlacedBlock root, final String arg) {
        final Pest pest = Pest.ofKey(arg);
        if (!arg.equals("clear") && pest != Pest.BLIGHT && pest != Pest.BARK_BEETLES) {
            throw new CommandWarn("Trees take blight, bark_beetles or clear.");
        }
        final String error = tree.forcePest(root, pest, arg.equals("clear"));
        if (error != null) throw new CommandWarn(error);
        stats().markTest(root);
        player.sendMessage(text(arg.equals("clear") ? "Tree cured." : "Tree caught " + pest.getKey() + ".", YELLOW));
        return true;
    }

    private void weed(final Player player) {
        final Block block = player.getTargetBlockExact((int) Math.ceil(player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE).getValue()));
        if (block == null || !Weed.canGrowOn(block)) throw new CommandWarn("Look at bare farmland.");
        if (!Farming.farming().getWeed().sprout(block, Instant.now())) throw new CommandWarn("The weed did not sprout.");
        player.sendMessage(text("A weed sprouted.", YELLOW));
    }

    private void ship(final Player player) {
        final Block block = player.getTargetBlockExact((int) Math.ceil(player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE).getValue()));
        final PlacedBlock placement = block != null ? PlacedBlock.at(block) : null;
        if (!ShippingBin.isBin(placement)) throw new CommandWarn("Look at a shipping bin.");
        final ShippingValue.Payment payment = Farming.farming().getShippingBin().payNow(placement);
        player.sendMessage(payment == null
                           ? text("Nothing in the bin sells.", YELLOW)
                           : textOfChildren(text("Paid ", YELLOW), ShippingBin.describe(payment)));
    }

    private void lockGrowth(final Player player) {
        final PlacedBlock part = targetPlant(player);
        final Block root = part.root();
        if (root == null) throw new CommandWarn("Plant root is unavailable.");
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, root)
            || (!root.equals(part.block()) && !PlayerBlockAbilityQuery.Action.BUILD.query(player, part.block()))) {
            throw new CommandWarn("You cannot edit this plant.");
        }
        final boolean locked = GrowthLock.toggle(root);
        stats().markTest(PlacedBlock.at(root));
        player.sendMessage(locked
                           ? text("Growth locked. Breaking this plant drops nothing.", YELLOW)
                           : text("Growth unlocked.", GREEN));
    }

    private void inspect(final Player player) {
        final PlacedBlock part = targetPlant(player);
        final PlantDebug debug = ((PlantBehavior) part.type().behavior()).debug(part, Instant.now());
        final Block root = part.root();
        if (root != null && GrowthLock.isLocked(root)) debug.note("Growth locked. Breaking this plant drops nothing.");
        for (final Component line : debug.lines()) player.sendMessage(line);
    }

    private boolean cheatGrowth(final Player player, final String[] args) {
        if (args.length > 2) return false;
        final int days = args.length >= 1 ? CommandArgCompleter.requireInt(args[0], i -> i > 0 && i <= 365) : 1;
        final List<PlacedBlock> roots;
        final BlockPlacements placements = blockRegistry().getPlacements();
        if (args.length == 2) {
            final int radius = CommandArgCompleter.requireInt(args[1], i -> i > 0 && i <= 64);
            roots = growthRoots(player.getLocation().getBlock(), radius, placements);
            if (roots.isEmpty()) throw new CommandWarn("No loaded plants within " + radius + " blocks");
            roots.removeIf(root -> GrowthLock.isLocked(root.block()));
            if (roots.isEmpty()) throw new CommandWarn("All plants in range are locked.");
        } else {
            final PlacedBlock part = targetPlant(player);
            final Block root = part.root();
            if (root == null) throw new CommandWarn("Plant root is unavailable");
            if (GrowthLock.isLocked(root)) throw new CommandWarn("Plant growth is locked.");
            requireEntitiesLoaded(root);
            roots = List.of(placements.findAt(root));
        }
        if (roots.stream().allMatch(root -> ((PlantBehavior) root.type().behavior()).needsSeason())
            && Farming.seasons().current(Instant.now()) == null) {
            throw new CommandWarn("Waiting for the authoritative farming season.");
        }
        roots.forEach(stats()::markTest);
        player.sendMessage(text("Advancing " + roots.size() + " plant(s) by " + days + " growth day(s).", YELLOW));
        new BukkitRunnable() {
            private int day;
            private int cursor;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }
                final Instant now = Instant.now();
                final int end = Math.min(cursor + 64, roots.size());
                for (; cursor < end; cursor += 1) {
                    final PlacedBlock placement = roots.get(cursor);
                    final Block block = placement.block();
                    if (block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                        && block.getChunk().isEntitiesLoaded() && placements.findAt(block) == placement) {
                        ((PlantBehavior) placement.type().behavior()).cheatGrowth(placement, now);
                    }
                }
                if (cursor < roots.size()) return;
                cursor = 0;
                day += 1;
                if (day >= days) {
                    player.sendMessage(text("Growth test finished.", YELLOW));
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 2L);
        return true;
    }

    private static List<String> plantArguments() {
        final List<String> result = new ArrayList<>();
        for (final PlantVariety variety : PlantVariety.values()) {
            if (variety.getRules() instanceof CropRules || variety.getRules() instanceof FruitTreeRules) result.add(variety.name().toLowerCase(Locale.ROOT));
        }
        return result;
    }

    private static List<String> stageArguments() {
        int count = 0;
        for (final PlantVariety variety : PlantVariety.values()) count = Math.max(count, variety.getCropModels().size());
        final List<String> result = new ArrayList<>();
        result.add("ripe");
        for (int i = 1; i <= count; i += 1) result.add("" + i);
        return result;
    }

    /** Stages count from 1 like in the inspection. Return the index. */
    private static int requireStage(final CropBlock crop, final String arg) {
        final int count = crop.getStages().size();
        if (arg.equals("ripe")) return count - 1;
        final int stage = CommandArgCompleter.requireInt(arg);
        if (stage < 1 || stage > count) {
            throw new CommandWarn(crop.getVariety().getDisplayName() + " has stages 1 to " + count + ".");
        }
        return stage - 1;
    }

    private boolean plant(final Player player, final String[] args) {
        if (args.length < 1 || args.length > 3) return false;
        final PlantVariety variety = PlantVariety.find(args[0]);
        final PlantBehavior plant = variety == null ? null : Farming.farming().getPlant(variety);
        if (plant instanceof FruitTree tree) return plantTree(player, tree, args);
        if (!(plant instanceof CropBlock crop)) throw new CommandWarn("Not a crop or tree: " + args[0]);
        final int stage = args.length >= 2 ? requireStage(crop, args[1]) : 0;
        final int radius = args.length == 3 ? CommandArgCompleter.requireInt(args[2], i -> i > 0 && i <= MAX_PLANT_RADIUS) : 0;
        final Block center = requireSoil(player);
        int count = 0;
        String error = null;
        for (int dz = -radius; dz <= radius; dz += 1) {
            for (int dx = -radius; dx <= radius; dx += 1) {
                if (dx * dx + dz * dz > radius * radius) continue;
                if (!center.getWorld().isChunkLoaded((center.getX() + dx) >> 4, (center.getZ() + dz) >> 4)) continue;
                final Block soil = center.getRelative(dx, 0, dz);
                final String problem = PlayerBlockAbilityQuery.Action.BUILD.query(player, soil)
                    ? crop.plantDecoration(soil, stage)
                    : "You cannot build here.";
                if (problem == null) {
                    count += 1;
                } else if (dx == 0 && dz == 0) {
                    error = problem;
                }
            }
        }
        if (count == 0) throw new CommandWarn(error);
        player.sendMessage(text("Planted and locked " + count + " " + variety.getDisplayName() + " at stage " + (stage + 1) + ".", YELLOW));
        return true;
    }

    private static Block requireSoil(final Player player) {
        final Block block = player.getTargetBlockExact((int) Math.ceil(player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE).getValue()));
        if (block == null) throw new CommandWarn("Look at the soil.");
        return block;
    }

    private boolean plantTree(final Player player, final FruitTree tree, final String[] args) {
        if (args.length > 2) throw new CommandWarn("Trees are planted one at a time.");
        final int days = args.length == 2 ? requireTreeDays(args[1]) : 0;
        final Block soil = requireSoil(player);
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, soil)) throw new CommandWarn("You cannot build here.");
        final String error = tree.plantDecoration(soil);
        if (error != null) throw new CommandWarn(error);
        if (days == 0) {
            player.sendMessage(text("Planted a locked tree seed. Grow it with /farming growtree.", YELLOW));
        } else {
            startTreeGrowth(player, tree, PlacedBlock.at(soil), days);
        }
        return true;
    }

    private boolean growTree(final Player player, final String[] args) {
        if (args.length > 1) return false;
        final int days = args.length == 1 ? requireTreeDays(args[0]) : UNTIL_RIPE;
        final Block root = targetPlant(player).root();
        if (root == null) throw new CommandWarn("Plant root is unavailable.");
        final PlacedBlock placement = PlacedBlock.at(root);
        if (!(placement.type().behavior() instanceof FruitTree tree)) throw new CommandWarn("This is not a tree.");
        if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, root)) throw new CommandWarn("You cannot edit this plant.");
        requireEntitiesLoaded(root);
        startTreeGrowth(player, tree, placement, days);
        return true;
    }

    private static int requireTreeDays(final String arg) {
        return arg.equals("ripe") ? UNTIL_RIPE : CommandArgCompleter.requireInt(arg, i -> i > 0 && i <= 365);
    }

    /** Grow one day per tick so that light can catch up with the new leaves. */
    private void startTreeGrowth(final Player player, final FruitTree tree, final PlacedBlock root, final int days) {
        player.sendMessage(text("Growing the tree. It stays locked.", YELLOW));
        stats().markTest(root);
        new BukkitRunnable() {
            private int day;
            private int lastAge = -1;
            private int stalled;

            @Override
            public void run() {
                final Block block = root.block();
                if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) || PlacedBlock.at(block) != root) {
                    finish("The tree is gone or unloaded.");
                    return;
                }
                final boolean full = tree.growDecoration(root, Instant.now());
                day += 1;
                if (days == UNTIL_RIPE ? full : day >= days) {
                    finish(full ? "The tree is grown and full of fruit." : "The tree has grown " + days + " day(s).");
                    return;
                }
                final int age = FarmingKeys.AGE.getInt(root.getTag(), 0);
                stalled = age == lastAge ? stalled + 1 : 0;
                lastAge = age;
                // A mature tree keeps its age while it fills up with fruit.
                if (stalled < MAX_TREE_STALL) return;
                finish(tree.isMature(block, root.getTag())
                       ? "The tree is grown but could not fill up with fruit."
                       : "The tree stopped growing. It needs daylight, room for its crown and dirt for its roots.");
            }

            private void finish(final String message) {
                player.sendMessage(text(message, YELLOW));
                cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private boolean setStage(final Player player, final String[] args) {
        if (args.length < 1 || args.length > 2) return false;
        final Block target = targetPlant(player).root();
        if (target == null) throw new CommandWarn("Plant root is unavailable.");
        final PlacedBlock targetRoot = PlacedBlock.at(target);
        if (!(targetRoot.type().behavior() instanceof CropBlock crop)) {
            throw new CommandWarn("Only crops have stages. Trees use /farming growtree.");
        }
        final int stage = requireStage(crop, args[0]);
        final List<PlacedBlock> roots;
        if (args.length == 2) {
            final int radius = CommandArgCompleter.requireInt(args[1], i -> i > 0 && i <= 64);
            roots = growthRoots(target, radius, blockRegistry().getPlacements());
            roots.removeIf(root -> root.type() != targetRoot.type());
        } else {
            roots = List.of(targetRoot);
        }
        int count = 0;
        for (final PlacedBlock root : roots) {
            if (!PlayerBlockAbilityQuery.Action.BUILD.query(player, root.block()) || !crop.setDecorativeStage(root, stage)) continue;
            stats().markTest(root);
            count += 1;
        }
        if (count == 0) throw new CommandWarn("There is no room for this stage, or you cannot build here.");
        player.sendMessage(text("Locked " + count + " " + crop.getVariety().getDisplayName() + " at stage " + (stage + 1) + ".", YELLOW));
        return true;
    }

    private static List<PlacedBlock> growthRoots(final Block center, final int radius, final BlockPlacements placements) {
        final World world = center.getWorld();
        final List<PlacedBlock> result = new ArrayList<>();
        for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z += 1) {
            for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x += 1) {
                if (!world.isChunkLoaded(x, z)) continue;
                placements.forEachPlacement(world.getChunkAt(x, z), placement -> {
                        final Block block = placement.block();
                        if (!(placement.type().behavior() instanceof PlantBehavior)) return;
                        final long dx = (long) block.getX() - center.getX();
                        final long dy = (long) block.getY() - center.getY();
                        final long dz = (long) block.getZ() - center.getZ();
                        if (dx * dx + dy * dy + dz * dz <= radius * radius && block.equals(placement.root())) {
                            result.add(placement);
                        }
                    });
            }
        }
        return result;
    }

    private static void requireEntitiesLoaded(final Block block) {
        if (!block.getChunk().isEntitiesLoaded()) {
            throw new CommandWarn("Chunk entities are still loading at " + Vec3i.of(block));
        }
    }

    private boolean setWater(final Player player, final String[] args) {
        if (args.length != 1) return false;
        final String mode = args[0];
        if (!List.of("dry", "due", "full").contains(mode)) throw new CommandWarn("Unknown water mode: " + mode);
        final Block block = targetPlant(player).root();
        if (block == null) throw new CommandWarn("Plant root is unavailable.");
        final PlacedBlock root = PlacedBlock.at(block);
        if (GrowthLock.isLocked(root)) throw new CommandWarn("Plant growth is locked.");
        final PlantBehavior plant = (PlantBehavior) root.type().behavior();
        final Instant now = Instant.now();
        final int days = plant.wateringDays(root, now);
        if (days == 0) throw new CommandWarn("This plant needs no water right now.");
        stats().markTest(root);
        root.editTag(tag -> {
                switch (mode) {
                case "dry" -> {
                    FarmingKeys.HYDRATED.remove(tag);
                    FarmingKeys.NO_WATER_RESERVE.remove(tag);
                    PlantWater.setWater(block, tag, false);
                }
                // The plant drinks from the soil on its next check if there is water.
                case "due" -> FarmingKeys.LAST_DRINK.setInstant(tag, now.minus(PlantWater.drinkInterval(days)));
                default -> {
                    PlantWater.hydrate(tag, now);
                    PlantWater.setWater(block, tag, true);
                }
                }
                return true;
            });
        plant.refreshCondition(root, now);
        player.sendMessage(text("Water set to " + mode + ". Dry in "
                                + PlantWater.timeUntilDry(block.getBlockData(), root.getTag(), days, now).toMinutes() + " minutes.", YELLOW));
        return true;
    }
}
