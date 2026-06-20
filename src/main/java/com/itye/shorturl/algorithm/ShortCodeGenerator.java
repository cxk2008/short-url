package com.itye.shorturl.algorithm;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class ShortCodeGenerator {

    private static final String BASE62 = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final long CUSTOM_EPOCH = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();
    private static final int SEQUENCE_BITS = 12;
    private static final int RANDOM_BITS = 10;
    private static final long SEQUENCE_MASK = (1L << SEQUENCE_BITS) - 1;

    private final AtomicLong sequence = new AtomicLong();
    private final SecureRandom secureRandom = new SecureRandom();

    public String generate() {
        long timestampPart = Math.max(0, System.currentTimeMillis() - CUSTOM_EPOCH);
        long sequencePart = sequence.getAndIncrement() & SEQUENCE_MASK;
        long randomPart = secureRandom.nextLong(1L << RANDOM_BITS);
        long value = (timestampPart << (SEQUENCE_BITS + RANDOM_BITS))
                | (sequencePart << RANDOM_BITS)
                | randomPart;

        return encodeBase62(value);
    }

    private String encodeBase62(long value) {
        if (value == 0) {
            return String.valueOf(BASE62.charAt(0));
        }

        StringBuilder result = new StringBuilder();
        while (value > 0) {
            int index = (int) (value % BASE62.length());
            result.append(BASE62.charAt(index));
            value = value / BASE62.length();
        }
        return result.reverse().toString();
    }
}
