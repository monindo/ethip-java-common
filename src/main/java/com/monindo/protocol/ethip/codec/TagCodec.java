package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipType;
import com.monindo.protocol.ethip.CipValue;
import com.monindo.protocol.ethip.MalformedMessageException;
import com.monindo.protocol.ethip.TagValue;
import java.util.ArrayList;
import java.util.List;

/** The type field and the values of Logix tag services. */
public final class TagCodec {

    /** The service code of Read Tag. */
    public static final int READ = 0x4C;
    /** The service code of Write Tag. */
    public static final int WRITE = 0x4D;
    /** The service code of Read Modify Write Tag. */
    public static final int READ_MODIFY_WRITE = 0x4E;
    /** The service code of Read Tag Fragmented. */
    public static final int READ_FRAGMENTED = 0x52;
    /** The service code of Write Tag Fragmented. */
    public static final int WRITE_FRAGMENTED = 0x53;
    /** The service code of Get Instance Attribute List, which lists the tags. */
    public static final int INSTANCE_LIST = 0x55;
    /** The type code of a structure: a structure handle follows it. */
    public static final int STRUCTURE = 0x02A0;
    /** The class of the Symbol object: one instance for each tag. */
    public static final int SYMBOL_CLASS = 0x6B;
    /** The class of the Template object: one instance for each structure definition. */
    public static final int TEMPLATE_CLASS = 0x6C;
    /** The class that holds the change counters of the controller. */
    public static final int CHANGE_CLASS = 0xAC;
    /** Bits 8 to 10 of the type field of a BOOL: the number of its bit in the octet that holds it. */
    private static final int BOOL_BIT_NUMBER = 0x0700;

    private TagCodec() {
    }

    /**
     * The type field: an elementary code, or a structure handle.
     *
     * @param code   type code, {@link #STRUCTURE} for a structure
     * @param handle structure handle, 0 otherwise
     */
    public record Type(int code, int handle) {

        /**
         * {@return the type field of an elementary type}
         *
         * @param type the type
         */
        public static Type of(CipType type) {
            return new Type(type.code(), 0);
        }

        /**
         * {@return the type field of a structure}
         *
         * @param handle the structure handle, 0 to 0xFFFF
         */
        public static Type structure(int handle) {
            return new Type(STRUCTURE, handle);
        }

        /** {@return {@code true} for a structure} */
        public boolean isStructure() {
            return code == STRUCTURE;
        }

        /**
         * Writes the type field: 2 octets, or 4 for a structure.
         *
         * @param w the writer
         */
        public void write(Octets.Writer w) {
            w.u16(code);
            if (isStructure()) {
                w.u16(handle);
            }
        }

        /**
         * Reads a type field: 2 octets, or 4 for a structure.
         *
         * @param r the reader
         * @return the type field
         * @throws MalformedMessageException if octets are missing
         */
        public static Type read(Octets.Reader r) {
            int code = r.u16();
            return code == STRUCTURE ? structure(r.u16()) : new Type(code, 0);
        }
    }

    /**
     * {@return the type field of a value, from its first element}
     *
     * @param value the value
     */
    public static Type typeOf(TagValue value) {
        return switch (value.elements().get(0)) {
            case CipValue.Bool b -> Type.of(CipType.BOOL);
            case CipValue.Integral i -> Type.of(i.type());
            case CipValue.Floating f -> Type.of(f.type());
            case CipValue.Structure s -> Type.structure(s.handle());
        };
    }

    /**
     * Encodes the elements of a value, in order: one octet for a BOOL, little-endian for the other types.
     *
     * @param value the value
     * @return the octets
     */
    public static CipData encodeValues(TagValue value) {
        Octets.Writer w = new Octets.Writer();
        for (CipValue v : value.elements()) {
            switch (v) {
                case CipValue.Bool b -> w.u8(b.value() ? 0xFF : 0);
                case CipValue.Integral i -> integral(w, i.type().size(), i.value());
                case CipValue.Floating f -> {
                    if (f.type() == CipType.REAL) {
                        w.u32(Float.floatToRawIntBits((float) f.value()));
                    } else {
                        w.u64(Double.doubleToRawLongBits(f.value()));
                    }
                }
                case CipValue.Structure s -> w.data(s.data());
            }
        }
        return w.toData();
    }

    private static void integral(Octets.Writer w, int size, long value) {
        for (int i = 0; i < size; i++) {
            w.u8((int) (value >>> (8 * i)));
        }
    }

    /**
     * Decodes the octets of a whole value. A structure stays one element.
     *
     * <p>The type field of a BOOL can give the number of its bit, 0 to 7, in bits 8 to 10: a controller answers
     * {@code 0x03C1} for a BOOL that is bit 3 of its octet. Such a field decodes as a BOOL. Each non-zero octet is
     * {@code true}.
     *
     * @param type the type field
     * @param data the octets of all the elements
     * @return the value
     * @throws MalformedMessageException if the type is not supported, or the length does not fit the type
     */
    public static TagValue decodeValues(Type type, CipData data) {
        if (type.isStructure()) {
            return TagValue.of(new CipValue.Structure(type.handle(), data));
        }
        boolean bool = (type.code() & ~BOOL_BIT_NUMBER) == CipType.BOOL.code();
        CipType t = bool ? CipType.BOOL : CipType.ofCode(type.code())
                .orElseThrow(() -> new MalformedMessageException("unsupported data type " + type.code()));
        if (data.length() == 0 || data.length() % t.size() != 0 || data.length() / t.size() > TagValue.MAX_ELEMENTS) {
            throw new MalformedMessageException("value length does not fit the data type");
        }
        Octets.Reader r = Octets.Reader.of(data);
        List<CipValue> out = new ArrayList<>(data.length() / t.size());
        while (r.remaining() > 0) {
            out.add(element(t, r));
        }
        return new TagValue(out);
    }

    private static CipValue element(CipType t, Octets.Reader r) {
        return switch (t) {
            case BOOL -> new CipValue.Bool(r.u8() != 0);
            case SINT -> new CipValue.Integral(t, (byte) r.u8());
            case INT -> new CipValue.Integral(t, (short) r.u16());
            case DINT -> new CipValue.Integral(t, (int) r.u32());
            case USINT, BYTE -> new CipValue.Integral(t, r.u8());
            case UINT, WORD -> new CipValue.Integral(t, r.u16());
            case UDINT, DWORD -> new CipValue.Integral(t, r.u32());
            case LINT, ULINT, LWORD -> new CipValue.Integral(t, r.u64());
            case REAL -> new CipValue.Floating(t, Float.intBitsToFloat((int) r.u32()));
            case LREAL -> new CipValue.Floating(t, Double.longBitsToDouble(r.u64()));
        };
    }
}
