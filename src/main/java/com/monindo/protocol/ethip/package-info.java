/**
 * CIP addresses, CIP values, the status of a reply and the exceptions of the EtherNet/IP libraries.
 *
 * <h2>Addresses</h2>
 * A CIP request names an object of the device: a class, an instance of that class and, for some services, an
 * attribute of that instance. A Logix controller also names its data by tag name.
 * <ul>
 * <li>{@link ClassId}, {@link InstanceId} and {@link AttributeId} are the checked numbers of an object and an
 *     attribute. {@link ServiceCode} is the checked number of a service.</li>
 * <li>{@link CipPath} is a full path: a list of segments, in the order that the device reads them.</li>
 * <li>{@link TagName} is the name of a controller tag, with its array indices and structure members.</li>
 * <li>{@link Route} gives the hops from the device that you address to the device that executes the request, for
 *     example to a controller in a chassis slot.</li>
 * </ul>
 * {@snippet class=JavadocSnippetsTest region=addresses}
 *
 * <h2>Values</h2>
 * <ul>
 * <li>{@link CipData} holds octets as the device sends them. CIP numbers are little-endian.</li>
 * <li>{@link CipType} lists the elementary data types of tag values.</li>
 * <li>{@link CipValue} is one typed value: a boolean, an integer, a floating point number or the octets of a
 *     structure.</li>
 * <li>{@link TagValue} holds the values of a tag or of a range of array elements, all of one type.</li>
 * </ul>
 * {@snippet class=JavadocSnippetsTest region=values}
 *
 * <h2>Identity and status</h2>
 * {@link DeviceIdentity} is what a device tells about itself: vendor, product, revision and serial number.
 * {@link CipStatus} is the status of a CIP reply: a general status and the extended status words.
 *
 * <h2 id="exceptions">Exceptions</h2>
 * Every failure that comes from the network or from a device is an {@link EthipException}. These exceptions are
 * unchecked.
 * <table class="striped">
 * <caption>The exceptions and what to do</caption>
 * <thead>
 * <tr><th scope="col">Exception</th><th scope="col">Cause</th><th scope="col">What to do</th></tr>
 * </thead>
 * <tbody>
 * <tr><th scope="row">{@link CipException}</th><td>The device answered with a CIP error status.</td>
 *     <td>Read {@link CipException#status()}: it tells why the device refused the request.</td></tr>
 * <tr><th scope="row">{@link EncapsulationException}</th><td>The device refused the message itself.</td>
 *     <td>Check the address and the port of the device.</td></tr>
 * <tr><th scope="row">{@link EthipTimeoutException}</th><td>No answer arrived before the deadline.</td>
 *     <td>Check the network and the device. You do not know if a write was done: read the value again.</td></tr>
 * <tr><th scope="row">{@link ConnectionClosedException}</th><td>The connection ended before the answer.</td>
 *     <td>Send a read again. For a write, read the value first, then decide.</td></tr>
 * <tr><th scope="row">{@link OverloadException}</th><td>A bound of the library was reached.</td>
 *     <td>Send fewer requests at a time, or raise the bound.</td></tr>
 * <tr><th scope="row">{@link MalformedMessageException}</th><td>A message from the peer does not decode.</td>
 *     <td>Read the diagnostics. The peer does not follow the protocol.</td></tr>
 * </tbody>
 * </table>
 *
 * <p>The methods that talk to a device return a {@link java.util.concurrent.CompletionStage}. When the request
 * fails, the stage completes exceptionally with one of the exceptions above. {@code join()} then throws a
 * {@link java.util.concurrent.CompletionException} that has the exception as its cause:
 * {@snippet class=JavadocSnippetsTest region=errors}
 *
 * <p>A wrong use of the API throws at once, before any traffic: {@link java.lang.IllegalArgumentException} for a
 * value out of range, {@link java.lang.NullPointerException} for a missing value and
 * {@link java.lang.IllegalStateException} for a call at the wrong time.
 */
package com.monindo.protocol.ethip;
