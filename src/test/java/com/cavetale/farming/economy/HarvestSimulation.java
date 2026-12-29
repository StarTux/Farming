package com.cavetale.farming.economy;

import com.cavetale.farming.Climate;
import com.cavetale.farming.FarmingKeys;
import com.cavetale.farming.FarmingTestData;
import com.cavetale.farming.GrowthClock;
import com.cavetale.farming.HarvestYield;
import com.cavetale.farming.PlantRules;
import com.cavetale.farming.PlantVariety;
import com.cavetale.farming.crop.CropPhase;
import com.cavetale.farming.crop.CropProgress;
import com.cavetale.farming.crop.CropRules;
import com.cavetale.farming.crop.FarmlandRules;
import com.cavetale.farming.crop.PlantWater;
import com.cavetale.farming.crop.SeasonalCropRules;
import com.cavetale.farming.fruiting.FruitTimer;
import com.cavetale.farming.season.GrowingSeason;
import com.cavetale.farming.season.SeasonWindow;
import com.cavetale.farming.segment.GlowBerryRules;
import com.cavetale.farming.segment.SeaweedRules;
import com.cavetale.farming.tree.FruitTreeProfile;
import com.cavetale.farming.tree.FruitTreeRules;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * How much one planting yields for a player who visits once a day,
 * or on some days of the week,
 * for a fixed number of hours, refills dry soil whenever possible and
 * picks everything as soon as it is ripe. Ground crops replay the
 * order of CropTick with the real progress, clock and water code.
 * Trees, seaweed and glow berries use simpler estimates. Rain, pests,
 * light, obstructions and travel are ignored.
 */
public final class HarvestSimulation {
    /** Minutes in a real day and in a farming year of 30 days. */
    static final int DAY = 24 * 60;
    static final int YEAR = 30 * DAY;
    /** Window lengths in days, from Early Spring. */
    static final int[] WINDOW_DAYS = {2, 3, 2, 3, 2, 3, 2, 3, 2, 3, 2, 3};
    /** The daily visit starts at this minute of the day. */
    static final int VISIT_START = 18 * 60;
    /** Years counted after the first harvest of a plant without an end. */
    public static final int HORIZON_YEARS = 2;
    /** Annuals and first harvests are given this long before they count as failed. */
    static final int GIVE_UP_YEARS = 3;
    static final int GROWTH_MINUTES = (int) GrowthClock.DAY.toMinutes();
    /** Chance of a tree fruit attempt with plenty of free sites. */
    static final double TREE_FRUIT_CHANCE = 0.5;
    static final int FIRST_LOG_DAY = 14;
    static final int TREE_WATERING_DAYS = 3;

    /**
     * Days count from planting. A negative first harvest means the
     * plant never produced. Span ends at the last counted harvest or
     * the end of the horizon.
     */
    public record Result(double firstHarvestDays, int harvests, double items, double spanDays, int refills, String note,
                         List<Double> harvestDays) {
        public boolean viable() {
            return firstHarvestDays >= 0 && items > 0;
        }

        /** Days from planting until the given share of all items is picked. */
        public double daysUntilShare(final double share) {
            if (!viable()) return -1;
            final int index = Math.max(0, (int) Math.ceil(share * harvestDays.size()) - 1);
            return harvestDays.get(Math.min(index, harvestDays.size() - 1));
        }
    }

    /** Days visited in a week, by their number from 4 to 7. No more than two days in a row are missed. */
    private static final Map<Integer, String> WEEKS = Map.of(4, "1101100", 5, "1111100", 6, "1111110", 7, "1111111");
    private final int visitMinutes;
    private final String week;
    private final int weekShift;

    public HarvestSimulation(final double visitHours) {
        this(visitHours, 7, 0);
    }

    /**
     * A player who misses days. Only ground crops take missed days into
     * account.
     *
     * @param daysPerWeek Days with a visit, from 4 to 7.
     * @param weekShift Days into the week on which the first year starts.
     */
    public HarvestSimulation(final double visitHours, final int daysPerWeek, final int weekShift) {
        this.visitMinutes = (int) Math.round(visitHours * 60);
        this.week = WEEKS.get(daysPerWeek);
        this.weekShift = weekShift;
    }

    public Result run(final PlantVariety variety) {
        final PlantRules rules = variety.getRules();
        if (rules instanceof SeasonalCropRules seasonal) return crop(seasonal, seasonal.growingSeason());
        if (rules instanceof CropRules cropRules) return crop(cropRules, null);
        if (rules instanceof FruitTreeRules tree) return tree(tree);
        if (rules instanceof SeaweedRules seaweed) return seaweed(seaweed);
        if (rules instanceof GlowBerryRules glowBerry) return glowBerry(glowBerry);
        throw new IllegalArgumentException(variety.name());
    }

