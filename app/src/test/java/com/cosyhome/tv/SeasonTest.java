package com.cosyhome.tv;

import org.junit.Test;

import java.util.Calendar;

import static org.junit.Assert.assertEquals;

public class SeasonTest {

    private static long at(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, 12, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void easterDates() {
        // Known Easter Sundays.
        int[][] known = {{2024, 3, 31}, {2025, 4, 20}, {2026, 4, 5}, {2027, 3, 28}, {2028, 4, 16}, {2038, 4, 25}};
        for (int[] k : known) {
            Calendar e = Season.easter(k[0]);
            assertEquals(k[0] + "", k[1], e.get(Calendar.MONTH) + 1);
            assertEquals(k[0] + "", k[2], e.get(Calendar.DAY_OF_MONTH));
        }
    }

    @Test
    public void easterWeek() {
        assertEquals(Season.SPRING, Season.at(at(2027, 3, 21)));   // a week before: still spring
        assertEquals(Season.EASTER, Season.at(at(2027, 3, 22)));   // Monday of Holy Week
        assertEquals(Season.EASTER, Season.at(at(2027, 3, 28)));   // Easter
        assertEquals(Season.EASTER, Season.at(at(2027, 3, 29)));   // Easter Monday
        assertEquals(Season.SPRING, Season.at(at(2027, 3, 30)));
        assertEquals(Season.CHRISTMAS, Season.at(at(2026, 12, 25)));
    }
}
