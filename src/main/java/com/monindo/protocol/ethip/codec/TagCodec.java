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

    public static final int READ = 0x4C;
    public static final int WRITE = 0x4D;
    public static final int READ_MODIFY_WRITE = 0x4E;
    public static final int READ_FRAGMENTED = 0x52;
    public static final int WRITE_FRAGMENTED = 0x53;
    public static final int INSTANCE_LIST = 0x55;
    public static final int STRUCTURE = 0x02A0;
    public static final int SYMBOL_CLASS = 0x6B;
    public static final int TEMPLATE_CLASS = 0x6C;
    public static final int CHANGE_CLASS = 0xAC;

    private TagCodec() {
    }

    /**
     * The type field: an elementary code, or a structure handle.
     *
     * @param code   type code, {@link #STRUCTURE} for a structure
     * @param handle structure handle, 0 otherwise
     */
    public record Type(int code, int handle) {

        public static Type of(CipType type) {
            return new Type(type.code(), 0);
        }

        public static Type structure(int handle) {
            return new Type(STRUCTURE, handle);
        }

        public boolean isStructure() {
            return code == STRUCTURE;
        }

        public void write(Octets.Writer w) {
            w.u16(code);
            if (isStructure()) {
                w.u16(handle);
            }
        }

        public static Type read(Octets.Reader r) {
            int code = r.u16();
            return code == STRUCTURE ? structure(r.u16()) : new Type(code, 0);
        }
    }

    public static Type typeOf(TagValue value) {
        return switch (value.elements().get(0)) {
            case CipValue.Bool b -> Type.of(CipType.BOOL);
            case CipValue.Integral i -> Type.of(i.type());
            case CipValue.Floating f -> Type.of(f.type());
            case CipValue.Structure s -> Type.structure(s.handle());
        };
    }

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

    /** Decodes the octets of a whole value. A structure stays one element. */
    public static TagValue decodeValues(Type type, CipData data) {
        if (type.isStructure()) {
            return TagValue.of(new CipValue.Structure(type.handle(), data));
        }
        CipType t = CipType.ofCode(type.code())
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
