package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;

/** The 16-octet socket address of ListIdentity and of the Sockaddr Info items, in network byte order. */
public final class SockaddrInfo {

    private static final int FAMILY_INET = 2;

    private SockaddrInfo() {
    }

    /**
     * Encodes a socket address.
     *
     * @param address the address; an IPv6 address is sent as 0.0.0.0
     * @return the 16 octets
     */
    public static CipData encode(InetSocketAddress address) {
        Octets.Writer w = new Octets.Writer();
        write(w, address);
        return w.toData();
    }

    static void write(Octets.Writer w, InetSocketAddress address) {
        InetAddress ip = address.getAddress();
        byte[] ip4 = ip instanceof Inet4Address ? ip.getAddress() : new byte[4];
        w.u8(0).u8(FAMILY_INET).u8(address.getPort() >>> 8).u8(address.getPort()).bytes(ip4).zeros(8);
    }

    /**
     * Decodes a socket address. The family field is not checked.
     *
     * @param data the 16 octets
     * @return the address
     * @throws com.monindo.protocol.ethip.MalformedMessageException if the data is not 16 octets
     */
    public static InetSocketAddress decode(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        InetSocketAddress address = read(r);
        r.end();
        return address;
    }

    static InetSocketAddress read(Octets.Reader r) {
        r.skip(2);
        int port = r.u8() << 8 | r.u8();
        byte[] ip = r.bytes(4);
        r.skip(8);
        try {
            return new InetSocketAddress(InetAddress.getByAddress(ip), port);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
