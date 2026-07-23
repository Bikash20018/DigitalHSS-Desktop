package com.bikash.digitalhss.desktop.backend;

import java.util.Calendar;
import java.util.TimeZone;

public class NepaliDateConverter {

    // Reference: BS 2000/01/01 = AD 1943/04/14
    private static final int REF_AD_YEAR  = 1943;
    private static final int REF_AD_MONTH = 4;
    private static final int REF_AD_DAY   = 14;
    private static final int BS_YEAR_ZERO = 2000;

    private static final String[] MONTH_NAMES = {
        "बैशाख","जेठ","असार","साउन","भदौ","असोज",
        "कार्तिक","मंसिर","पुस","माघ","फागुन","चैत"
    };

    // Days per month for BS years 2000–2090 (index = year - 2000)
    private static final int[][] MONTH_DAYS = {
        {30,32,31,32,31,30,30,30,29,30,29,31}, // 2000
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2001
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2002
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2003
        {30,32,31,32,31,30,30,30,29,30,29,31}, // 2004
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2005
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2006
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2007
        {31,31,31,32,31,31,29,30,30,29,29,31}, // 2008
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2009
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2010
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2011
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2012
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2013
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2014
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2015
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2016
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2017
        {31,32,31,32,31,30,30,29,30,29,30,30}, // 2018
        {31,32,31,32,31,30,30,30,29,30,29,31}, // 2019
        {31,31,31,32,31,31,30,29,30,29,30,30}, // 2020
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2021
        {31,32,31,32,31,30,30,30,29,29,30,30}, // 2022
        {31,32,31,32,31,30,30,30,29,30,29,31}, // 2023
        {31,31,31,32,31,31,30,29,30,29,30,30}, // 2024
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2025
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2026
        {30,32,31,32,31,30,30,30,29,30,29,31}, // 2027
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2028
        {31,31,32,31,32,30,30,29,30,29,30,30}, // 2029
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2030
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2031
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2032
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2033
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2034
        {30,32,31,32,31,31,29,30,30,29,29,31}, // 2035
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2036
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2037
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2038
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2039
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2040
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2041
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2042
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2043
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2044
        {31,32,31,32,31,30,30,29,30,29,30,30}, // 2045
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2046
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2047
        {31,31,32,31,32,30,30,29,30,29,30,30}, // 2048
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2049
        {31,31,31,32,31,31,29,30,29,30,29,31}, // 2050
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2051
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2052
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2053
        {30,32,31,32,31,30,30,30,29,30,29,31}, // 2054
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2055
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2056
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2057
        {30,32,31,32,31,30,30,30,29,30,29,31}, // 2058
        {31,31,31,32,31,31,29,30,30,29,29,31}, // 2059
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2060
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2061
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2062
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2063
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2064
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2065
        {31,31,32,31,32,30,30,29,30,29,30,30}, // 2066
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2067
        {30,32,31,32,31,30,30,30,29,30,29,31}, // 2068
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2069
        {31,31,32,31,31,31,30,30,29,29,30,30}, // 2070
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2071
        {31,32,31,32,31,30,30,29,30,29,30,30}, // 2072
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2073
        {31,31,31,32,31,31,30,29,30,29,30,30}, // 2074
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2075
        {31,31,32,32,31,30,30,29,30,29,30,30}, // 2076
        {31,32,31,32,31,30,30,30,29,29,30,31}, // 2077
        {31,31,31,32,31,31,29,30,30,29,30,30}, // 2078
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2079
        {31,32,31,32,31,30,30,30,29,29,30,30}, // 2080
        {31,32,31,32,31,30,30,30,29,30,29,31}, // 2081
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2082
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2083
        {31,32,31,32,31,30,30,30,29,29,30,30}, // 2084
        {31,32,31,32,31,30,30,29,30,29,30,30}, // 2085
        {31,31,32,31,31,31,30,29,30,29,30,30}, // 2086
        {30,32,31,32,31,30,30,30,29,29,30,31}, // 2087
        {31,31,32,31,31,30,30,30,29,30,29,31}, // 2088
        {31,32,31,32,31,30,30,29,30,29,30,30}, // 2089
        {31,32,31,32,31,30,30,30,29,29,30,30}, // 2090
    };

