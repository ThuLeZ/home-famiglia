package com.cosyhome.tv;

import java.util.Calendar;

/** What the scene shows: the time of year, and the weather falling over it. */
enum Season {
    CHRISTMAS, HALLOWEEN, SPRING, SUMMER, AUTUMN, WINTER, EASTER;

    enum Fx { CLEAR, RAIN, SNOW, FOG }

    /**
     * Christmas 1 Dec to 6 Jan, Halloween 15 to 31 Oct, Easter from the Monday of Holy Week to Easter
     * Monday, otherwise the season of the year.
     */
    static Season at(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
        if (m == Calendar.DECEMBER || (m == Calendar.JANUARY && d <= 6)) return CHRISTMAS;
        int days = c.get(Calendar.DAY_OF_YEAR) - easter(c.get(Calendar.YEAR)).get(Calendar.DAY_OF_YEAR);
        if (days >= -6 && days <= 1) return EASTER;
        if (m == Calendar.OCTOBER && d >= 15) return HALLOWEEN;
        if (m >= Calendar.MARCH && m <= Calendar.MAY) return SPRING;
        if (m >= Calendar.JUNE && m <= Calendar.AUGUST) return SUMMER;
        if (m >= Calendar.SEPTEMBER && m <= Calendar.NOVEMBER) return AUTUMN;
        return WINTER;
    }

    /** Easter Sunday of a year (Gregorian calendar; the Meeus/Jones/Butcher computus). */
    static Calendar easter(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31, day = (h + l - 7 * m + 114) % 31 + 1;
        Calendar out = Calendar.getInstance();
        out.clear();
        out.set(y, month - 1, day);
        return out;
    }

    /** Snow only at or below the threshold; above it, any precipitation falls as rain; fog is fog. */
    static Fx fx(double celsius, int code, double snowAtOrBelow) {
        if (celsius <= snowAtOrBelow) return Fx.SNOW;
        if (code == 45 || code == 48) return Fx.FOG;
        boolean wet = (code >= 51 && code <= 67) || (code >= 71 && code <= 77)
                || (code >= 80 && code <= 86) || code >= 95;
        return wet ? Fx.RAIN : Fx.CLEAR;
    }
}
