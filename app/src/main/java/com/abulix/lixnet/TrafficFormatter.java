package com.abulix.lixnet;

import java.text.NumberFormat;
import java.util.Locale;

/** Formats byte counters for Persian UI. */
public final class TrafficFormatter {
    private static final String[] UNITS = {"بایت", "کیلوبایت", "مگابایت", "گیگابایت", "ترابایت"};
    private static final Locale PERSIAN = Locale.forLanguageTag("fa-IR");

    private TrafficFormatter() { }

    public static String bytes(long value) {
        if (value < 0) return "نامشخص";
        if (value < 1024) return number(value, 0) + " " + UNITS[0];
        double amount = value;
        int unit = 0;
        while (amount >= 1024 && unit < UNITS.length - 1) {
            amount /= 1024.0;
            unit++;
        }
        return number(amount, amount >= 10 ? 1 : 2) + " " + UNITS[unit];
    }

    public static String speed(long bytesPerSecond) {
        if (bytesPerSecond < 0) return "نامشخص";
        if (bytesPerSecond < 1024) return number(bytesPerSecond, 0) + " بایت بر ثانیه";
        return bytes(bytesPerSecond) + " بر ثانیه";
    }

    private static String number(double value, int decimals) {
        NumberFormat f = NumberFormat.getNumberInstance(PERSIAN);
        f.setGroupingUsed(true);
        f.setMaximumFractionDigits(decimals);
        f.setMinimumFractionDigits(0);
        return f.format(value);
    }
}
