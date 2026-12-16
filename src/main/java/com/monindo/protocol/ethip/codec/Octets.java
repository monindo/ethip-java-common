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

        public Reader(byte[] data) {
            this(data.clone(), 0, data.length);
        }

        private Reader(byte[] data, int from, int end) {
            this.data = data;
            this.pos = from;
            this.end = end;
        }

        public static Reader of(CipData data) {
            byte[] b = data.bytes();
            return new Reader(b, 0, b.length);
        }

        public int remaining() {
            return end - pos;
        }

        public int position() {
            return pos;
        }

        private void require(int n) {
            if (n < 0 || n > end - pos) {
                throw new MalformedMessageException("message too short");
            }
        }

        public int u8() {
            require(1);
            return data[pos++] & 0xFF;
        }

        public int u16() {
            require(2);
            int v = (data[pos] & 0xFF) | (data[pos + 1] & 0xFF) << 8;
            pos += 2;
            return v;
        }

        public long u32() {
            long low = u16();
            return low | (long) u16() << 16;
        }

        public long u64() {
            long low = u32();
            return low | u32() << 32;
        }

        public byte[] bytes(int n) {
            require(n);
            byte[] out = Arrays.copyOfRange(data, pos, pos + n);
            pos += n;
            return out;
        }

        public CipData data(int n) {
            return CipData.of(bytes(n));
        }

        public CipData rest() {
            return data(remaining());
        }

        public void skip(int n) {
            require(n);
            pos += n;
        }

        /** A reader over the next {@code n} octets, which this reader skips. */
        public Reader slice(int n) {
            require(n);
            Reader r = new Reader(data, pos, pos + n);
            pos += n;
            return r;
        }

        public String latin1(int n) {
            return new String(bytes(n), StandardCharsets.ISO_8859_1);
        }

        /** Fails when octets are left over. */
        public void end() {
            if (remaining() != 0) {
                throw new MalformedMessageException("unexpected octets after the message");
            }
        }
    }

    /** A growing buffer of octets to send. */
    public static final class Writer {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        public Writer u8(int v) {
            out.write(v);
            return this;
        }

        public Writer u16(int v) {
            return u8(v).u8(v >>> 8);
        }

        public Writer u32(long v) {
            return u16((int) v).u16((int) (v >>> 16));
        }

        public Writer u64(long v) {
            return u32(v).u32(v >>> 32);
        }

        public Writer bytes(byte[] b) {
            out.writeBytes(b);
            return this;
        }

        public Writer data(CipData d) {
            return bytes(d.bytes());
        }

        public Writer zeros(int n) {
            for (int i = 0; i < n; i++) {
                out.write(0);
            }
            return this;
        }

        public Writer latin1(String s) {
            return bytes(s.getBytes(StandardCharsets.ISO_8859_1));
        }

        public int size() {
            return out.size();
        }

        public byte[] toBytes() {
            return out.toByteArray();
        }

        public CipData toData() {
            return CipData.of(out.toByteArray());
        }
    }
}
