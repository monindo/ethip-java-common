package com.monindo.protocol.ethip;

import java.util.Objects;

/**
 * The identity of a device, as in its Identity object and its ListIdentity reply. Text from a peer is untrusted.
 *
 * @param vendorId      vendor id
 * @param deviceType    device type
 * @param productCode   product code
 * @param revisionMajor major revision
 * @param revisionMinor minor revision
 * @param status        status word
 * @param serialNumber  serial number
 * @param productName   product name, up to 255 characters
 * @param state         state octet
 */
public record DeviceIdentity(int vendorId, int deviceType, int productCode, int revisionMajor, int revisionMinor,
        int status, long serialNumber, String productName, int state) {

    /** Checks the ranges. */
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
