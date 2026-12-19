package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Little-endian reader and writer. Every read checks the octets that remain first. */
public final class Octets {

    private Octets() {
    }

    /** A bounds-checked cursor over received octets. */
    public static final class Reader {

        private final byte[] data;
        private final int end;
        private int pos;

        /**
         * A reader over a copy of the octets.
         *
         * @param data the octets
         */
        public Reader(byte[] data) {
            this(data.clone(), 0, data.length);
        }

        private Reader(byte[] data, int from, int end) {
            this.data = data;
            this.pos = from;
            this.end = end;
        }

        /**
         * {@return a reader over the octets of the data}
         *
         * @param data the octets
         */
        public static Reader of(CipData data) {
            byte[] b = data.bytes();
            return new Reader(b, 0, b.length);
        }

        /** {@return the number of octets not read yet} */
        public int remaining() {
            return end - pos;
        }

        /** {@return the number of octets read, from the start of this reader} */
        public int position() {
            return pos;
        }

        private void require(int n) {
            if (n < 0 || n > end - pos) {
                throw new MalformedMessageException("message too short");
            }
        }

        /**
         * Reads one octet.
         *
         * @return 0 to 0xFF
         * @throws MalformedMessageException if no octet remains
         */
        public int u8() {
            require(1);
            return data[pos++] & 0xFF;
        }

        /**
         * Reads an unsigned 16-bit integer.
         *
         * @return 0 to 0xFFFF
         * @throws MalformedMessageException if fewer than 2 octets remain
         */
        public int u16() {
            require(2);
            int v = (data[pos] & 0xFF) | (data[pos + 1] & 0xFF) << 8;
            pos += 2;
            return v;
        }

        /**
         * Reads an unsigned 32-bit integer.
         *
         * @return 0 to 0xFFFF_FFFF
         * @throws MalformedMessageException if fewer than 4 octets remain
         */
        public long u32() {
            long low = u16();
            return low | (long) u16() << 16;
        }

        /**
         * Reads a 64-bit integer.
         *
         * @return the 64 bits, as a signed long
         * @throws MalformedMessageException if fewer than 8 octets remain
         */
        public long u64() {
            long low = u32();
            return low | u32() << 32;
        }

        /**
         * Reads octets.
         *
         * @param n the number of octets
         * @return a copy of the octets
         * @throws MalformedMessageException if {@code n} is negative or more than the octets that remain
         */
        public byte[] bytes(int n) {
            require(n);
            byte[] out = Arrays.copyOfRange(data, pos, pos + n);
            pos += n;
            return out;
        }

        /**
         * Reads octets.
         *
         * @param n the number of octets
         * @return the octets
         * @throws MalformedMessageException if {@code n} is negative or more than the octets that remain
         */
        public CipData data(int n) {
            return CipData.of(bytes(n));
        }

        /** {@return all the octets that remain} */
        public CipData rest() {
            return data(remaining());
        }

        /**
         * Skips octets.
         *
         * @param n the number of octets
         * @throws MalformedMessageException if {@code n} is negative or more than the octets that remain
         */
        public void skip(int n) {
            require(n);
            pos += n;
        }

        /**
         * A reader over the next {@code n} octets, which this reader skips.
         *
         * @param n the number of octets
         * @return the new reader
         * @throws MalformedMessageException if {@code n} is negative or more than the octets that remain
         */
        public Reader slice(int n) {
            require(n);
            Reader r = new Reader(data, pos, pos + n);
            pos += n;
            return r;
        }

        /**
         * Reads a text of ISO 8859-1 characters, one octet each.
         *
         * @param n the number of octets
         * @return the text
         * @throws MalformedMessageException if {@code n} is negative or more than the octets that remain
         */
        public String latin1(int n) {
            return new String(bytes(n), StandardCharsets.ISO_8859_1);
        }

        /**
         * Fails when octets are left over.
         *
         * @throws MalformedMessageException if octets remain
         */
        public void end() {
            if (remaining() != 0) {
                throw new MalformedMessageException("unexpected octets after the message");
            }
        }
    }

    /** A growing buffer of octets to send. */
    public static final class Writer {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        /** An empty writer. */
        public Writer() {
        }

        /**
         * Appends one octet.
         *
         * @param v the value; only its low 8 bits are used
         * @return this writer
         */
        public Writer u8(int v) {
            out.write(v);
            return this;
        }

        /**
         * Appends a 16-bit integer.
         *
         * @param v the value; only its low 16 bits are used
         * @return this writer
         */
        public Writer u16(int v) {
            return u8(v).u8(v >>> 8);
        }

        /**
         * Appends a 32-bit integer.
         *
         * @param v the value; only its low 32 bits are used
         * @return this writer
         */
        public Writer u32(long v) {
            return u16((int) v).u16((int) (v >>> 16));
        }

        /**
         * Appends a 64-bit integer.
         *
         * @param v the value
         * @return this writer
         */
        public Writer u64(long v) {
            return u32(v).u32(v >>> 32);
        }

        /**
         * Appends octets.
         *
         * @param b the octets
         * @return this writer
         */
        public Writer bytes(byte[] b) {
            out.writeBytes(b);
            return this;
        }

        /**
         * Appends octets.
         *
         * @param d the octets
         * @return this writer
         */
        public Writer data(CipData d) {
            return bytes(d.bytes());
        }

        /**
         * Appends zero octets.
         *
         * @param n the number of octets
         * @return this writer
         */
        public Writer zeros(int n) {
            for (int i = 0; i < n; i++) {
                out.write(0);
            }
            return this;
        }

        /**
         * Appends a text as ISO 8859-1 characters, one octet each.
         *
         * @param s the text; a character outside ISO 8859-1 becomes {@code ?}
         * @return this writer
         */
        public Writer latin1(String s) {
            return bytes(s.getBytes(StandardCharsets.ISO_8859_1));
        }

        /** {@return the number of octets written} */
        public int size() {
            return out.size();
        }

        /** {@return a copy of the octets written} */
        public byte[] toBytes() {
            return out.toByteArray();
        }

        /** {@return the octets written} */
        public CipData toData() {
            return CipData.of(out.toByteArray());
        }
    }
}
