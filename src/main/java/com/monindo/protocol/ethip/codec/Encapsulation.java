package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;

/**
 * One encapsulation message: the 24-octet header and its data.
 *
 * @param command       command code
 * @param session       session handle
 * @param status        status code
 * @param senderContext 8 octets that a reply echoes
 * @param options       options, zero in every message a node sends
 * @param data          command data
 */
public record Encapsulation(int command, long session, long status, long senderContext, long options, CipData data) {

    public static final int HEADER_OCTETS = 24;
    /** Largest length field that the header can carry and the framer accepts. */
    public static final int MAX_DATA_OCTETS = 65_511;

    public static final int NOP = 0x0000;
    public static final int LIST_SERVICES = 0x0004;
    public static final int LIST_IDENTITY = 0x0063;
    public static final int LIST_INTERFACES = 0x0064;
    public static final int REGISTER_SESSION = 0x0065;
    public static final int UNREGISTER_SESSION = 0x0066;
    public static final int SEND_RR_DATA = 0x006F;
    public static final int SEND_UNIT_DATA = 0x0070;

    public static final long SUCCESS = 0x0000;
    public static final long INVALID_COMMAND = 0x0001;
    public static final long INSUFFICIENT_MEMORY = 0x0002;
    public static final long INCORRECT_DATA = 0x0003;
    public static final long INVALID_SESSION = 0x0064;
    public static final long UNSUPPORTED_PROTOCOL = 0x0069;

    /**
     * A request with status 0 and options 0.
     *
     * @param command       the command code
     * @param session       the session handle, 0 before RegisterSession
     * @param senderContext the 8 octets that the reply echoes
     * @param data          the command data
     * @return the message
     */
    public static Encapsulation request(int command, long session, long senderContext, CipData data) {
        return new Encapsulation(command, session, 0, senderContext, 0, data);
    }

    /**
     * The reply to this message: same command and sender context.
     *
     * @param replySession the session handle of the reply
     * @param replyStatus  the status code of the reply
     * @param replyData    the command data of the reply
     * @return the reply
     */
    public Encapsulation reply(long replySession, long replyStatus, CipData replyData) {
        return new Encapsulation(command, replySession, replyStatus, senderContext, 0, replyData);
    }

    /**
     * Encodes the header and the data.
     *
     * @return the octets
     * @throws IllegalArgumentException if the data is longer than {@link #MAX_DATA_OCTETS}
     */
    public byte[] encode() {
        if (data.length() > MAX_DATA_OCTETS) {
            throw new IllegalArgumentException("encapsulation data too long: " + data.length());
        }
        return new Octets.Writer().u16(command).u16(data.length()).u32(session).u32(status).u64(senderContext)
                .u32(options).data(data).toBytes();
    }

    /**
     * Decodes exactly one message.
     *
     * @param message the octets of one message
     * @return the message
     * @throws MalformedMessageException if the octets are shorter than the header, or the length field does not match
     *                                   them
     */
    public static Encapsulation decode(byte[] message) {
        Octets.Reader r = new Octets.Reader(message);
        int command = r.u16();
        int length = r.u16();
        long session = r.u32();
        long status = r.u32();
        long context = r.u64();
        long options = r.u32();
        if (length != r.remaining()) {
            throw new MalformedMessageException("length field does not match the message");
        }
        return new Encapsulation(command, session, status, context, options, r.rest());
    }
}
