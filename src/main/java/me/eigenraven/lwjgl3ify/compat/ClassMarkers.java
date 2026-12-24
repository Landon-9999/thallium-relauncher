package me.eigenraven.lwjgl3ify.compat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class ClassMarkers {

    private final byte[][] patterns;
    private final int window;
    private final int[] shifts = new int[1024];

    public ClassMarkers(String... markers) {
        patterns = new byte[markers.length][];
        int shortest = Integer.MAX_VALUE;
        for (int i = 0; i < markers.length; i++) {
            patterns[i] = markers[i].getBytes(StandardCharsets.UTF_8);
            shortest = Math.min(shortest, patterns[i].length);
        }
        if (shortest < 2 || markers.length == 0) throw new IllegalArgumentException("Expected markers of at least two bytes");
        window = shortest;
        Arrays.fill(shifts, window - 1);
        for (byte[] pattern : patterns) {
            for (int i = 1; i < window; i++) {
                int key = pairKey(pattern[i - 1], pattern[i]);
                shifts[key] = Math.min(shifts[key], window - 1 - i);
            }
        }
    }

    private static int pairKey(byte first, byte second) {
        return ((first << 5) ^ (second & 0xff)) & 0x3ff;
    }

    public boolean matches(byte[] bytes) {
        for (int start = 0, limit = bytes.length - window; start <= limit;) {
            int end = start + window - 1;
            int shift = shifts[pairKey(bytes[end - 1], bytes[end])];
            if (shift != 0) {
                start += shift;
                continue;
            }
            for (byte[] pattern : patterns) {
                if (pattern.length > bytes.length - start) continue;
                int i = 0;
                while (i < pattern.length && bytes[start + i] == pattern[i]) i++;
                if (i == pattern.length) return true;
            }
            start++;
        }
        return false;
    }
}
