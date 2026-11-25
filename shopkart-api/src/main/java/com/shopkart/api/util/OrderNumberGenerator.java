package com.shopkart.api.util;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Generates readable order numbers like ORD-20261125-7KQ2MZ.
 * The database's unique constraint on orders.order_number is the final guard against collisions.
 */
public final class OrderNumberGenerator {

    // No 0/O or 1/I, so customers can read the number aloud without confusion.
    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int SUFFIX_LENGTH = 6;
    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final SecureRandom RANDOM = new SecureRandom();

    private OrderNumberGenerator() {
    }

    public static String next() {
        StringBuilder suffix = new StringBuilder(SUFFIX_LENGTH);
        for (int i = 0; i < SUFFIX_LENGTH; i++) {
            suffix.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return "ORD-" + LocalDate.now(ZoneOffset.UTC).format(DATE) + "-" + suffix;
    }
}
