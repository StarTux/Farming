package com.cavetale.farming;

import org.junit.Test;
import static org.junit.Assert.assertTrue;

public final class FarmersAlmanacTest {
    private static final int LINE_LENGTH = 19;
    private static final int PAGE_LINES = 14;

    /** Count wrapped lines like a book page, roughly by characters. */
    private static int lines(final String paragraph) {
        int lines = 1;
        int length = 0;
        for (String word : paragraph.split(" ")) {
            if (length > 0 && length + 1 + word.length() > LINE_LENGTH) {
                lines += 1;
                length = 0;
            }
            length += (length > 0 ? 1 : 0) + word.length();
        }
        return lines;
    }

    @Test
    public void chaptersFitOnePage() {
        assertTrue(FarmersAlmanac.CHAPTERS.size() + 2 <= PAGE_LINES);
        for (FarmersAlmanac.Chapter chapter : FarmersAlmanac.CHAPTERS) {
            int total = lines(chapter.title());
            for (String paragraph : chapter.paragraphs()) total += 1 + lines(paragraph);
            assertTrue(chapter.title() + ": " + total + " lines", total <= PAGE_LINES);
        }
    }
}
