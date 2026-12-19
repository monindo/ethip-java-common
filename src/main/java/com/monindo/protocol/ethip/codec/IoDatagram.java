package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.util.List;

/**
 * One class 1 datagram on UDP 2222: a Sequenced Address item and a Connected Data item, without encapsulation
 * header.
 *
 * @param connectionId connection id of the direction
 * @param sequence     encapsulation sequence number, one more for each datagram of the producer
 * @param cipSequence  CIP sequence count, 16 bits
 * @param body         the run/idle header, when the connection uses one, then the application data
 */
public record IoDatagram(long connectionId, long sequence, int cipSequence, CipData body) {

    /** Octets of the run/idle header. */
    public static final int RUN_IDLE_OCTETS = 4;

    /** {@return the octets of the datagram} */
    public byte[] encode() {
        return Cpf.encode(List.of(
                new Cpf.Item(Cpf.SEQUENCED_ADDRESS, new Octets.Writer().u32(connectionId).u32(sequence).toData()),
                new Cpf.Item(Cpf.CONNECTED_DATA, new Octets.Writer().u16(cipSequence).data(body).toData())))
                .bytes();
    }

    /**
     * Decodes a datagram.
     *
     * @param octets the octets of the datagram
     * @return the datagram
     * @throws MalformedMessageException if the octets are not a Sequenced Address item and a Connected Data item
     */
    public static IoDatagram decode(byte[] octets) {
        List<Cpf.Item> items = Cpf.decode(new Octets.Reader(octets));
        if (items.size() != 2 || items.get(0).type() != Cpf.SEQUENCED_ADDRESS || items.get(0).data().length() != 8
                || items.get(1).type() != Cpf.CONNECTED_DATA) {
            throw new MalformedMessageException("not a class 1 datagram");
        }
        Octets.Reader address = Octets.Reader.of(items.get(0).data());
        Octets.Reader data = Octets.Reader.of(items.get(1).data());
        return new IoDatagram(address.u32(), address.u32(), data.u16(), data.rest());
    }

    /**
     * Whether a 32-bit sequence number comes after another one, across the wrap.
     *
     * @param sequence the sequence number received
     * @param previous the last sequence number accepted
     * @return {@code true} if {@code sequence} is newer, by less than 2<sup>31</sup>
     */
    public static boolean isAfter(long sequence, long previous) {
        return (int) (sequence - previous) > 0;
    }
}