    static SeasonWindow windowAt(final long minute) {
        long rest = Math.floorMod(minute, YEAR);
        for (int i = 0; i < WINDOW_DAYS.length; i += 1) {
            final long length = (long) WINDOW_DAYS[i] * DAY;
            if (rest < length) return SeasonWindow.values()[i];
            rest -= length;
        }
        throw new IllegalStateException();
    }

    static long windowStart(final long minute) {
        long start = Math.floorDiv(minute, YEAR) * YEAR;
        for (int i = 0; i < WINDOW_DAYS.length; i += 1) {
            final long length = (long) WINDOW_DAYS[i] * DAY;
            if (minute < start + length) return start;
            start += length;
        }
        throw new IllegalStateException();
    }

    /** Planting starts with the first day of the local growing season, or Early Spring if it is year-round. */
    static long plantingMinute(final GrowingSeason season, final Climate climate) {
        if (season == null) return VISIT_START;
        for (long minute = 0; minute < YEAR; minute += DAY) {
            final SeasonWindow window = windowAt(minute);
            if (season.allows(climate, window) && !season.allows(climate, window.previous())) return minute + VISIT_START;
        }
        return VISIT_START;
    }

    /** Count full farming years from the first harvest. */
    static long horizonEnd(final long firstHarvest) {
        return firstHarvest + (long) HORIZON_YEARS * YEAR;
    }

    boolean online(final long minute) {
        final long day = Math.floorDiv(minute - VISIT_START, (long) DAY) + weekShift;
        if (week.charAt((int) Math.floorMod(day, (long) week.length())) == '0') return false;
        final long time = Math.floorMod(minute, DAY);
        return Math.floorMod(time - VISIT_START, DAY) < visitMinutes;
    }

    static Instant instant(final long minute) {
        return Instant.ofEpochSecond(minute * 60);
    }

    static double average(final HarvestYield yield) {
        return (yield.min() + yield.max()) * 0.5;
    }

    /** Ground crops, with or without a growing season. */
    private Result crop(final CropRules rules, final GrowingSeason season) {
        final SeasonalCropRules seasonal = rules instanceof SeasonalCropRules it ? it : null;
        final Climate climate = season != null ? season.favoriteClimate() : Climate.TEMPERATE;
        final PersistentDataContainer tag = FarmingTestData.tag();
        final long planted = plantingMinute(season, climate);
        // Regrowing plants without a season or with a lifetime keep producing past the first year.
        final boolean endless = rules.doesRegrow()
            && (seasonal == null || seasonal.lifetime().maxDormancies() > 0 || rules.maxHarvests() == Integer.MAX_VALUE);
        final long giveUp = planted + (long) GIVE_UP_YEARS * YEAR;
        long end = seasonal != null && !endless ? planted + YEAR : giveUp;
        final List<Double> times = new ArrayList<>();
        double first = -1;
        double items = 0;
        int harvests = 0;
        int refills = 0;
        long last = planted;
        boolean wasOnline = false;
        if (seasonal != null && seasonal.needsWater()) {
            FarmingKeys.WATERED.setBoolean(tag, true);
            refills += 1;
        }
        for (long minute = planted; minute < end; minute += 1) {
            final boolean online = online(minute);
            if (!online) {
                wasOnline = false;
                continue;
            }
            final Instant now = instant(minute);
            final SeasonWindow window = windowAt(minute);
            if (expired(seasonal, tag, climate, window)) break;
            if (!wasOnline) {
                // Catch up after the chunk loads, one growth day per rotation.
                for (int i = 0; i < 100; i += 1) {
                    final long before = FarmingKeys.GROWTH_START.getLong(tag, 0);
                    tick(rules, seasonal, tag, climate, window, minute, now);
                    if (FarmingKeys.GROWTH_START.getLong(tag, 0) == before) break;
                }
                wasOnline = true;
            } else {
                tick(rules, seasonal, tag, climate, window, minute, now);
            }
            final CropProgress progress = new CropProgress(rules, tag);
            if (progress.phase(climate, window) == CropPhase.RIPE) {
                harvests += 1;
                items += average(rules.yield());
                times.add((minute - planted) / (double) DAY);
                last = minute;
                if (first < 0) {
                    first = (minute - planted) / (double) DAY;
                    if (endless) end = horizonEnd(minute);
                }
                if (!progress.survivesHarvest()) break;
                progress.harvest();
            }
            final int water = progress.wateringDays(progress.phase(climate, window));
            if (water > 0 && !FarmingKeys.WATERED.getBoolean(tag)) {
                FarmingKeys.WATERED.setBoolean(tag, true);
                refills += 1;
            }
        }
        final double span = (endless && first >= 0 ? end - planted : last - planted) / (double) DAY;
        return new Result(first, harvests, items, span, refills, "", times);
    }

