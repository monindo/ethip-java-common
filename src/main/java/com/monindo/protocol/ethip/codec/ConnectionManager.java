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

    /** The service code of Forward_Close. */
    public static final int FORWARD_CLOSE = 0x4E;
    /** The service code of Unconnected_Send. */
    public static final int UNCONNECTED_SEND = 0x52;
    /** The service code of Forward_Open. */
    public static final int FORWARD_OPEN = 0x54;
    /** The service code of Large_Forward_Open. */
    public static final int LARGE_FORWARD_OPEN = 0x5B;
    /** Server direction, application trigger, class 3. */
    public static final int CLASS_3_TRIGGER = 0xA3;
    /** Client direction, cyclic trigger, class 1. */
    public static final int CLASS_1_TRIGGER = 0x01;
    /** Connection type: no connection in this direction. */
    public static final int NULL_CONNECTION = 0;
    /** Connection type: multicast. */
    public static final int MULTICAST = 1;
    /** Connection type: point to point. */
    public static final int POINT_TO_POINT = 2;
    /** Largest size of a Forward_Open; a larger connection needs Large_Forward_Open. */
    public static final int MAX_SMALL_SIZE = 0x1FF;
    /** General status: the Connection Manager refused the request; the extended status says why. */
    public static final int CONNECTION_FAILURE = 0x01;
    /** Extended status: a connection with this triad is open already. */
    public static final int CONNECTION_IN_USE = 0x0100;
    /** Extended status: the transport class or trigger is not supported. */
    public static final int TRANSPORT_NOT_SUPPORTED = 0x0103;
    /** Extended status: another originator owns the output. */
    public static final int OWNERSHIP_CONFLICT = 0x0106;
    /** Extended status: no connection has this triad. */
    public static final int CONNECTION_NOT_FOUND = 0x0107;
    /** Extended status: a connection parameter is not accepted. */
    public static final int INVALID_PARAMETER = 0x0108;
    /** Extended status: the connection size is not accepted. */
    public static final int INVALID_SIZE = 0x0109;
    /** Extended status: the electronic key names another vendor or product. */
    public static final int KEY_WRONG_VENDOR_OR_PRODUCT = 0x0114;
    /** Extended status: the electronic key names another device type. */
    public static final int KEY_WRONG_DEVICE_TYPE = 0x0115;
    /** Extended status: the electronic key names another revision. */
    public static final int KEY_WRONG_REVISION = 0x0116;
    /** Extended status: the packet interval or timeout is not supported. */
    public static final int RPI_NOT_SUPPORTED = 0x0111;
    /** Extended status: the packet interval differs from that of the running production. */
    public static final int RPI_NOT_ACCEPTABLE = 0x0112;
    /** Extended status: no free connection. */
    public static final int OUT_OF_CONNECTIONS = 0x0113;
    /** Extended status: the application path names nothing that the target offers. */
    public static final int INVALID_PATH = 0x0117;
    /** Extended status: a listen-only connection has no producing connection to join. */
    public static final int NO_OWNER = 0x0119;
    /** Extended status: the size from originator to target is wrong. */
    public static final int INVALID_OT_SIZE = 0x0127;
    /** Extended status: the size from target to originator is wrong. */
    public static final int INVALID_TO_SIZE = 0x0128;
    /** Extended status: the configuration data is wrong. */
    public static final int INVALID_CONFIGURATION = 0x0129;
    /** Extended status: the route names a link that the device does not have. */
    public static final int LINK_NOT_AVAILABLE = 0x0312;
    /** Extended status: the path holds a segment that the target does not read. */
    public static final int INVALID_SEGMENT = 0x0315;
    /** Point to point, low priority, variable size. */
    private static final int PARAMETERS_P2P_VARIABLE = 0x4200;
    private static final int PRIORITY_TICK = 0x0A;
    private static final int TIMEOUT_TICKS = 0x0E;

    /** The path of instance 1 of the Connection Manager object (class 0x06). */
    public static final CipPath PATH = CipPath.of(new ClassId(6), new InstanceId(1));

    private ConnectionManager() {
    }

    /**
     * The three numbers that name a connection.
     *
     * @param serial           the connection serial number, 0 to 0xFFFF
     * @param vendorId         the vendor id of the originator, 0 to 0xFFFF
     * @param originatorSerial the serial number of the originator, 0 to 0xFFFF_FFFF
     */
    public record Triad(int serial, int vendorId, long originatorSerial) {
    }

    /**
     * A Forward_Open or Large_Forward_Open request.
     *
     * @param large             {@code true} for Large_Forward_Open: 32-bit connection parameters
     * @param otConnectionId    the connection id from originator to target
     * @param toConnectionId    the connection id from target to originator
     * @param triad             the numbers that name the connection
     * @param timeoutMultiplier the code of the timeout: 0 for 4 times the packet interval, 1 for 8 times, and so on
     * @param otRpiMicros       the requested packet interval from originator to target, in microseconds
     * @param otParameters      network connection parameters from originator to target, 16 or 32 bits
     * @param toRpiMicros       the requested packet interval from target to originator, in microseconds
     * @param toParameters      network connection parameters from target to originator, 16 or 32 bits
     * @param transportTrigger  the transport class and trigger octet
     * @param connectionPath    the connection path, an even number of octets
     */
    public record ForwardOpen(boolean large, long otConnectionId, long toConnectionId, Triad triad,
            int timeoutMultiplier, long otRpiMicros, long otParameters, long toRpiMicros, long toParameters,
            int transportTrigger, CipData connectionPath) {

        /**
         * The class of the transport: the low four bits of the trigger.
         *
         * @return 0 to 15; 1 and 3 are the classes in use
         */
        public int transportClass() {
            return transportTrigger & 0x0F;
        }

        /**
         * {@return the connection type from originator to target: {@link #NULL_CONNECTION}, {@link #MULTICAST} or
         * {@link #POINT_TO_POINT}}
         */
        public int otType() {
            return type(otParameters, large);
        }

        /**
         * {@return the connection type from target to originator: {@link #NULL_CONNECTION}, {@link #MULTICAST} or
         * {@link #POINT_TO_POINT}}
         */
        public int toType() {
            return type(toParameters, large);
        }

        /** {@return {@code true} if the originator asks for a redundant owner connection} */
        public boolean redundantOwner() {
            return (otParameters >>> (large ? 31 : 15) & 1) != 0;
        }

        private static int type(long parameters, boolean large) {
            return (int) (parameters >>> (large ? 29 : 13) & 3);
        }

        /** {@return the connection size from originator to target, in octets} */
        public int otSize() {
            return size(otParameters, large);
        }

        /** {@return the connection size from target to originator, in octets} */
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
     * @param size     the connection size in octets
     * @param large    {@code true} for the 32-bit form of Large_Forward_Open
     * @return the parameters, 16 or 32 bits
     */
    public static long parameters(int type, int priority, int size, boolean large) {
        return large ? (long) type << 29 | (long) priority << 26 | size : (long) type << 13 | priority << 10 | size;
    }

    /**
     * The network connection parameters of a class 3 connection: point to point, low priority, variable size.
     *
     * @param size  the connection size in octets
     * @param large {@code true} for the 32-bit form of Large_Forward_Open
     * @return the parameters, 16 or 32 bits
     */
    public static long classThreeParameters(int size, boolean large) {
        return large ? (long) PARAMETERS_P2P_VARIABLE << 16 | size : PARAMETERS_P2P_VARIABLE | size;
    }

    /**
     * Encodes the request data of a Forward_Open or Large_Forward_Open.
     *
     * @param f the request
     * @return the request data, without the Message Router header
     */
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

    /**
     * Decodes the request data of a Forward_Open or Large_Forward_Open.
     *
     * @param data  the request data
     * @param large {@code true} for Large_Forward_Open
     * @return the request
     * @throws MalformedMessageException if the data is too short or too long
     */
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

    /**
     * The data of a successful Forward_Open reply.
     *
     * @param otConnectionId the connection id from originator to target
     * @param toConnectionId the connection id from target to originator
     * @param triad          the numbers that name the connection
     * @param otApiMicros    the actual packet interval from originator to target, in microseconds
     * @param toApiMicros    the actual packet interval from target to originator, in microseconds
     */
    public record Opened(long otConnectionId, long toConnectionId, Triad triad, long otApiMicros, long toApiMicros) {
    }

    /**
     * Encodes the data of a successful Forward_Open reply, with no application reply.
     *
     * @param o the reply
     * @return the reply data
     */
    public static CipData encode(Opened o) {
        Octets.Writer w = new Octets.Writer().u32(o.otConnectionId()).u32(o.toConnectionId());
        triad(w, o.triad());
        return w.u32(o.otApiMicros()).u32(o.toApiMicros()).u8(0).u8(0).toData();
    }

    /**
     * Decodes the data of a successful Forward_Open reply, and skips its application reply.
     *
     * @param data the reply data
     * @return the reply
     * @throws MalformedMessageException if the data is too short or too long
     */
    public static Opened decodeOpened(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        Opened o = new Opened(r.u32(), r.u32(), triad(r), r.u32(), r.u32());
        int words = r.u8();
        r.skip(1);
        r.skip(words * 2);
        r.end();
        return o;
    }

    /**
     * The data of a failed Forward_Open or Forward_Close reply.
     *
     * @param t the numbers that name the connection
     * @return the reply data
     */
    public static CipData failure(Triad t) {
        Octets.Writer w = new Octets.Writer();
        triad(w, t);
        return w.u8(0).u8(0).toData();
    }

    /**
     * Encodes the request data of a Forward_Close.
     *
     * @param t              the numbers that name the connection
     * @param connectionPath the connection path, an even number of octets
     * @return the request data
     */
    public static CipData encodeForwardClose(Triad t, CipData connectionPath) {
        Octets.Writer w = new Octets.Writer().u8(PRIORITY_TICK).u8(TIMEOUT_TICKS);
        triad(w, t);
        return w.u8(connectionPath.length() / 2).u8(0).data(connectionPath).toData();
    }

    /**
     * Decodes the request data of a Forward_Close.
     *
     * @param data the request data
     * @return the numbers that name the connection
     * @throws MalformedMessageException if the data is too short or too long
     */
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

    /**
     * Encodes the data of a successful Forward_Close reply.
     *
     * @param t the numbers that name the connection
     * @return the reply data
     */
    public static CipData forwardCloseReply(Triad t) {
        return failure(t);
    }

    /**
     * Decodes the data of a Forward_Close reply.
     *
     * @param data the reply data
     * @return the numbers that name the connection
     * @throws MalformedMessageException if the data is too short
     */
    public static Triad decodeClosed(CipData data) {
        return triad(Octets.Reader.of(data));
    }

    /**
     * Wraps a Message Router request for the node at the end of a route.
     *
     * @param request the request to send
     * @param route   the route to the node
     * @return the complete Unconnected_Send request
     */
    public static CipData unconnectedSend(CipData request, Route route) {
        byte[] path = EPath.encode(new CipPath(new ArrayList<>(route.hops())));
        Octets.Writer w = new Octets.Writer().u8(PRIORITY_TICK).u8(TIMEOUT_TICKS).u16(request.length())
                .data(request).zeros(request.length() % 2).u8(path.length / 2).u8(0).bytes(path);
        return MessageRouter.request(UNCONNECTED_SEND, PATH, w.toData());
    }

    /**
     * An unwrapped Unconnected_Send.
     *
     * @param request   the embedded request
     * @param routePath the route path, an even number of octets
     */
    public record Routed(CipData request, CipData routePath) {
    }

    /**
     * Decodes the request data of an Unconnected_Send.
     *
     * @param data the request data
     * @return the embedded request and the route path
     * @throws MalformedMessageException if the data is too short or too long, or if the embedded request is empty
     */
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
