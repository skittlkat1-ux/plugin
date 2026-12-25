package dev.summoners;

import java.util.regex.Pattern;

/** Validation for typed values. Every failure carries a message that can be shown to the player. */
public final class InputParser {

    public static final int MAX_AMOUNT = 256;
    public static final int MAX_INTERVAL = 86_400;
    public static final int MAX_OFFSET = 16;
    public static final int MAX_ITEM_NAME = 64;
    public static final int MAX_PRICE = 1_000_000;

    private static final Pattern TYPE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

    private InputParser() {
    }

    public static boolean isValidTypeName(String name) {
        return TYPE_NAME.matcher(name).matches();
    }

    public static int parseAmount(String text) {
        return parseInt(text, 1, MAX_AMOUNT, "Amount");
    }

    public static int parseInterval(String text) {
        return parseInt(text, 1, MAX_INTERVAL, "Interval");
    }

    public static int parsePrice(String text) {
        return parseInt(text, 1, MAX_PRICE, "Price");
    }

    public static int parseMobAmount(String text) {
        return parseInt(text, 1, 10, "Amount");
    }

    public static int parseMaxMobs(String text) {
        return parseInt(text, 1, 100, "Max mobs");
    }

    public static int parseXp(String text) {
        return parseInt(text, 0, 100_000, "XP");
    }

    public static int parseEnchantLevel(String text) {
        return parseInt(text, 0, 255, "Enchantment level");
    }

    public static int parseRequiredLevel(String text) {
        return parseInt(text, 0, 10000, "Required level");
    }

    public static int parseHealth(String text) {
        return parseInt(text, 1, 10000, "Health");
    }

    public static double parseDecimal(String text, double min, double max, String label) {
        String value = text.trim();
        // Plain digits only, which rules out "NaN", "Infinity" and exponents.
        if (value.matches("\\d{1,4}(\\.\\d{1,2})?")) {
            double number = Double.parseDouble(value);
            if (number >= min && number <= max) {
                return number;
            }
        }
        throw new IllegalArgumentException(label + " must be a number from " + min + " to " + max + ".");
    }

    public static double parseChance(String text) {
        String value = text.trim();
        if (value.endsWith("%")) {
            value = value.substring(0, value.length() - 1).trim();
        }
        // Plain digits only, which rules out "NaN", "Infinity" and exponents.
        if (value.matches("\\d{1,3}(\\.\\d{1,2})?")) {
            double chance = Double.parseDouble(value);
            if (chance >= 0.01 && chance <= 100) {
                return chance;
            }
        }
        throw new IllegalArgumentException("Chance must be a number from 0.01 to 100, for example 25");
    }

    /** Parses "x y z" (spaces or commas). */
    public static int[] parseOffset(String text) {
        String[] parts = text.trim().split("[\\s,]+");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Type three whole numbers as X Y Z, for example: 0 1 0");
        }
        return new int[] {
                parseInt(parts[0], -MAX_OFFSET, MAX_OFFSET, "X"),
                parseInt(parts[1], -MAX_OFFSET, MAX_OFFSET, "Y"),
                parseInt(parts[2], -MAX_OFFSET, MAX_OFFSET, "Z")
        };
    }

    public static String parseHex(String text) {
        String value = text.trim();
        if (!HEX.matcher(value).matches()) {
            throw new IllegalArgumentException("Colour must be # followed by 6 hex digits, for example #FF8800");
        }
        return value.toUpperCase(java.util.Locale.ROOT);
    }

    public static String parseItemName(String text) {
        String value = text.trim();
        if (value.isEmpty() || value.length() > MAX_ITEM_NAME) {
            throw new IllegalArgumentException("Name must be 1 to " + MAX_ITEM_NAME + " characters.");
        }
        return value;
    }

    private static int parseInt(String text, int min, int max, String label) {
        String message = label + " must be a whole number from " + min + " to " + max + ".";
        int value;
        try {
            value = Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(message);
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }
}