    /** Inclusive range of BS years covered by MONTH_DAYS. */
    public static final int MIN_BS_YEAR = BS_YEAR_ZERO;
    public static final int MAX_BS_YEAR = BS_YEAR_ZERO + MONTH_DAYS.length - 1;

    private static int clampBSYear(int bsYear) {
        return Math.max(MIN_BS_YEAR, Math.min(MAX_BS_YEAR, bsYear));
    }

    /** Returns int[]{bsYear, bsMonth, bsDay} for the given AD date. */
    public static int[] adToBS(int adYear, int adMonth, int adDay) {
        // Use UTC so historical timezone shifts (Nepal moved +5:30 → +5:45 in
        // 1986) can't make the interval a non-whole number of days.
        TimeZone utc = TimeZone.getTimeZone("UTC");

        Calendar ref = Calendar.getInstance(utc);
        ref.clear();
        ref.set(REF_AD_YEAR, REF_AD_MONTH - 1, REF_AD_DAY);

        Calendar ad = Calendar.getInstance(utc);
        ad.clear();
        ad.set(adYear, adMonth - 1, adDay);

        long diffMs = ad.getTimeInMillis() - ref.getTimeInMillis();
        int remaining = (int) Math.round(diffMs / 86400000.0);

        // Dates before the table start clamp to its first day.
        if (remaining < 0) return new int[]{MIN_BS_YEAR, 1, 1};

        int bsYear = BS_YEAR_ZERO;
        int bsMonth = 1;
        int bsDay = 1;

        for (int yi = 0; yi < MONTH_DAYS.length; yi++) {
            int[] row = MONTH_DAYS[yi];
            int yearTotal = 0;
            for (int d : row) yearTotal += d;
            if (remaining < yearTotal) {
                bsYear = BS_YEAR_ZERO + yi;
                for (int mi = 0; mi < 12; mi++) {
                    if (remaining < row[mi]) {
                        bsMonth = mi + 1;
                        bsDay = remaining + 1;
                        return new int[]{bsYear, bsMonth, bsDay};
                    }
                    remaining -= row[mi];
                }
            }
            remaining -= yearTotal;
        }
        // Dates after the table end clamp to its last day.
        return new int[]{MAX_BS_YEAR, 12, getDaysInBSMonth(MAX_BS_YEAR, 12)};
    }

    /** Returns a Calendar set to the AD equivalent of the given BS date. */
    public static Calendar bsToAD(int bsYear, int bsMonth, int bsDay) {
        bsYear = clampBSYear(bsYear);
        int days = 0;
        for (int yi = 0; yi < bsYear - BS_YEAR_ZERO; yi++) {
            for (int d : MONTH_DAYS[yi]) days += d;
        }
        int row = bsYear - BS_YEAR_ZERO;
        for (int mi = 0; mi < bsMonth - 1; mi++) days += MONTH_DAYS[row][mi];
        days += bsDay - 1;

        Calendar cal = Calendar.getInstance();
        cal.set(REF_AD_YEAR, REF_AD_MONTH - 1, REF_AD_DAY, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.DAY_OF_MONTH, days);
        return cal;
    }

    /** Returns the number of days in the given BS month. */
    public static int getDaysInBSMonth(int bsYear, int bsMonth) {
        if (bsMonth < 1 || bsMonth > 12) return 30;
        return MONTH_DAYS[clampBSYear(bsYear) - BS_YEAR_ZERO][bsMonth - 1];
    }

    /**
     * Returns the day-of-week (0=Sunday) for the 1st of the given BS month.
     * Used to compute the offset of the first cell in the calendar grid.
     */
    public static int getFirstDayOfBSMonth(int bsYear, int bsMonth) {
        Calendar cal = bsToAD(bsYear, bsMonth, 1);
        int dow = cal.get(Calendar.DAY_OF_WEEK); // Sun=1, Mon=2, ..., Sat=7
        return dow - 1; // 0=Sun, 1=Mon, ..., 6=Sat
    }

    /** Nepali month name (1–12). */
    public static String getBSMonthName(int month) {
        if (month < 1 || month > 12) return "";
        return MONTH_NAMES[month - 1];
    }

    /** Converts an integer to Nepali numeral string. */
    public static String toNepaliNumerals(int n) {
        String s = String.valueOf(n);
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            sb.append((char) (c == '0' ? '०' : c - '1' + '१'));
        }
        return sb.toString();
    }
}