    private static boolean expired(final SeasonalCropRules seasonal, final PersistentDataContainer tag,
                                   final Climate climate, final SeasonWindow window) {
        return seasonal != null && seasonal.lifetime().limitedPerennial()
            && !seasonal.lifetime().canSurviveDormancy(FarmingKeys.DORMANCIES.getInt(tag, 0))
            && !seasonal.canGrow(climate, window);
    }

    /** Mirrors CropTick.update for a loaded crop with daylight and no pests. */
    private static void tick(final CropRules rules, final SeasonalCropRules seasonal, final PersistentDataContainer tag,
                             final Climate climate, final SeasonWindow window, final long minute, final Instant now) {
        final CropProgress progress = new CropProgress(rules, tag);
        if (seasonal == null) {
            advance(progress, null, null, now);
            return;
        }
        final boolean hibernating = FarmingKeys.HIBERNATING.getBoolean(tag);
        if (!seasonal.canGrow(climate, window)) {
            if (hibernating) return;
            FarmingKeys.HIBERNATING.setBoolean(tag, true);
            progress.enterDormancy();
            return;
        }
        final long start = instant(windowStart(minute)).toEpochMilli();
        final boolean changed = start != FarmingKeys.LAST_SEASON_CHECK.getLong(tag, -1);
        if (hibernating) {
            if (seasonal.lifetime().limitedPerennial()) {
                FarmingKeys.DORMANCIES.setInt(tag, FarmingKeys.DORMANCIES.getInt(tag, 0) + 1);
            }
            FarmingKeys.HIBERNATING.remove(tag);
            progress.enterDormancy();
        } else if (changed && progress.mature() && rules.doesRegrow() && !progress.inProductionSeason(climate, window)) {
            progress.clearFruit();
        }
        if (changed) FarmingKeys.LAST_SEASON_CHECK.setLong(tag, start);
        advance(progress, climate, window, now);
    }

    private static void advance(final CropProgress progress, final Climate climate, final SeasonWindow window, final Instant now) {
        final PersistentDataContainer tag = progress.tag();
        final CropPhase phase = progress.phase(climate, window);
        if (!phase.active()) {
            FarmingKeys.GROWTH_START.remove(tag);
            return;
        }
        final int water = progress.wateringDays(phase);
        final boolean ready = GrowthClock.due(tag, now) && hasSupplies(tag, water);
        final boolean grew = ready && (water == 0 || PlantWater.coversDay(tag, water));
        if (grew) {
            progress.advance();
            FarmingKeys.GROWTH_START.setInstant(tag, GrowthClock.advance(tag, now));
        }
        final CropPhase next = grew ? progress.phase(climate, window) : phase;
        if (!next.active()) {
            FarmingKeys.GROWTH_START.remove(tag);
            return;
        }
        final int nextWater = progress.wateringDays(next);
        final Instant through = grew ? FarmingKeys.GROWTH_START.getInstant(tag) : now;
        final PlantWater.DrinkResult drink = nextWater > 0
            ? PlantWater.drink(null, null, tag, through, now, nextWater, false)
            : PlantWater.DrinkResult.UNCHANGED;
        if (!hasSupplies(tag, nextWater)) {
            FarmingKeys.GROWTH_START.remove(tag);
            return;
        }
        if (!FarmingKeys.GROWTH_START.has(tag) || (!grew && (ready || drink == PlantWater.DrinkResult.DRANK))) {
            FarmingKeys.GROWTH_START.setInstant(tag, now);
        }
    }

    private static boolean hasSupplies(final PersistentDataContainer tag, final int water) {
        return water == 0 || FarmingKeys.HYDRATED.getBoolean(tag);
    }

