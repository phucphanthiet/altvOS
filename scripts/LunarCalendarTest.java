package com.altvos;

public final class LunarCalendarTest {
    public static void main(String[] args) {
        expect("25/12/2026", "17/11 Âm lịch", 25, 12, 2026);
        expect("08/01/2027", "01/12 Âm lịch", 8, 1, 2027);
        expect("06/02/2027", "01/01 Âm lịch", 6, 2, 2027);
        expect("25/07/2025", "01/06 nhuận Âm lịch", 25, 7, 2025);
    }

    private static void expect(String label, String expected, int day, int month, int year) {
        String actual = LunarCalendar.display(day, month, year);
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
        System.out.println(label + " -> " + actual);
    }
}
