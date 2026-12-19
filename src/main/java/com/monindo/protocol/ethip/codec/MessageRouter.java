package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.CipStatus;
import java.util.ArrayList;
import java.util.List;

/** Message Router request and reply. */
public final class MessageRouter {

    /** The bit that a reply adds to the service code of its request. */
    public static final int REPLY_BIT = 0x80;

    private MessageRouter() {
    }

    /**
     * A request. The path stays encoded so that a server can answer a path error.
     *
     * @param service service octet, bit 7 included when the peer set it
     * @param path    encoded path
     * @param data    request data
     */
    public record Request(int service, CipData path, CipData data) {
    }

    /**
     * A reply.
     *
     * @param service service code without the reply bit
     * @param status  status
     * @param data    reply data
     */
    public record Reply(int service, CipStatus status, CipData data) {
    }

    /**
     * Encodes a request: the service code, the path size in words, the padded path and the data.
     *
     * @param service the service code, 0 to 0x7F
     * @param path    the path
     * @param data    the request data
     * @return the octets
     * @throws IllegalArgumentException if the encoded path is longer than {@link EPath#MAX_OCTETS}
     */
    public static CipData request(int service, CipPath path, CipData data) {
        byte[] p = EPath.encode(path);
        return new Octets.Writer().u8(service).u8(p.length / 2).bytes(p).data(data).toData();
    }

    /**
     * Decodes a request. It does not decode the path.
     *
     * @param octets the request
     * @return the request
     * @throws com.monindo.protocol.ethip.MalformedMessageException if the octets are shorter than the header and
     *                                                              the path
     */
    public static Request parseRequest(CipData octets) {
        Octets.Reader r = Octets.Reader.of(octets);
        int service = r.u8();
        CipData path = r.data(r.u8() * 2);
        return new Request(service, path, r.rest());
    }

    /**
     * Encodes a reply: the service code with {@link #REPLY_BIT}, the status and the data.
     *
     * @param reply the reply
     * @return the octets
     */
    public static CipData reply(Reply reply) {
        List<Integer> extended = reply.status().extended();
        Octets.Writer w = new Octets.Writer().u8(reply.service() | REPLY_BIT).u8(0).u8(reply.status().general())
                .u8(extended.size());
        extended.forEach(w::u16);
        return w.data(reply.data()).toData();
    }

    /**
     * Decodes a reply. The service code must have the reply bit.
     *
     * @param octets the reply
     * @return the reply
     * @throws com.monindo.protocol.ethip.MalformedMessageException if the reply bit is missing, or the octets are
     *                                                              shorter than the status
     */
    public static Reply parseReply(CipData octets) {
        return parseReply(octets, true);
    }

    /**
     * A reply, with a choice about the reply bit (0x80) of its service code.
     *
     * @param octets           the reply
     * @param replyBitRequired false to accept a service code without the reply bit, which some devices send
     * @return the reply
     */
    public static Reply parseReply(CipData octets, boolean replyBitRequired) {
        Octets.Reader r = Octets.Reader.of(octets);
        int service = r.u8();
        if (replyBitRequired && (service & REPLY_BIT) == 0) {
            throw new com.monindo.protocol.ethip.MalformedMessageException("not a reply");
        }
        r.skip(1);
        int general = r.u8();
        int words = r.u8();
        List<Integer> extended = new ArrayList<>(words);
        for (int i = 0; i < words; i++) {
            extended.add(r.u16());
        }
        return new Reply(service & 0x7F, new CipStatus(general, extended), r.rest());
    }
}
