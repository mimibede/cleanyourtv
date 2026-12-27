package com.gathin.tvhome;

import android.icu.util.Calendar;
import android.icu.util.ULocale;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class IranCalendar {
    // Iran abolished seasonal clock changes. Android 10 boxes may still have an older tzdata.
    static final ZoneId ZONE = java.time.ZoneOffset.ofHoursMinutes(3, 30);
    static final String[] MONTHS = {"فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"};
    private static final String[] GREGORIAN = {"ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
            "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"};
    private static final ULocale PERSIAN = new ULocale("fa_IR@calendar=persian");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final String[] LUNAR_NAMES = {"ولادت امام علی", "مبعث", "نیمهٔ شعبان",
            "شهادت امام علی", "عید فطر", "تعطیلی عید فطر", "شهادت امام صادق", "عید قربان",
            "عید غدیر", "تاسوعا", "عاشورا", "اربعین", "رحلت پیامبر و شهادت امام حسن",
            "شهادت امام رضا", "شهادت امام حسن عسکری", "میلاد پیامبر و امام صادق", "شهادت حضرت فاطمه"};
    // Published Gregorian dates for recurring lunar holidays in the 2026–2027 holiday tables.
    // Dates published as tentative are displayed as such. Fixed solar holidays are calculated separately.
    private static final String[][] LUNAR_DAYS = {
            {"2026-01-02", "2026-01-17", "2026-02-03?", "2026-03-11?", "2026-03-21", "2026-03-22",
                    "2026-04-14", "2026-05-27", "2026-06-04?", "2026-06-24", "2026-06-25",
                    "2026-08-04?", "2026-08-12?", "2026-08-13", "2026-08-21?", "2026-08-30?", "2026-11-13?"},
            {"2027-12-12?", "2027-01-06?", "2027-01-24?", "2027-02-28?", "2027-03-10?", "2027-03-11?",
                    "2027-04-03", "2027-05-17?", "2027-05-25?", "2027-06-14?", "2027-06-15?",
                    "2027-07-25?", "2027-08-02?", "2027-08-03?", "2027-08-11?", "2027-08-20?", "2027-11-03?"}
    };

    static Calendar forDate(LocalDate date) {
        Calendar result = Calendar.getInstance(android.icu.util.TimeZone.getTimeZone("UTC"), PERSIAN);
        result.setTimeInMillis(date.toEpochDay() * 86_400_000L);
        return result;
    }

    static Calendar month(int year, int month) {
        Calendar result = forDate(LocalDate.now(ZONE));
        result.clear();
        result.set(year, month, 1);
        return result;
    }

    static LocalDate gregorian(Calendar date) {
        return Instant.ofEpochMilli(date.getTimeInMillis()).atZone(ZoneId.of("UTC")).toLocalDate();
    }

    static String persian(LocalDate day) {
        Calendar date = forDate(day);
        return digits(date.get(Calendar.DATE) + " " + MONTHS[date.get(Calendar.MONTH)] + " " + date.get(Calendar.YEAR));
    }

    static String gregorianText(LocalDate day) {
        return digits(day.getDayOfMonth() + " " + GREGORIAN[day.getMonthValue() - 1] + " " + day.getYear());
    }

    static String time(long millis) {
        return digits(TIME.format(Instant.ofEpochMilli(millis).atZone(ZONE)));
    }

    static String digits(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (char c : value.toCharArray()) result.append(c >= '0' && c <= '9' ? (char) ('۰' + c - '0') : c);
        return result.toString();
    }

    static String greeting(int hour) {
        if (hour >= 5 && hour < 12) return "صبح بخیر خانواده";
        if (hour >= 12 && hour < 16) return "ظهر بخیر خانواده";
        if (hour >= 16 && hour < 20) return "عصر بخیر خانواده";
        return "شب بخیر خانواده";
    }

    static List<Event> events(int year) {
        List<Event> events = new ArrayList<>();
        add(events, year, 0, 1, "نوروز", true, true);
        for (int day = 2; day <= 4; day++) add(events, year, 0, day, "تعطیلات نوروز", true, false);
        add(events, year, 0, 12, "روز جمهوری اسلامی", true, false);
        add(events, year, 0, 13, "روز طبیعت", true, false);
        add(events, year, 2, 14, "رحلت امام خمینی", true, false);
        add(events, year, 2, 15, "قیام ۱۵ خرداد", true, false);
        add(events, year, 6, 16, "مهرگان", false, true);
        add(events, year, 8, 30, "شب یلدا", false, true);
        add(events, year, 10, 22, "پیروزی انقلاب اسلامی", true, false);
        add(events, year, 11, 29, "ملی شدن صنعت نفت", true, false);
        LocalDate fire = gregorian(month(year + 1, 0)).minusDays(1);
        while (fire.getDayOfWeek() != java.time.DayOfWeek.WEDNESDAY) fire = fire.minusDays(1);
        events.add(new Event(fire.minusDays(1), "چهارشنبه‌سوری", false, true));
        LocalDate start = gregorian(month(year, 0));
        LocalDate end = gregorian(month(year + 1, 0));
        addLunarHolidays(events, start, end);
        events.sort(Comparator.comparing(event -> event.date));
        return events;
    }

    private static void addLunarHolidays(List<Event> events, LocalDate start, LocalDate end) {
        LocalDate ali = LocalDate.of(2026, 12, 23);
        if (!ali.isBefore(start) && ali.isBefore(end)) events.add(new Event(ali, LUNAR_NAMES[0], true, false));
        for (String[] dates : LUNAR_DAYS) {
            for (int index = 0; index < dates.length; index++) {
                String entry = dates[index];
                LocalDate date = LocalDate.parse(entry.substring(0, 10));
                if (date.isBefore(start) || !date.isBefore(end)) continue;
                boolean tentative = entry.endsWith("?");
                events.add(new Event(date, LUNAR_NAMES[index] + (tentative ? " (تاریخ احتمالی)" : ""), true, false));
            }
        }
    }

    private static void add(List<Event> events, int year, int month, int day, String name, boolean holiday, boolean countdown) {
        events.add(new Event(gregorian(month(year, month)).plusDays(day - 1), name, holiday, countdown));
    }

    static final class Event {
        final LocalDate date;
        final String name;
        final boolean holiday;
        final boolean countdown;

        Event(LocalDate date, String name, boolean holiday, boolean countdown) {
            this.date = date;
            this.name = name;
            this.holiday = holiday;
            this.countdown = countdown;
        }

        String remaining(LocalDate today) {
            long days = ChronoUnit.DAYS.between(today, date);
            return name + (days == 0 ? " · امروز" : " · " + digits(Long.toString(days)) + " روز مانده");
        }
    }
}