    /**
     * The sapling drinks like a crop until its trunk appears. Then
     * every in-season growth day counts, since daily visits catch up
     * a full day. A bearing tree saves up fruit attempts for a day like FruitTimer.
     */
    private Result tree(final FruitTreeRules rules) {
        final GrowingSeason season = rules.tree().growingSeason();
        final Climate climate = season.favoriteClimate();
        final FarmlandRules sapling = new FarmlandRules(season, TREE_WATERING_DAYS, FIRST_LOG_DAY, new HarvestYield(1, 1));
        final Result seedling = crop(sapling, season);
        if (!seedling.viable()) return new Result(-1, 0, 0, 0, seedling.refills(), "sapling never grew a trunk", List.of());
        final long planted = plantingMinute(season, climate);
        final double amount = rules.profile().shape() == FruitTreeProfile.Shape.BANANA ? 4.0 : 1.0;
        long minute = planted + Math.round(seedling.firstHarvestDays() * DAY);
        int growth = FIRST_LOG_DAY;
        int counter = 0;
        while (growth < rules.tree().bearingAgeDays() && minute < planted + (long) GIVE_UP_YEARS * YEAR) {
            if (rules.tree().canGrow(climate, windowAt(minute)) && ++counter == GROWTH_MINUTES) {
                growth += 1;
                counter = 0;
            }
            minute += 1;
        }
        if (growth < rules.tree().bearingAgeDays()) return new Result(-1, 0, 0, 0, seedling.refills(), "never bears", List.of());
        final List<Double> times = new ArrayList<>();
        double first = -1;
        double items = 0;
        int harvests = 0;
        final long bearing = minute;
        long end = planted + (long) (GIVE_UP_YEARS + HORIZON_YEARS) * YEAR;
        final long interval = DAY / FruitTimer.TREE_ATTEMPTS_PER_DAY;
        long next = minute + interval;
        for (; minute < end; minute += 1) {
            if (!online(minute) || !rules.canRipen(climate, windowAt(minute)) || minute < next) continue;
            next = Math.max(next, minute - DAY + interval) + interval;
            items += TREE_FRUIT_CHANCE * amount;
            harvests += 1;
            times.add((minute - planted) / (double) DAY);
            if (first < 0) {
                first = (minute - planted) / (double) DAY;
                end = horizonEnd(minute);
            }
        }
        final String note = String.format("bears after %.1f days", (bearing - planted) / (double) DAY);
        return new Result(first, harvests, items, first < 0 ? 0 : (end - planted) / (double) DAY, seedling.refills(), note, times);
    }

    /** Each season adds up to the maximum segments, cut daily above the base. */
    private Result seaweed(final SeaweedRules rules) {
        final GrowingSeason season = rules.growingSeason();
        final Climate climate = season.favoriteClimate();
        final long planted = plantingMinute(season, climate);
        long end = planted + (long) GIVE_UP_YEARS * YEAR;
        final List<Double> times = new ArrayList<>();
        double first = -1;
        double items = 0;
        int harvests = 0;
        int produced = 0;
        int days = 0;
        int counter = 0;
        boolean inSeason = true;
        for (long minute = planted; minute < end; minute += 1) {
            final boolean allowed = season.allows(climate, windowAt(minute));
            if (!allowed) {
                if (inSeason) {
                    produced = 0;
                    days = 0;
                }
                inSeason = false;
                continue;
            }
            inSeason = true;
            if (produced < rules.maxSegments() && ++counter == GROWTH_MINUTES) {
                counter = 0;
                days += 1;
                if (days >= (produced == 0 ? rules.firstDays() : rules.segmentDays())) {
                    days = 0;
                    produced += 1;
                    // The base stays. Every later segment is cut on the next visit.
                    if (produced > 1) {
                        items += 1;
                        harvests += 1;
                        times.add((minute - planted) / (double) DAY);
                        if (first < 0) {
                            first = (minute - planted) / (double) DAY;
                            end = horizonEnd(minute);
                        }
                    }
                }
            }
        }
        return new Result(first, harvests, items, first < 0 ? 0 : (end - planted) / (double) DAY, 0, "segments, cut daily", times);
    }

    /** A grown vine rolls for one berry per online hour. Rough estimate. */
    private Result glowBerry(final GlowBerryRules rules) {
        final double chance = (rules.length() - 1) * rules.chancePerSegment() / 100.0;
        final double perDay = chance * visitMinutes / 60.0;
        final double first = 1.0;
        final double span = first + HORIZON_YEARS * YEAR / (double) DAY;
        final List<Double> times = new ArrayList<>();
        for (double day = first; day < span; day += 1) times.add(day);
        return new Result(first, times.size(), perDay * times.size(), span, 0, "rough estimate", times);
    }
}
