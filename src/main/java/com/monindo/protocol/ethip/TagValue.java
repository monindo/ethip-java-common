package com.monindo.protocol.ethip;

import java.util.List;

/**
 * The value of a tag or of array elements.
 *
 * @param elements one value per element, all of one type; a structure value holds all its elements
 */
public record TagValue(List<CipValue> elements) {

    /** Largest element count of one request. */
    public static final int MAX_ELEMENTS = 0xFFFF;

    /** Checks that the elements have one type. */
    public TagValue {
        elements = List.copyOf(elements);
        if (elements.isEmpty() || elements.size() > MAX_ELEMENTS) {
            throw new IllegalArgumentException("element count out of range");
        }
        int code = typeCode(elements.get(0));
        for (CipValue v : elements) {
            if (typeCode(v) != code) {
                throw new IllegalArgumentException("elements of different types");
            }
        }
    }

    /**
     * One value.
     *
     * @param value the value
     * @return the tag value
     */
    public static TagValue of(CipValue value) {
        return new TagValue(List.of(value));
    }

    /**
     * One integer value.
     *
     * @param type  data type
     * @param value the value
     * @return the tag value
     */
    public static TagValue of(CipType type, long value) {
        return of(new CipValue.Integral(type, value));
    }

    private static int typeCode(CipValue v) {
        return switch (v) {
            case CipValue.Bool b -> CipType.BOOL.code();
            case CipValue.Integral i -> i.type().code();
            case CipValue.Floating f -> f.type().code();
            case CipValue.Structure s -> 0x0200_0000 | s.handle();
        };
    }
}
