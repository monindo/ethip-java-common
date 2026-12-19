package com.monindo.protocol.ethip;

/**
 * The code of a CIP service in a request. The constants name the common services that the libraries use. Any other
 * code is allowed, for example an object-specific service of a device.
 *
 * <p>Bit 7 (0x80) marks a reply. It never appears in a request, so a request code is 0x00 to 0x7F.
 *
 * @param value the code, 0x00 to 0x7F
 */
public record ServiceCode(int value) {

    /** Get_Attributes_All (0x01): reads all the attributes of an instance as one run of octets. */
    public static final ServiceCode GET_ATTRIBUTES_ALL = new ServiceCode(0x01);
    /** Get_Attribute_List (0x03): reads the listed attributes of an instance. */
    public static final ServiceCode GET_ATTRIBUTE_LIST = new ServiceCode(0x03);
    /** Reset (0x05): restarts the object or the device. It changes the state of the device. */
    public static final ServiceCode RESET = new ServiceCode(0x05);
    /** Get_Attribute_Single (0x0E): reads one attribute. */
    public static final ServiceCode GET_ATTRIBUTE_SINGLE = new ServiceCode(0x0E);
    /** Set_Attribute_Single (0x10): writes one attribute. It changes the state of the device. */
    public static final ServiceCode SET_ATTRIBUTE_SINGLE = new ServiceCode(0x10);

    /**
     * Checks the range.
     *
     * @throws IllegalArgumentException if {@code value} is not 0x00 to 0x7F
     */
    public ServiceCode {
        if (value < 0 || value > 0x7F) {
            throw new IllegalArgumentException("service code out of range: " + value);
        }
    }
}
