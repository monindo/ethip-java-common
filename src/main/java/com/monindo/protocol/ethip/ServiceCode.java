package com.monindo.protocol.ethip;

/**
 * A CIP request service code, 0x00 to 0x7F. Bit 7 marks a reply and never appears in a request.
 *
 * @param value the code
 */
public record ServiceCode(int value) {

    /** Get_Attributes_All. */
    public static final ServiceCode GET_ATTRIBUTES_ALL = new ServiceCode(0x01);
    /** Get_Attribute_List. */
    public static final ServiceCode GET_ATTRIBUTE_LIST = new ServiceCode(0x03);
    /** Reset. */
    public static final ServiceCode RESET = new ServiceCode(0x05);
    /** Get_Attribute_Single. */
    public static final ServiceCode GET_ATTRIBUTE_SINGLE = new ServiceCode(0x0E);
    /** Set_Attribute_Single. */
    public static final ServiceCode SET_ATTRIBUTE_SINGLE = new ServiceCode(0x10);

    /** Checks the range. */
    public ServiceCode {
        if (value < 0 || value > 0x7F) {
            throw new IllegalArgumentException("service code out of range: " + value);
        }
    }
}
