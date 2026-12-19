package com.monindo.protocol.ethip;

import java.util.List;

/**
 * The value of a tag, or of a range of array elements: one or more values of one type.
 *
 * <p>A tag that is not an array has one element. A read of an array gives one element for each array element that
 * it asks for. A structure is the exception: one {@link CipValue.Structure} holds the octets of all the elements.
 * {@snippet class=JavadocSnippetsTest region=values}
 *
 * @param elements the values, 1 to {@link #MAX_ELEMENTS}, all of one type; copied
 * @see CipValue
 */
public record TagValue(List<CipValue> elements) {

    /** Largest number of elements in one value, which is also the largest element count of one request. */
    public static final int MAX_ELEMENTS = 0xFFFF;

    /**
     * Checks the number of elements and that they have one type. Two structures have one type when they have the
     * same handle.
     *
     * @throws IllegalArgumentException if there is no element, more than {@link #MAX_ELEMENTS}, or elements of
     *                                  different types
     * @throws NullPointerException     if {@code elements} or one of its elements is {@code null}
     */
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
     * Returns a value with one element.
     *
     * @param value the value
     * @return the tag value
     */
    public static TagValue of(CipValue value) {
        return new TagValue(List.of(value));
    }

    /**
     * Returns a value with one integer or bit string element, for example {@code TagValue.of(CipType.DINT, 42)}.
     *
     * @param type  an integer or bit string type
     * @param value the value; it must fit the type
     * @return the tag value
     * @throws IllegalArgumentException if {@code type} is not an integer or bit string type, or if {@code value}
     *                                  does not fit it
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
