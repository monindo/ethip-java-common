package com.monindo.protocol.ethip;

import java.util.List;

/**
 * The status of a CIP reply: the general status and the extended status words, as the device sent them. A general
 * status of 0 is a success. The library keeps a value that it does not know as it is.
 *
 * <p>The extended words refine the general status. Their meaning depends on the object. For example, after general
 * status 0x01 (connection failure), the first extended word of the Connection Manager tells why the connection
 * failed.
 *
 * <table class="striped">
 * <caption>Frequent general status values</caption>
 * <thead>
 * <tr><th scope="col">Value</th><th scope="col">Name</th><th scope="col">Usual meaning</th></tr>
 * </thead>
 * <tbody>
 * <tr><th scope="row">0x00</th><td>success</td><td>The device did the request.</td></tr>
 * <tr><th scope="row">0x01</th><td>connection failure</td><td>A connection did not open; read the extended
 *     status.</td></tr>
 * <tr><th scope="row">0x02</th><td>resource unavailable</td><td>The device has no memory or connection
 *     left.</td></tr>
 * <tr><th scope="row">0x04</th><td>path segment error</td><td>A segment of the path is wrong or names
 *     nothing.</td></tr>
 * <tr><th scope="row">0x05</th><td>path destination unknown</td><td>The object, instance or tag does not
 *     exist.</td></tr>
 * <tr><th scope="row">0x06</th><td>partial transfer</td><td>More data follows. The client asks for it.</td></tr>
 * <tr><th scope="row">0x08</th><td>service not supported</td><td>The object does not offer this service.</td></tr>
 * <tr><th scope="row">0x0E</th><td>attribute not settable</td><td>The attribute is read-only.</td></tr>
 * <tr><th scope="row">0x0F</th><td>privilege violation</td><td>The device does not allow the request.</td></tr>
 * <tr><th scope="row">0x14</th><td>attribute not supported</td><td>The object has no such attribute.</td></tr>
 * <tr><th scope="row">0x1E</th><td>embedded service error</td><td>One request of a Multiple Service Packet
 *     failed.</td></tr>
 * <tr><th scope="row">0x1F</th><td>vendor specific error</td><td>Read the documentation of the device.</td></tr>
 * </tbody>
 * </table>
 *
 * @param general  general status, 0 to 0xFF
 * @param extended extended status words, in the order of the reply; copied
 * @see CipException
 */
public record CipStatus(int general, List<Integer> extended) {

    /** Success: general status 0 and no extended word. */
    public static final CipStatus SUCCESS = new CipStatus(0, List.of());
    /** General status 0x06, partial transfer: the reply holds part of the data and more data follows. */
    public static final int PARTIAL_TRANSFER = 0x06;

    /**
     * Checks the general status and copies the extended words.
     *
     * @throws IllegalArgumentException if {@code general} is not 0 to 0xFF
     * @throws NullPointerException     if {@code extended} or one of its elements is {@code null}
     */
    public CipStatus {
        if (general < 0 || general > 0xFF) {
            throw new IllegalArgumentException("general status out of range: " + general);
        }
        extended = List.copyOf(extended);
    }

    /**
     * Returns a status without extended word.
     *
     * @param general general status, 0 to 0xFF
     * @return the status
     */
    public static CipStatus of(int general) {
        return new CipStatus(general, List.of());
    }

    /**
     * Returns a status with one extended word.
     *
     * @param general  general status, 0 to 0xFF
     * @param extended extended status word
     * @return the status
     */
    public static CipStatus of(int general, int extended) {
        return new CipStatus(general, List.of(extended));
    }

    /**
     * Returns whether the general status is 0.
     *
     * @return {@code true} on success
     */
    public boolean isSuccess() {
        return general == 0;
    }
}
