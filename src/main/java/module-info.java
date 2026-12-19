/**
 * The types that the EtherNet/IP client and the EtherNet/IP server share: CIP addresses and values, the status of
 * a reply, the exceptions and the diagnostics.
 *
 * <p>You do not add this module yourself. The client module ({@code com.monindo.protocol.ethip.client}) and the
 * server module ({@code com.monindo.protocol.ethip.server}) require it transitively. When your module requires one
 * of them, it can also read the types of this module.
 *
 * <h2>Packages</h2>
 * <table class="striped">
 * <caption>The exported packages</caption>
 * <thead>
 * <tr><th scope="col">Package</th><th scope="col">Content</th></tr>
 * </thead>
 * <tbody>
 * <tr><th scope="row">{@link com.monindo.protocol.ethip}</th>
 *     <td>Addresses (class, instance and attribute ids, paths, tag names, routes), values (octets, data types, tag
 *     values), the identity of a device, the status of a reply and the exceptions.</td></tr>
 * <tr><th scope="row">{@link com.monindo.protocol.ethip.diagnostics}</th>
 *     <td>The diagnostic events, their listener and their counters.</td></tr>
 * </tbody>
 * </table>
 *
 * <p>The other packages of this module are internal. The module exports them to the client and server modules only.
 * They are not part of the API, and a release can change them without notice.
 *
 * <h2>Name the data</h2>
 * A request names its data with a path of class, instance and attribute ids, or with the name of a tag. A route
 * names a device behind a communication module:
 * {@snippet id=addresses :
 * // Attribute 1 (vendor id) of instance 1 of the Identity object (class 0x01)
 * CipPath vendorId = CipPath.of(new ClassId(0x01), new InstanceId(1), new AttributeId(1));
 *
 * // A tag of a program, with an array index and a structure member
 * TagName speed = new TagName("Program:Main.Fans[2].Speed");
 *
 * // The controller in slot 0 of the chassis, behind the communication module
 * Route slot0 = Route.backplane(0);
 * }
 * The description of {@link com.monindo.protocol.ethip.TagValue} shows how to make values, and the description of
 * the package {@link com.monindo.protocol.ethip} shows how to tell the failures apart.
 *
 * <h2>Rules for all types</h2>
 * <ul>
 * <li>The value types are immutable. You can share them between threads.</li>
 * <li>Constructors and factories check their arguments. A value outside its range causes an
 *     {@link java.lang.IllegalArgumentException}.</li>
 * <li>Do not give {@code null} as an argument, unless the method says that it accepts it.</li>
 * <li>Exception messages and diagnostic details never contain octets that a peer sent. You can log them.</li>
 * </ul>
 *
 * <p>EtherNet/IP does not authenticate the devices or the messages. Use these libraries on a network that only
 * trusted devices can reach.
 */
@SuppressWarnings("module") // the qualified targets are built after this module
module com.monindo.protocol.ethip.common {
    exports com.monindo.protocol.ethip;
    exports com.monindo.protocol.ethip.diagnostics;

    exports com.monindo.protocol.ethip.codec to com.monindo.protocol.ethip.client, com.monindo.protocol.ethip.server;
    exports com.monindo.protocol.ethip.registry to com.monindo.protocol.ethip.client,
            com.monindo.protocol.ethip.server;
    exports com.monindo.protocol.ethip.support to com.monindo.protocol.ethip.client,
            com.monindo.protocol.ethip.server;
    exports com.monindo.protocol.ethip.transport to com.monindo.protocol.ethip.client,
            com.monindo.protocol.ethip.server;
}
