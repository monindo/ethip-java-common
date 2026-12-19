package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.util.ArrayList;
import java.util.List;

/** The Common Packet Format: a count and typed items. */
public final class Cpf {

    /** Item type: null address, for an unconnected message. */
    public static final int NULL_ADDRESS = 0x0000;
    /** Item type: the identity of a device, in a ListIdentity reply. */
    public static final int LIST_IDENTITY = 0x000C;
    /** Item type: connected address, a connection id. */
    public static final int CONNECTED_ADDRESS = 0x00A1;
    /** Item type: connected data, a sequence count and a Message Router message. */
    public static final int CONNECTED_DATA = 0x00B1;
    /** Item type: unconnected data, a Message Router message. */
    public static final int UNCONNECTED_DATA = 0x00B2;
    /** Item type: a communication service, in a ListServices reply. */
    public static final int LIST_SERVICES = 0x0100;
    /** Item type: socket address from originator to target. */
    public static final int SOCKADDR_O_T = 0x8000;
    /** Item type: socket address from target to originator. */
    public static final int SOCKADDR_T_O = 0x8001;
    /** Item type: sequenced address, a connection id and a sequence number. */
    public static final int SEQUENCED_ADDRESS = 0x8002;

    /** Largest item count that is accepted. */
    public static final int MAX_ITEMS = 16;

    private Cpf() {
    }

    /**
     * One item.
     *
     * @param type the item type, 0 to 0xFFFF
     * @param data the item data, at most 0xFFFF octets
     */
    public record Item(int type, CipData data) {
    }

    /**
     * Encodes a list: the count, then each item with its type and length.
     *
     * @param items the items
     * @return the octets
     */
    public static CipData encode(List<Item> items) {
        Octets.Writer w = new Octets.Writer().u16(items.size());
        for (Item i : items) {
            w.u16(i.type()).u16(i.data().length()).data(i.data());
        }
        return w.toData();
    }

    /**
     * Decodes a list that ends the message.
     *
     * @param r the reader, at the count of the list
     * @return the items
     * @throws MalformedMessageException if there are more than {@link #MAX_ITEMS} items, or octets are missing or left
     *                                   over
     */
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

    /**
     * The data of SendRRData and SendUnitData: interface handle 0, timeout, items.
     *
     * @param timeoutSeconds the timeout field, 0 to 0xFFFF
     * @param items          the items
     * @return the octets
     */
    public static CipData message(int timeoutSeconds, List<Item> items) {
        return new Octets.Writer().u32(0).u16(timeoutSeconds).data(encode(items)).toData();
    }

    /**
     * Decodes the data of SendRRData and SendUnitData.
     *
     * @param data the data of the encapsulation message
     * @return the items
     * @throws MalformedMessageException if the interface handle is not 0, or the list is not valid
     */
    public static List<Item> parseMessage(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        if (r.u32() != 0) {
            throw new MalformedMessageException("interface handle is not CIP");
        }
        r.u16();
        return decode(r);
    }

    /**
     * The data of SendRRData for an unconnected message: a null address item and an unconnected data item.
     *
     * @param timeoutSeconds the timeout field, 0 to 0xFFFF
     * @param messageRouter  the Message Router message
     * @return the octets
     */
    public static CipData unconnected(int timeoutSeconds, CipData messageRouter) {
        return message(timeoutSeconds, List.of(new Item(NULL_ADDRESS, CipData.empty()),
                new Item(UNCONNECTED_DATA, messageRouter)));
    }

    /**
     * The data of SendUnitData for a connected message: a connected address item and a connected data item.
     *
     * @param connectionId  the connection id
     * @param sequence      the sequence count, 0 to 0xFFFF
     * @param messageRouter the Message Router message
     * @return the octets
     */
    public static CipData connected(long connectionId, int sequence, CipData messageRouter) {
        return message(0, List.of(new Item(CONNECTED_ADDRESS, new Octets.Writer().u32(connectionId).toData()),
                new Item(CONNECTED_DATA, new Octets.Writer().u16(sequence).data(messageRouter).toData())));
    }

    /**
     * The Message Router octets of an unconnected message.
     *
     * @param items the items of the message
     * @return the data of the unconnected data item
     * @throws MalformedMessageException if the items are not a null address item followed by an unconnected data item
     */
    public static CipData unconnectedData(List<Item> items) {
        if (items.size() < 2 || items.get(0).type() != NULL_ADDRESS || items.get(0).data().length() != 0
                || items.get(1).type() != UNCONNECTED_DATA) {
            throw new MalformedMessageException("not an unconnected message");
        }
        return items.get(1).data();
    }

    /**
     * A connected message: connection id, sequence count and Message Router octets.
     *
     * @param connectionId  the connection id
     * @param sequence      the sequence count, 0 to 0xFFFF
     * @param messageRouter the Message Router message
     */
    public record Connected(long connectionId, int sequence, CipData messageRouter) {
    }

    /**
     * Decodes a connected message.
     *
     * @param items the items of the message
     * @return the connection id, the sequence count and the Message Router message
     * @throws MalformedMessageException if the items are not a connected address item and a connected data item
     */
    public static Connected connectedData(List<Item> items) {
        if (items.size() != 2 || items.get(0).type() != CONNECTED_ADDRESS || items.get(0).data().length() != 4
                || items.get(1).type() != CONNECTED_DATA) {
            throw new MalformedMessageException("not a connected message");
        }
        Octets.Reader r = Octets.Reader.of(items.get(1).data());
        return new Connected(items.get(0).data().unsigned(0, 4), r.u16(), r.rest());
    }
}
