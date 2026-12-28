package dev.goddessrpg.tome;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.goddessrpg.tome.client.TomePaging;
import org.junit.jupiter.api.Test;

class TomePagingTest {
    @Test
    void staysInsideTheBook() {
        for (int count : new int[] {4, 5}) {
            int last = count - 1;
            assertEquals(0, TomePaging.prev(0, count));
            assertEquals(last, TomePaging.next(last, count));
            assertEquals(1, TomePaging.next(0, count));
            assertEquals(last - 1, TomePaging.prev(last, count));
            assertEquals(0, TomePaging.clamp(-5, count));
            assertEquals(last, TomePaging.clamp(9, count));
        }
    }

    @Test
    void scrollTurnsPages() {
        assertEquals(1, TomePaging.scroll(0, -1.0, 4)); // wheel down = forward
        assertEquals(0, TomePaging.scroll(1, 1.0, 4));
        assertEquals(3, TomePaging.scroll(3, -1.0, 4));
        assertEquals(4, TomePaging.scroll(3, -1.0, 5));
        assertEquals(2, TomePaging.scroll(2, 0.0, 4));
    }

    @Test
    void linesWindow() {
        assertEquals(0, TomePaging.clampScroll(-1, 10, 4));
        assertEquals(6, TomePaging.clampScroll(99, 10, 4));
        assertEquals(0, TomePaging.clampScroll(3, 2, 4));
    }
}
