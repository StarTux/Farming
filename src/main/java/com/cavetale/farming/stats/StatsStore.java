package com.cavetale.farming.stats;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Where statistics are saved. The only implementation needs the SQL
 * plugin, so it must stay out of the classes used without it.
 */
interface StatsStore {
    /** Save in the background, all or nothing. The result tells if it worked. */
    Future<Boolean> save(StatsBatch batch);

    /** Save on the main thread during shutdown, while nothing runs in the background. */
    boolean saveNow(StatsBatch batch);

    /** Lines of text for the command, or null after an error. */
    void summarize(Consumer<List<String>> callback);

    /** Write a zip file to the folder. The callback gets its path, or null after an error. */
    void export(Path folder, Consumer<Path> callback);

    void close();
}
