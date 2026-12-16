package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.util.ArrayList;
import java.util.List;

/** The Common Packet Format: a count and typed items. */
public final class Cpf {

    public static final int NULL_ADDRESS = 0x0000;
    public static final int LIST_IDENTITY = 0x000C;
    public static final int CONNECTED_ADDRESS = 0x00A1;
    public static final int CONNECTED_DATA = 0x00B1;
    public static final int UNCONNECTED_DATA = 0x00B2;
    public static final int LIST_SERVICES = 0x0100;
    public static final int SOCKADDR_O_T = 0x8000;
    public static final int SOCKADDR_T_O = 0x8001;
    public static final int SEQUENCED_ADDRESS = 0x8002;

    /** Largest item count that is accepted. */
    public static final int MAX_ITEMS = 16;

    private Cpf() {
    }

    public record Item(int type, CipData data) {
    }

    public static CipData encode(List<Item> items) {
        Octets.Writer w = new Octets.Writer().u16(items.size());
        for (Item i : items) {
            w.u16(i.type()).u16(i.data().length()).data(i.data());
        }
        return w.toData();
    }

    /** Decodes a list that ends the message. */
    public static List<Item> decode(Octets.Reader r) {
        int count = r.u16();
        if (count > MAX_ITEMS) {
            throw new MalformedMessageException("too many items");
        }
        List<Item> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int type = r.u16();
            items.add(new Item(type, r.data(r.u16())));
        }
        r.end();
        return items;
    }

    /** The data of SendRRData and SendUnitData: interface handle 0, timeout, items. */
    public static CipData message(int timeoutSeconds, List<Item> items) {
        return new Octets.Writer().u32(0).u16(timeoutSeconds).data(encode(items)).toData();
    }

    public static List<Item> parseMessage(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        if (r.u32() != 0) {
            throw new MalformedMessageException("interface handle is not CIP");
        }
        r.u16();
        return decode(r);
    }

    public static CipData unconnected(int timeoutSeconds, CipData messageRouter) {
        return message(timeoutSeconds, List.of(new Item(NULL_ADDRESS, CipData.empty()),
                new Item(UNCONNECTED_DATA, messageRouter)));
    }

    public static CipData connected(long connectionId, int sequence, CipData messageRouter) {
        return message(0, List.of(new Item(CONNECTED_ADDRESS, new Octets.Writer().u32(connectionId).toData()),
                new Item(CONNECTED_DATA, new Octets.Writer().u16(sequence).data(messageRouter).toData())));
    }

    /** The Message Router octets of an unconnected message. */
    public static CipData unconnectedData(List<Item> items) {
        if (items.size() < 2 || items.get(0).type() != NULL_ADDRESS || items.get(0).data().length() != 0
                || items.get(1).type() != UNCONNECTED_DATA) {
            throw new MalformedMessageException("not an unconnected message");
        }
        return items.get(1).data();
    }

    /** A connected message: connection id, sequence count and Message Router octets. */
    public record Connected(long connectionId, int sequence, CipData messageRouter) {
    }

    public static Connected connectedData(List<Item> items) {
        if (items.size() != 2 || items.get(0).type() != CONNECTED_ADDRESS || items.get(0).data().length() != 4
                || items.get(1).type() != CONNECTED_DATA) {
            throw new MalformedMessageException("not a connected message");
        }
        Octets.Reader r = Octets.Reader.of(items.get(1).data());
        return new Connected(items.get(0).data().unsigned(0, 4), r.u16(), r.rest());
    }
}
