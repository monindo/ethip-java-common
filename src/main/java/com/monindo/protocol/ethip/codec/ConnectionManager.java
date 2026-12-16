package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.ClassId;
import com.monindo.protocol.ethip.InstanceId;
import com.monindo.protocol.ethip.MalformedMessageException;
import com.monindo.protocol.ethip.Route;
import java.util.ArrayList;

/** Forward_Open, Large_Forward_Open, Forward_Close and Unconnected_Send. */
public final class ConnectionManager {

    public static final int FORWARD_CLOSE = 0x4E;
    public static final int UNCONNECTED_SEND = 0x52;
    public static final int FORWARD_OPEN = 0x54;
    public static final int LARGE_FORWARD_OPEN = 0x5B;
    /** Server direction, application trigger, class 3. */
    public static final int CLASS_3_TRIGGER = 0xA3;
    /** Client direction, cyclic trigger, class 1. */
    public static final int CLASS_1_TRIGGER = 0x01;
    public static final int NULL_CONNECTION = 0;
    public static final int MULTICAST = 1;
    public static final int POINT_TO_POINT = 2;
    /** Largest size of a Forward_Open; a larger connection needs Large_Forward_Open. */
    public static final int MAX_SMALL_SIZE = 0x1FF;
    /** Point to point, low priority, variable size. */
    private static final int PARAMETERS_P2P_VARIABLE = 0x4200;
    private static final int PRIORITY_TICK = 0x0A;
    private static final int TIMEOUT_TICKS = 0x0E;

    public static final CipPath PATH = CipPath.of(new ClassId(6), new InstanceId(1));

    private ConnectionManager() {
    }

    /** The three numbers that name a connection. */
    public record Triad(int serial, int vendorId, long originatorSerial) {
    }

    /**
     * A Forward_Open or Large_Forward_Open request.
     *
     * @param otParameters network connection parameters, 16 or 32 bits
     */
    public record ForwardOpen(boolean large, long otConnectionId, long toConnectionId, Triad triad,
            int timeoutMultiplier, long otRpiMicros, long otParameters, long toRpiMicros, long toParameters,
            int transportTrigger, CipData connectionPath) {

        /** The class of the transport: the low four bits of the trigger. */
        public int transportClass() {
            return transportTrigger & 0x0F;
        }

        public int otType() {
            return type(otParameters, large);
        }

        public int toType() {
            return type(toParameters, large);
        }

        public boolean redundantOwner() {
            return (otParameters >>> (large ? 31 : 15) & 1) != 0;
        }

        private static int type(long parameters, boolean large) {
            return (int) (parameters >>> (large ? 29 : 13) & 3);
        }

        public int otSize() {
            return size(otParameters, large);
        }

        public int toSize() {
            return size(toParameters, large);
        }

        private static int size(long parameters, boolean large) {
            return (int) (parameters & (large ? 0xFFFF : 0x1FF));
        }
    }

    /**
     * The network connection parameters of an exclusive, fixed or variable connection.
     *
     * @param type     {@link #NULL_CONNECTION}, {@link #MULTICAST} or {@link #POINT_TO_POINT}
     * @param priority 0 low, 1 high, 2 scheduled, 3 urgent
     */
    public static long parameters(int type, int priority, int size, boolean large) {
        return large ? (long) type << 29 | (long) priority << 26 | size : (long) type << 13 | priority << 10 | size;
    }

    public static long classThreeParameters(int size, boolean large) {
        return large ? (long) PARAMETERS_P2P_VARIABLE << 16 | size : PARAMETERS_P2P_VARIABLE | size;
    }

    public static CipData encode(ForwardOpen f) {
        Octets.Writer w = new Octets.Writer().u8(PRIORITY_TICK).u8(TIMEOUT_TICKS).u32(f.otConnectionId())
                .u32(f.toConnectionId());
        triad(w, f.triad());
        w.u8(f.timeoutMultiplier()).zeros(3).u32(f.otRpiMicros());
        parameters(w, f.otParameters(), f.large());
        w.u32(f.toRpiMicros());
        parameters(w, f.toParameters(), f.large());
        w.u8(f.transportTrigger()).u8(f.connectionPath().length() / 2).data(f.connectionPath());
        return w.toData();
    }

