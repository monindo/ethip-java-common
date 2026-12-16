package com.monindo.protocol.ethip.codec;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.DeviceIdentity;
import java.net.InetSocketAddress;

/** The ListIdentity item and the ListServices item. */
public final class IdentityItem {

    public static final int PROTOCOL_VERSION = 1;
    public static final int CAPABILITY_CIP_TCP = 0x0020;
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

    public static CipData encode(InetSocketAddress address, DeviceIdentity id) {
        Octets.Writer w = new Octets.Writer().u16(PROTOCOL_VERSION);
        SockaddrInfo.write(w, address);
        w.u16(id.vendorId()).u16(id.deviceType()).u16(id.productCode()).u8(id.revisionMajor())
                .u8(id.revisionMinor()).u16(id.status()).u32(id.serialNumber());
        w.u8(id.productName().length()).latin1(id.productName()).u8(id.state());
        return w.toData();
    }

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
     */
    public static CipData services(boolean class1) {
        return new Octets.Writer().u16(PROTOCOL_VERSION)
                .u16(class1 ? CAPABILITY_CIP_TCP | CAPABILITY_CIP_UDP : CAPABILITY_CIP_TCP).latin1("Communications")
                .zeros(2).toData();
    }
}
