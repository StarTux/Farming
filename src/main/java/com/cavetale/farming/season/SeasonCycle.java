package com.cavetale.farming.season;

import java.time.Instant;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

public final class SeasonCycle {
    public record Window(SeasonWindow season, Instant startsAt, Instant endsAt) { }

    /**
     * A fake window, with fakeEndsAt set, replaces the calendar until
     * the end of its month. The next month starts in early spring.
     */
    record Snapshot(long revision, SeasonCalendar calendar, SeasonCalendar following,
                    SeasonWindow season, long startsAt, Map<SeasonWindow, Long> lastEnded, Long fakeEndsAt) {
        Snapshot {
            Objects.requireNonNull(season);
            lastEnded = Map.copyOf(lastEnded);
            if (revision <= 0
                || !YearMonth.parse(calendar.month()).plusMonths(1).equals(YearMonth.parse(following.month()))
                || lastEnded.values().stream().anyMatch(end -> end > startsAt)) {
                throw new IllegalArgumentException("Invalid season snapshot");
            }
            if (fakeEndsAt != null && fakeEndsAt != monthEnd(calendar).toEpochMilli()) {
                throw new IllegalArgumentException("Fake season must end with its month");
            }
            calendar.at(Instant.ofEpochMilli(startsAt));
        }
    }

    private final boolean automatic;
    private Snapshot snapshot;
    private Window scheduled;
    private Window current;

    public SeasonCycle(final Instant now) {
        this(true, null);
        final SeasonCalendar calendar = SeasonCalendar.generate(YearMonth.from(now.atZone(SeasonCalendar.ZONE)));
        final Window active = calendar.at(now);
        final Map<SeasonWindow, Long> history = new EnumMap<>(SeasonWindow.class);
        for (final SeasonWindow window : SeasonWindow.values()) {
            if (window == active.season()) break;
            history.put(window, calendar.start(window.next()).atStartOfDay(SeasonCalendar.ZONE).toInstant().toEpochMilli());
        }
        install(new Snapshot(Math.max(1L, now.toEpochMilli()), calendar, calendar.next(),
                             active.season(), active.startsAt().toEpochMilli(), history, null));
    }

    SeasonCycle(final boolean automatic, final Snapshot snapshot) {
        this.automatic = automatic;
        if (snapshot != null) install(snapshot);
    }

    Snapshot snapshot() {
        return snapshot;
    }

    void install(final Snapshot value) {
        final Instant start = Instant.ofEpochMilli(value.startsAt());
        scheduled = value.calendar().at(start);
        final Instant end = value.fakeEndsAt() != null ? Instant.ofEpochMilli(value.fakeEndsAt()) : scheduled.endsAt();
        current = new Window(value.season(), start, end);
        snapshot = value;
    }

    public SeasonCalendar calendar(final boolean following) {
        return following ? snapshot.following() : snapshot.calendar();
    }

    public SeasonWindow scheduledSeason() {
        return scheduled.season();
    }

    public boolean isFake() {
        return snapshot != null && snapshot.fakeEndsAt() != null;
    }

    /** The window which follows the active one. */
    public SeasonWindow nextSeason() {
        return isFake() ? SeasonWindow.EARLY_SPRING : scheduled.season().next();
    }

    static Instant monthEnd(final SeasonCalendar calendar) {
        return YearMonth.parse(calendar.month()).plusMonths(1).atDay(1).atStartOfDay(SeasonCalendar.ZONE).toInstant();
    }

    /** Return the active window, or null while a synchronized server awaits an update. */
    public Window current(final Instant now) {
        if (automatic) {
            while (!now.isBefore(current.endsAt())) {
                if (isFake()) {
                    start(snapshot.following(), snapshot.following().next(), SeasonWindow.EARLY_SPRING, current.endsAt(), null);
                    continue;
                }
                final boolean rollover = scheduled.season() == SeasonWindow.LATE_WINTER;
                final SeasonCalendar calendar = rollover ? snapshot.following() : snapshot.calendar();
                start(calendar, rollover ? calendar.next() : snapshot.following(), scheduled.season().next(), current.endsAt(), null);
            }
        }
        return current != null && !now.isBefore(current.startsAt()) && now.isBefore(current.endsAt()) ? current : null;
    }

    /**
     * Test overrides expire at the scheduled boundary. A null window
     * restores the calendar early. Either ends a fake season.
     */
    public Window set(final SeasonWindow window, final Instant now) {
        if (!automatic) throw new IllegalStateException("Only the season authority can set the season");
        current(now);
        final SeasonWindow target = window != null ? window : scheduled.season();
        if (current.season() != target || isFake()) start(snapshot.calendar(), snapshot.following(), target, now, null);
        return current;
    }

    /**
     * Replace the rest of this month with one window, so that the
     * next month starts the year over in early spring.
     */
    public Window fake(final SeasonWindow window, final Instant now) {
        if (!automatic) throw new IllegalStateException("Only the season authority can fake the season");
        current(now);
        start(snapshot.calendar(), snapshot.following(), window, now, monthEnd(snapshot.calendar()).toEpochMilli());
        return current;
    }

    /** Check whether a matching window elapsed while a plant was not being ticked. */
    public boolean endedAfter(final Instant since, final Instant now, final Predicate<SeasonWindow> matches) {
        current(now);
        return snapshot != null && snapshot.lastEnded().entrySet().stream()
            .anyMatch(entry -> entry.getValue() > since.toEpochMilli() && matches.test(entry.getKey()));
    }

    private void start(final SeasonCalendar calendar, final SeasonCalendar following, final SeasonWindow window, final Instant now,
                       final Long fakeEndsAt) {
        final Map<SeasonWindow, Long> lastEnded = new EnumMap<>(SeasonWindow.class);
        lastEnded.putAll(snapshot.lastEnded());
        if (now.isAfter(current.startsAt())) lastEnded.put(current.season(), now.toEpochMilli());
        final long revision = Math.max(snapshot.revision() + 1L, now.toEpochMilli());
        install(new Snapshot(revision, calendar, following, window, now.toEpochMilli(), lastEnded, fakeEndsAt));
    }
}
