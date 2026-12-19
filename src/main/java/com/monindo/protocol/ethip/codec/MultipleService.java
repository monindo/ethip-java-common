package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.util.ArrayList;
import java.util.List;

/** The data of a Multiple Service Packet: a count, offsets from the count, then the messages. */
public final class MultipleService {

    /** The service code of Multiple Service Packet. */
    public static final int SERVICE = 0x0A;
    /** The most messages in one packet. */
    public static final int MAX_SERVICES = 200;

    private MultipleService() {
    }

    /**
     * Encodes the data of a request or a reply.
     *
     * @param messages the Message Router messages
     * @return the octets
     * @throws IllegalArgumentException if there are more than {@link #MAX_SERVICES} messages, or an offset is more than
     *                                  0xFFFF
     */
    public static CipData encode(List<CipData> messages) {
        if (messages.size() > MAX_SERVICES) {
            throw new IllegalArgumentException("too many services");
        }
        Octets.Writer w = new Octets.Writer().u16(messages.size());
        int offset = 2 + 2 * messages.size();
        for (CipData m : messages) {
            if (offset > 0xFFFF) {
                throw new IllegalArgumentException("packet too long");
            }
            w.u16(offset);
            offset += m.length();
        }
        messages.forEach(w::data);
        return w.toData();
    }

    /**
     * Splits the data. Offsets must be in order, inside the data and after the offset table.
     *
     * @param data the data of a request or a reply
     * @return the Message Router messages
     * @throws MalformedMessageException if there are more than {@link #MAX_SERVICES} messages, or an offset is out of
     *                                   range
     */
    public static List<CipData> decode(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        int count = r.u16();
        if (count > MAX_SERVICES) {
            throw new MalformedMessageException("too many services");
        }
        int[] offsets = new int[count + 1];
        for (int i = 0; i < count; i++) {
            offsets[i] = r.u16();
        }
        offsets[count] = data.length();
        byte[] all = data.bytes();
        List<CipData> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (offsets[i] < 2 + 2 * count || offsets[i + 1] < offsets[i] || offsets[i + 1] > all.length) {
                throw new MalformedMessageException("service offset out of range");
            }
            out.add(CipData.of(java.util.Arrays.copyOfRange(all, offsets[i], offsets[i + 1])));
        }
        return out;
    }
}