    public static ForwardOpen decodeForwardOpen(CipData data, boolean large) {
        Octets.Reader r = Octets.Reader.of(data);
        r.skip(2);
        long ot = r.u32();
        long to = r.u32();
        Triad triad = triad(r);
        int multiplier = r.u8();
        r.skip(3);
        long otRpi = r.u32();
        long otParameters = large ? r.u32() : r.u16();
        long toRpi = r.u32();
        long toParameters = large ? r.u32() : r.u16();
        int trigger = r.u8();
        CipData path = r.data(r.u8() * 2);
        r.end();
        return new ForwardOpen(large, ot, to, triad, multiplier, otRpi, otParameters, toRpi, toParameters, trigger,
                path);
    }

    private static void parameters(Octets.Writer w, long value, boolean large) {
        if (large) {
            w.u32(value);
        } else {
            w.u16((int) value);
        }
    }

    private static void triad(Octets.Writer w, Triad t) {
        w.u16(t.serial()).u16(t.vendorId()).u32(t.originatorSerial());
    }

    private static Triad triad(Octets.Reader r) {
        return new Triad(r.u16(), r.u16(), r.u32());
    }

    /** The data of a successful Forward_Open reply. */
    public record Opened(long otConnectionId, long toConnectionId, Triad triad, long otApiMicros, long toApiMicros) {
    }

    public static CipData encode(Opened o) {
        Octets.Writer w = new Octets.Writer().u32(o.otConnectionId()).u32(o.toConnectionId());
        triad(w, o.triad());
        return w.u32(o.otApiMicros()).u32(o.toApiMicros()).u8(0).u8(0).toData();
    }

    public static Opened decodeOpened(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        Opened o = new Opened(r.u32(), r.u32(), triad(r), r.u32(), r.u32());
        int words = r.u8();
        r.skip(1);
        r.skip(words * 2);
        r.end();
        return o;
    }

    /** The data of a failed Forward_Open or Forward_Close reply. */
    public static CipData failure(Triad t) {
        Octets.Writer w = new Octets.Writer();
        triad(w, t);
        return w.u8(0).u8(0).toData();
    }

    public static CipData encodeForwardClose(Triad t, CipData connectionPath) {
        Octets.Writer w = new Octets.Writer().u8(PRIORITY_TICK).u8(TIMEOUT_TICKS);
        triad(w, t);
        return w.u8(connectionPath.length() / 2).u8(0).data(connectionPath).toData();
    }

    public static Triad decodeForwardClose(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        r.skip(2);
        Triad t = triad(r);
        int words = r.u8();
        r.skip(1);
        r.skip(words * 2);
        r.end();
        return t;
    }

    public static CipData forwardCloseReply(Triad t) {
        return failure(t);
    }

    public static Triad decodeClosed(CipData data) {
        return triad(Octets.Reader.of(data));
    }

    /** Wraps a Message Router request for the node at the end of a route. */
    public static CipData unconnectedSend(CipData request, Route route) {
        byte[] path = EPath.encode(new CipPath(new ArrayList<>(route.hops())));
        Octets.Writer w = new Octets.Writer().u8(PRIORITY_TICK).u8(TIMEOUT_TICKS).u16(request.length())
                .data(request).zeros(request.length() % 2).u8(path.length / 2).u8(0).bytes(path);
        return MessageRouter.request(UNCONNECTED_SEND, PATH, w.toData());
    }

    /** An unwrapped Unconnected_Send. */
    public record Routed(CipData request, CipData routePath) {
    }

    public static Routed decodeUnconnectedSend(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        r.skip(2);
        int length = r.u16();
        if (length == 0) {
            throw new MalformedMessageException("empty embedded request");
        }
        CipData request = r.data(length);
        r.skip(length % 2);
        int words = r.u8();
        r.skip(1);
        CipData path = r.data(words * 2);
        r.end();
        return new Routed(request, path);
    }
}
