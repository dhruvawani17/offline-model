package org.saath.detector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Merge the overlapping words produced by adjacent analysis windows. The
 * operation is presentation/history only: it never changes a detector result
 * or invents words. Comparisons ignore case and surrounding punctuation.
 */
final class TranscriptDedup {
    private static final int MAX_OVERLAP_WORDS = 12;

    private TranscriptDedup() {}

    static String merge(String history, String next) {
        String left = history == null ? "" : history.trim();
        String right = next == null ? "" : next.trim();
        if (left.isEmpty()) return right;
        if (right.isEmpty()) return left;
        List<String> a = words(left);
        List<String> b = words(right);
        int limit = Math.min(MAX_OVERLAP_WORDS, Math.min(a.size(), b.size()));
        int overlap = 0;
        for (int size = limit; size > 0; size--) {
            boolean same = true;
            for (int i = 0; i < size; i++) {
                if (!normalize(a.get(a.size() - size + i)).equals(normalize(b.get(i)))) {
                    same = false;
                    break;
                }
            }
            if (same) {
                overlap = size;
                break;
            }
        }
        if (overlap == b.size()) return left;
        if (overlap == 0) return left + " " + right;
        StringBuilder merged = new StringBuilder(left);
        for (int i = overlap; i < b.size(); i++) merged.append(' ').append(b.get(i));
        return merged.toString();
    }

    private static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        for (String word : text.split("\\s+")) if (!word.isEmpty()) out.add(word);
        return out;
    }

    private static String normalize(String word) {
        int start = 0, end = word.length();
        while (start < end && !Character.isLetterOrDigit(word.charAt(start))) start++;
        while (end > start && !Character.isLetterOrDigit(word.charAt(end - 1))) end--;
        if (start == end) return "";
        return word.substring(start, end).toLowerCase(Locale.ROOT);
    }
}
