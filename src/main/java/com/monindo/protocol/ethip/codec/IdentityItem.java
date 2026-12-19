package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.DeviceIdentity;
import java.net.InetSocketAddress;

/** The ListIdentity item and the ListServices item. */
public final class IdentityItem {

    /** The encapsulation protocol version in the items. */
    public static final int PROTOCOL_VERSION = 1;
    /** Capability flag: CIP encapsulation over TCP. */
    public static final int CAPABILITY_CIP_TCP = 0x0020;
    /** Capability flag: class 0 and class 1 connections over UDP. */
    public static final int CAPABILITY_CIP_UDP = 0x0100;

    private IdentityItem() {
    }

    /**
     * A decoded ListIdentity item.
     *
     * @param address  socket address that the device announces
     * @param identity identity of the device
     */
    public record Decoded(InetSocketAddress address, DeviceIdentity identity) {
    }

    /**
     * Encodes a ListIdentity item.
     *
     * @param address the socket address to announce; an IPv6 address is sent as 0.0.0.0
     * @param id      the identity of the device
     * @return the item data
     */
    public static CipData encode(InetSocketAddress address, DeviceIdentity id) {
        Octets.Writer w = new Octets.Writer().u16(PROTOCOL_VERSION);
        SockaddrInfo.write(w, address);
        w.u16(id.vendorId()).u16(id.deviceType()).u16(id.productCode()).u8(id.revisionMajor())
                .u8(id.revisionMinor()).u16(id.status()).u32(id.serialNumber());
        w.u8(id.productName().length()).latin1(id.productName()).u8(id.state());
        return w.toData();
    }

    /**
     * Decodes a ListIdentity item. Octets after the state are ignored.
     *
     * @param item the item data
     * @return the address and the identity
     * @throws com.monindo.protocol.ethip.MalformedMessageException if octets are missing
     * @throws IllegalArgumentException if a value is out of the range of {@link DeviceIdentity}
     */
    public static Decoded decode(CipData item) {
        Octets.Reader r = Octets.Reader.of(item);
        r.u16();
        InetSocketAddress address = SockaddrInfo.read(r);
        int vendor = r.u16();
        int deviceType = r.u16();
        int productCode = r.u16();
        int major = r.u8();
        int minor = r.u8();
        int status = r.u16();
        long serial = r.u32();
        String name = r.latin1(r.u8());
        int state = r.u8();
        return new Decoded(address, new DeviceIdentity(vendor, deviceType, productCode, major, minor, status, serial,
                name, state));
    }

    /**
     * The ListServices item that announces CIP encapsulation over TCP.
     *
     * @param class1 also announce class 0/1 connections over UDP
     * @return the item data
     */
    public static CipData services(boolean class1) {
        return new Octets.Writer().u16(PROTOCOL_VERSION)
                .u16(class1 ? CAPABILITY_CIP_TCP | CAPABILITY_CIP_UDP : CAPABILITY_CIP_TCP).latin1("Communications")
                .zeros(2).toData();
    }
}
