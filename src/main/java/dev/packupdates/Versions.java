package dev.packupdates;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Compares version numbers the way people write them. */
public final class Versions {
    private static final String[] PRE_RELEASE_WORDS = {"alpha", "beta", "pre", "rc", "snapshot", "dev"};

    private Versions() {
    }

    /** Versions without any number cannot be ordered, so a different one counts as newer. */
    public static boolean isNewer(String candidate, String current) {
        String a = clean(candidate);
        String b = clean(current);
        if (a.isEmpty() || a.equalsIgnoreCase(b)) {
            return false;
        }

        List<String> aParts = parts(a);
        List<String> bParts = parts(b);
        if (!hasNumber(aParts) || !hasNumber(bParts)) {
            return true;
        }

        int count = Math.max(aParts.size(), bParts.size());
        for (int i = 0; i < count; i++) {
            String x = i < aParts.size() ? aParts.get(i) : "0";
            String y = i < bParts.size() ? bParts.get(i) : "0";
            int order = comparePart(x, y);
            if (order != 0) {
                return order > 0;
            }
        }
        return false;
    }

    private static int comparePart(String x, String y) {
        int xDigits = leadingDigits(x);
        int yDigits = leadingDigits(y);
        if (xDigits > 0 && yDigits > 0) {
            int order = compareNumbers(x.substring(0, xDigits), y.substring(0, yDigits));
            return order != 0 ? order : compareTails(x.substring(xDigits), y.substring(yDigits));
        }

        boolean xIsNumber = isNumber(x);
        if (xIsNumber != isNumber(y)) {
            return xIsNumber ? 1 : -1;
        }
        return x.compareTo(y);
    }

    /** Compares as text, because a date or build number may not fit in an int. */
    private static int compareNumbers(String x, String y) {
        String a = stripZeros(x);
        String b = stripZeros(y);
        return a.length() != b.length() ? Integer.compare(a.length(), b.length()) : a.compareTo(b);
    }

    private static int compareTails(String x, String y) {
        int xRank = tailRank(x);
        int yRank = tailRank(y);
        return xRank != yRank ? Integer.compare(xRank, yRank) : x.compareTo(y);
    }

    /** 1.0beta comes before 1.0, and 1.0b after it. */
    private static int tailRank(String tail) {
        if (tail.isEmpty()) {
            return 1;
        }
        for (String word : PRE_RELEASE_WORDS) {
            if (tail.startsWith(word)) {
                return 0;
            }
        }
        return 2;
    }

    private static int leadingDigits(String text) {
        int i = 0;
        while (i < text.length() && Character.isDigit(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private static String clean(String version) {
        String text = version == null ? "" : version.trim().toLowerCase(Locale.ROOT);
        if (text.length() > 1 && text.charAt(0) == 'v' && Character.isDigit(text.charAt(1))) {
            text = text.substring(1);
        }
        return text;
    }

    private static List<String> parts(String version) {
        List<String> parts = new ArrayList<>();
        for (String part : version.split("[.\\-+]")) {
            if (!part.isEmpty()) {
                parts.add(part);
            }
        }
        return parts;
    }

    private static boolean hasNumber(List<String> parts) {
        for (String part : parts) {
            if (isNumber(part)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNumber(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static String stripZeros(String text) {
        int i = 0;
        while (i < text.length() - 1 && text.charAt(i) == '0') {
            i++;
        }
        return text.substring(i);
    }
}
