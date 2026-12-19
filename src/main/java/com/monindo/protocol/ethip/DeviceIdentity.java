package com.monindo.protocol.ethip;

import java.util.Objects;

/**
 * The identity of a device: the values of its Identity object, which its ListIdentity reply also carries.
 *
 * <p>The client gets an identity from a device, so every field is what the device claims. EtherNet/IP does not
 * authenticate it. Do not trust the product name more than other text from the network. The server announces the
 * identity that the application gives it.
 *
 * <p>Vendor ids are assigned by ODVA. Device type and product code numbers come from the vendor's catalog.
 *
 * @param vendorId      vendor id, 0 to 0xFFFF
 * @param deviceType    device type, 0 to 0xFFFF; for example 0x0E is a programmable logic controller
 * @param productCode   product code of the vendor, 0 to 0xFFFF
 * @param revisionMajor major revision, 0 to 0xFF
 * @param revisionMinor minor revision, 0 to 0xFF
 * @param status        status word of the Identity object, 0 to 0xFFFF
 * @param serialNumber  serial number, 0 to 0xFFFF_FFFF
 * @param productName   product name, up to 255 Latin-1 characters
 * @param state         state of the device, 0 to 0xFF
 * @see CipPath.ElectronicKey#of(DeviceIdentity)
 */
public record DeviceIdentity(int vendorId, int deviceType, int productCode, int revisionMajor, int revisionMinor,
        int status, long serialNumber, String productName, int state) {

    /**
     * Checks the ranges.
     *
     * @throws IllegalArgumentException if a value is outside the range of its field, or if {@code productName} is
     *                                  longer than 255 characters or holds a character that is not Latin-1
     * @throws NullPointerException     if {@code productName} is {@code null}
     */
    public DeviceIdentity {
        Objects.requireNonNull(productName, "productName");
        word(vendorId, "vendorId");
        word(deviceType, "deviceType");
        word(productCode, "productCode");
        word(status, "status");
        octet(revisionMajor, "revisionMajor");
        octet(revisionMinor, "revisionMinor");
        octet(state, "state");
        if (serialNumber < 0 || serialNumber > 0xFFFF_FFFFL) {
            throw new IllegalArgumentException("serialNumber out of range");
        }
        if (productName.length() > 255 || productName.chars().anyMatch(c -> c > 0xFF)) {
            throw new IllegalArgumentException("productName is up to 255 Latin-1 characters");
        }
    }

    private static void word(int v, String name) {
        if (v < 0 || v > 0xFFFF) {
            throw new IllegalArgumentException(name + " out of range");
        }
    }

    private static void octet(int v, String name) {
        if (v < 0 || v > 0xFF) {
            throw new IllegalArgumentException(name + " out of range");
        }
    }
}
