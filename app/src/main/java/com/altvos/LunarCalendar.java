package com.altvos;

import java.util.Locale;

final class LunarCalendar {
    static final class Date {
        final int day;
        final int month;
        final int year;
        final boolean leap;

        Date(int day, int month, int year, boolean leap) {
            this.day = day;
            this.month = month;
            this.year = year;
            this.leap = leap;
        }

        String display() {
            return String.format(Locale.ROOT, "%02d/%02d%s Âm lịch",
                    day, month, leap ? " nhuận" : "");
        }
    }

    private static final double TIME_ZONE = 7.0;
    private static final double SYNODIC_MONTH = 29.530588853;

    private LunarCalendar() { }

    static String display(int day, int month, int year) {
        return convert(day, month, year).display();
    }

    static Date convert(int day, int month, int year) {
        int dayNumber = jdFromDate(day, month, year);
        int k = (int) Math.floor((dayNumber - 2415021.076998695) / SYNODIC_MONTH);
        int monthStart = newMoonDay(k + 1);
        if (monthStart > dayNumber) monthStart = newMoonDay(k);

        int a11 = getLunarMonth11(year);
        int b11 = a11;
        int lunarYear = year;
        if (a11 >= monthStart) {
            lunarYear = year;
            a11 = getLunarMonth11(year - 1);
        } else {
            lunarYear = year + 1;
            b11 = getLunarMonth11(year + 1);
        }

        int lunarDay = dayNumber - monthStart + 1;
        int diff = (monthStart - a11) / 29;
        int lunarLeap = 0;
        int lunarMonth = diff + 11;
        if (b11 - a11 > 365) {
            int leapMonthDiff = getLeapMonthOffset(a11);
            if (diff >= leapMonthDiff) {
                lunarMonth = diff + 10;
                if (diff == leapMonthDiff) lunarLeap = 1;
            }
        }
        if (lunarMonth > 12) lunarMonth -= 12;
        if (lunarMonth >= 11 && diff < 4) lunarYear--;
        return new Date(lunarDay, lunarMonth, lunarYear, lunarLeap != 0);
    }

    private static int jdFromDate(int day, int month, int year) {
        int a = (14 - month) / 12;
        int y = year + 4800 - a;
        int m = month + 12 * a - 3;
        int jd = day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045;
        return jd < 2299161
                ? day + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083
                : jd;
    }

    private static double newMoon(int k) {
        double t = k / 1236.85;
        double t2 = t * t;
        double t3 = t2 * t;
        double dr = Math.PI / 180.0;
        double jd1 = 2415020.75933 + 29.53058868 * k + 0.0001178 * t2
                - 0.000000155 * t3;
        jd1 += 0.00033 * Math.sin((166.56 + 132.87 * t - 0.009173 * t2) * dr);
        double m = 359.2242 + 29.10535608 * k - 0.0000333 * t2 - 0.00000347 * t3;
        double mpr = 306.0253 + 385.81691806 * k + 0.0107306 * t2 + 0.00001236 * t3;
        double f = 21.2964 + 390.67050646 * k - 0.0016528 * t2 - 0.00000239 * t3;
        double c1 = (0.1734 - 0.000393 * t) * Math.sin(m * dr)
                + 0.0021 * Math.sin(2 * m * dr)
                - 0.4068 * Math.sin(mpr * dr)
                + 0.0161 * Math.sin(2 * mpr * dr)
                - 0.0004 * Math.sin(3 * mpr * dr)
                + 0.0104 * Math.sin(2 * f * dr)
                - 0.0051 * Math.sin((m + mpr) * dr)
                - 0.0074 * Math.sin((m - mpr) * dr)
                + 0.0004 * Math.sin((2 * f + m) * dr)
                - 0.0004 * Math.sin((2 * f - m) * dr)
                - 0.0006 * Math.sin((2 * f + mpr) * dr)
                + 0.0010 * Math.sin((2 * f - mpr) * dr)
                + 0.0005 * Math.sin((2 * mpr + m) * dr);
        double deltaT = t < -11
                ? 0.001 + 0.000839 * t + 0.0002261 * t2 - 0.00000845 * t3
                        - 0.000000081 * t * t3
                : -0.000278 + 0.000265 * t + 0.000262 * t2;
        return jd1 + c1 - deltaT;
    }

    private static int newMoonDay(int k) {
        return (int) Math.floor(newMoon(k) + 0.5 + TIME_ZONE / 24.0);
    }

    private static int sunLongitudeSector(double dayNumber) {
        double t = (dayNumber - 2451545.0) / 36525.0;
        double t2 = t * t;
        double dr = Math.PI / 180.0;
        double m = 357.52910 + 35999.05030 * t - 0.0001559 * t2 - 0.00000048 * t * t2;
        double l0 = 280.46645 + 36000.76983 * t + 0.0003032 * t2;
        double deltaL = (1.914600 - 0.004817 * t - 0.000014 * t2) * Math.sin(dr * m)
                + (0.019993 - 0.000101 * t) * Math.sin(2 * dr * m)
                + 0.000290 * Math.sin(3 * dr * m);
        double longitude = (l0 + deltaL) * dr;
        longitude -= Math.PI * 2 * Math.floor(longitude / (Math.PI * 2));
        return (int) Math.floor(longitude / Math.PI * 6);
    }

    private static int getLunarMonth11(int year) {
        int off = jdFromDate(31, 12, year) - 2415021;
        int k = (int) Math.floor(off / SYNODIC_MONTH);
        int nm = newMoonDay(k);
        if (sunLongitudeSector(nm - 0.5 - TIME_ZONE / 24.0) >= 9) nm = newMoonDay(k - 1);
        return nm;
    }

    private static int getLeapMonthOffset(int a11) {
        int k = (int) Math.floor(0.5 + (a11 - 2415021.076998695) / SYNODIC_MONTH);
        int last = 0;
        int i = 1;
        int arc = sunLongitudeSector(newMoonDay(k + i) - 0.5 - TIME_ZONE / 24.0);
        do {
            last = arc;
            i++;
            arc = sunLongitudeSector(newMoonDay(k + i) - 0.5 - TIME_ZONE / 24.0);
        } while (arc != last && i < 14);
        return i - 1;
    }
}
