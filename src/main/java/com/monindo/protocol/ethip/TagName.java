package com.monindo.protocol.ethip;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The name of a controller tag, with its array indices and structure members, for example {@code Counter},
 * {@code Fans[1].Speed}, {@code Grid[2,3]} or {@code Program:Main.Count}.
 *
 * <p>The syntax:
 * <ul>
 * <li>Dots separate the parts of the name: the tag, then its structure members.</li>
 * <li>A part is a name of 1 to 40 ASCII letters, digits and underscores. It does not start with a digit.</li>
 * <li>A part can end with 1 to 3 indices in brackets, separated by commas, for example {@code Grid[2,3]}. An index
 *     is a decimal number.</li>
 * <li>A program tag starts with the program: {@code Program:Main.Count} is the tag {@code Count} of the program
 *     {@code Main}.</li>
 * <li>A name has at most 16 parts and 512 characters.</li>
 * </ul>
 *
 * <p>The constructor checks the syntax only. The controller tells whether the tag exists.
 * {@snippet class=JavadocSnippetsTest region=addresses}
 *
 * @param value the text of the name
 */
public record TagName(String value) {

    private static final int MAX_NAME = 40;
    private static final int MAX_DIMENSIONS = 3;
    private static final int MAX_PARTS = 16;

    /**
     * Checks the syntax.
     *
     * @throws IllegalArgumentException if {@code value} does not follow the syntax of a tag name
     * @throws NullPointerException     if {@code value} is {@code null}
     */
    public TagName {
        Objects.requireNonNull(value, "value");
        parse(value);
    }

    /**
     * Returns the path of the tag: one {@link CipPath.Symbol} segment for each part and one
     * {@link CipPath.LogicalType#MEMBER} segment for each index. For example, {@code Program:Main.Fans[2].Speed}
     * gives four segments: {@code Program:Main}, {@code Fans}, member 2 and {@code Speed}.
     *
     * @return the segments, in order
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

    /**
     * Returns the name as it was given.
     *
     * @return the text of the name
     */
    @Override
    public String toString() {
        return value;
    }
}
