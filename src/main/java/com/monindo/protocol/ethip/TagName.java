package com.monindo.protocol.ethip;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The name of a controller tag, with array indices and structure members, for example {@code Fans[1].Speed} or
 * {@code Program:Main.Count}.
 *
 * @param value the text
 */
public record TagName(String value) {

    private static final int MAX_NAME = 40;
    private static final int MAX_DIMENSIONS = 3;
    private static final int MAX_PARTS = 16;

    /** Checks the syntax. */
    public TagName {
        Objects.requireNonNull(value, "value");
        parse(value);
    }

    /**
     * Returns the path of the tag: one symbol segment for each name part and one member segment for each index.
     *
     * @return the segments
     */
    public List<CipPath.Segment> segments() {
        return parse(value);
    }

    private static List<CipPath.Segment> parse(String text) {
        List<CipPath.Segment> out = new ArrayList<>();
        String[] parts = text.split("\\.", -1);
        if (text.length() > 512 || parts.length > MAX_PARTS) {
            throw new IllegalArgumentException("tag name too long");
        }
        for (String part : parts) {
            part(text, part, out);
        }
        return List.copyOf(out);
    }

    /** One dot-separated part: a name, optionally scoped with a colon, then optional indices in brackets. */
    private static void part(String text, String part, List<CipPath.Segment> out) {
        int bracket = part.indexOf('[');
        String name = bracket < 0 ? part : part.substring(0, bracket);
        String[] scoped = name.split(":", -1);
        if (scoped.length > 2 || !identifier(scoped[0], false)
                || scoped.length == 2 && !identifier(scoped[1], true)) {
            throw new IllegalArgumentException("not a tag name: " + text);
        }
        out.add(new CipPath.Symbol(name));
        if (bracket < 0) {
            return;
        }
        String[] indices = part.substring(bracket + 1, Math.max(bracket + 1, part.length() - 1)).split(",", -1);
        if (!part.endsWith("]") || indices.length > MAX_DIMENSIONS) {
            throw new IllegalArgumentException("not a tag name: " + text);
        }
        for (String index : indices) {
            if (index.isEmpty() || index.length() > 10 || !index.chars().allMatch(c -> c >= '0' && c <= '9')) {
                throw new IllegalArgumentException("not a tag index: " + text);
            }
            out.add(new CipPath.Logical(CipPath.LogicalType.MEMBER, Long.parseLong(index)));
        }
    }

    private static boolean identifier(String s, boolean digitFirst) {
        if (s.isEmpty() || s.length() > MAX_NAME || !digitFirst && Character.isDigit(s.charAt(0))) {
            return false;
        }
        return s.chars().allMatch(c -> c == '_' || c < 0x80 && Character.isLetterOrDigit(c));
    }

    @Override
    public String toString() {
        return value;
    }
}
