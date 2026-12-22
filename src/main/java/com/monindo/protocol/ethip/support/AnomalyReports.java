package com.monindo.protocol.ethip.support;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.DeviceIdentity;
import com.monindo.protocol.ethip.codec.Cpf;
import com.monindo.protocol.ethip.codec.EPath;
import com.monindo.protocol.ethip.codec.Encapsulation;
import com.monindo.protocol.ethip.codec.IoDatagram;
import com.monindo.protocol.ethip.codec.MessageRouter;
import com.monindo.protocol.ethip.codec.Octets;
import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import java.lang.module.ModuleDescriptor;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Anomaly reports: with {@code anomalyReports(true)}, a message that the library drops or refuses as malformed is
 * logged as one line, on the {@link System.Logger} {@value #LOGGER}: a sentence that asks the user to open an issue,
 * then a JSON report ({@value #SCHEMA}) that holds the redacted message. The library sends nothing anywhere: the user
 * decides.
 *
 * <p>Bounds: one full report per signature and vendor, again at most once an hour with the count of occurrences; at
 * most {@value #MAX_SIGNATURES} signatures; at most {@value #REPORTS_PER_MINUTE} reports a minute; a message of at
 * most {@value #MAX_FRAME_OCTETS} octets. The message is copied and redacted on the calling thread
 * ({@link MessageRedaction}); the JSON is built and logged on the callback executor. Not exported: shared by the
 * client and the server.
 */
public final class AnomalyReports {

    /** The logger of the reports. */
    public static final String LOGGER = "com.monindo.protocol.ethip.anomaly";
    /** The format of a report. */
    public static final String SCHEMA = "ethip-anomaly/1";
    /** The issue trackers. */
    public static final String TRACKER = "https://github.com/monindo/";
    /** The longest message that a report holds; a longer message gives no report. */
    public static final int MAX_FRAME_OCTETS = 8192;

    static final int MAX_SIGNATURES = 256;
    static final int REPORTS_PER_MINUTE = 10;
    static final long REPEAT_NANOS = TimeUnit.HOURS.toNanos(1);
    private static final long MINUTE_NANOS = TimeUnit.MINUTES.toNanos(1);
    private static final int MAX_TEXT = 64;
    private static final int MAX_STACK = 16;
    private static final int MAX_DETAIL = 160;
    private static final String LIBRARY_PACKAGE = "com.monindo.protocol.ethip.";
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");

    /**
     * What the library knows of the peer device: from its ListIdentity reply, or the originator vendor of a CIP
     * connection. Unknown numbers are -1, an unknown name {@code null}.
     *
     * @param vendorId      the vendor id, or -1
     * @param deviceType    the device type, or -1
     * @param productCode   the product code, or -1
     * @param revisionMajor the major revision, or -1
     * @param revisionMinor the minor revision, or -1
     * @param productName   the product name, or {@code null}
     */
    public record PeerIdentity(int vendorId, int deviceType, int productCode, int revisionMajor, int revisionMinor,
                               String productName) {

        /**
         * The identity that a device announces.
         *
         * @param d the identity from a ListIdentity reply
         * @return the peer identity
         */
        public static PeerIdentity of(DeviceIdentity d) {
            return new PeerIdentity(d.vendorId(), d.deviceType(), d.productCode(), d.revisionMajor(),
                    d.revisionMinor(), d.productName());
        }

        /**
         * The vendor alone, for example the originator vendor of a connection.
         *
         * @param vendorId the vendor id
         * @return the peer identity, with the other numbers unknown
         */
        public static PeerIdentity vendor(int vendorId) {
            return new PeerIdentity(vendorId, -1, -1, -1, -1, null);
        }
    }

    /** The message that a thread handles: an event about it may become a report. */
    private static final class Received {
        private final InetSocketAddress from;
        private final Supplier<byte[]> octets;
        private final MessageRedaction.Layer layer;
        private final String transport;
        private final boolean unmatched;
        /** Whether this message already went to the reports: one report per message. */
        private boolean done;

        private Received(InetSocketAddress from, Supplier<byte[]> octets, MessageRedaction.Layer layer,
                         String transport, boolean unmatched) {
            this.from = from;
            this.octets = octets;
            this.layer = layer;
            this.transport = transport;
            this.unmatched = unmatched;
        }
    }

    private static final class Seen {
        String id;
        long loggedAt;
        long occurrences;
    }

    private final String role;
    private final Executor executor;
    private final Consumer<String> sink;
    private final Map<String, Object> settings;
    private final LongSupplier clock;
    private final Map<String, String> libraries = new ConcurrentHashMap<>();
    private final Map<String, Seen> seen = new LinkedHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final ThreadLocal<Received> receiving = new ThreadLocal<>();
    private volatile Function<InetSocketAddress, PeerIdentity> identities = peer -> null;
    private long windowStart;
    private int inWindow;

    /**
     * The anomaly reports of one client or one server.
     *
     * @param role     {@code client} or {@code server}
     * @param executor where the reports are built and logged
     * @param sink     receives each line; {@link #systemLogger()} in production
     * @param settings settings of the role that change decoding, for the report
     * @param clock    nanoseconds, {@code System::nanoTime} in production
     */
    public AnomalyReports(String role, Executor executor, Consumer<String> sink, Map<String, Object> settings,
                          LongSupplier clock) {
        if (!role.equals("client") && !role.equals("server")) {
            throw new IllegalArgumentException("role");
        }
        this.role = role;
        this.executor = Objects.requireNonNull(executor, "executor");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.settings = new TreeMap<>(settings);
        this.clock = clock;
        this.windowStart = clock.getAsLong();
        libraries.put("ethip-common", version(AnomalyReports.class));
    }

    /**
     * Logs each line at WARNING on {@value #LOGGER}.
     *
     * @return the sink
     */
    public static Consumer<String> systemLogger() {
        System.Logger log = System.getLogger(LOGGER);
        return line -> log.log(System.Logger.Level.WARNING, line);
    }

    /**
     * Adds the version of the library that uses these reports ({@code ethip-client}, {@code ethip-server}).
     *
     * @param artifact the artifact id
     * @param anyClass a class of that library, to find its version
     */
    public void library(String artifact, Class<?> anyClass) {
        libraries.put(artifact, version(anyClass));
    }

    /**
     * Where the identity of a peer comes from. Called on the receive thread: must be quick and never block.
     *
     * @param resolver gives the identity of a peer, or {@code null} when it is not known
     */
    public void identities(Function<InetSocketAddress, PeerIdentity> resolver) {
        this.identities = Objects.requireNonNull(resolver, "resolver");
    }

    // ---- the received message ------------------------------------------------------------------------------------

    /**
     * Runs the handling of one received message. An event about it, emitted on this thread during the handling, may
     * become a report ({@link #reported}). An unchecked exception that escapes the handling from library code gives a
     * report that asks for private disclosure; the exception is then thrown again.
     *
     * @param octets    the message as received; called only when a report is made
     * @param transport {@code tcp} or {@code udp}
     * @param unmatched whether a message that matches no request is an anomaly (replies to the client)
     * @param from     the peer that sent the message
     * @param layer    the layer of the octets, for the redaction
     * @param handling the handling of the message
     */
    public void receive(InetSocketAddress from, Supplier<byte[]> octets, MessageRedaction.Layer layer,
                        String transport, boolean unmatched, Runnable handling) {
        Received previous = receiving.get();
        Received r = new Received(from, octets, layer, transport, unmatched);
        receiving.set(r);
        try {
            handling.run();
        } catch (Throwable t) {
            // Precise rethrow: the handling throws only unchecked exceptions and errors.
            if (t instanceof RuntimeException e && !r.done && fromLibrary(e)) {
                r.done = true;
                try {
                    report(DiagnosticEvent.Type.HANDLER_ERROR, r, "unexpected " + e.getClass().getSimpleName(), e);
                } catch (RuntimeException ignored) {
                    // The report is optional: the exception goes on.
                }
            }
            throw t;
        } finally {
            if (previous == null) {
                receiving.remove();
            } else {
                receiving.set(previous);
            }
        }
    }

    /**
     * The detail of a diagnostic event: an anomaly in the message that this thread handles is reported, once per
     * message, and the detail names the report. The {@link Diagnostics.Reporter} of the client and the server.
     *
     * @param type   the type of the event
     * @param peer   the peer, as text
     * @param detail the detail of the event
     * @return {@code detail}, followed by {@code (report <id>)} when a report of this anomaly is logged
     */
    public String reported(DiagnosticEvent.Type type, String peer, String detail) {
        Received r = receiving.get();
        if (r == null || r.done || !(type == DiagnosticEvent.Type.SECURITY_MALFORMED
                || type == DiagnosticEvent.Type.SECURITY_UNMATCHED && r.unmatched)) {
            return detail;
        }
        r.done = true;
        try {
            return report(type, r, detail, null);
        } catch (RuntimeException e) {
            return detail;
        }
    }

    /**
     * Reports a Message Router reply whose service data the client decodes after the message was handled (on the
     * callback executor). On the receive thread, the message then counts as reported. Same bounds and copy as an
     * event.
     *
     * @param message the reply, from its service code
     * @return {@code detail}, followed by {@code (report <id>)} when a report of this anomaly is logged
     * @param peer      the peer that sent the reply
     * @param transport {@code tcp} or {@code udp}
     * @param detail    the detail of the event
     */
    public String reportMessage(InetSocketAddress peer, String transport, byte[] message, String detail) {
        Received current = receiving.get();
        if (current != null) {
            if (current.done) {
                return detail;
            }
            current.done = true;
        }
        Received r = new Received(peer, () -> message, MessageRedaction.Layer.CIP, transport, false);
        try {
            return report(DiagnosticEvent.Type.SECURITY_MALFORMED, r, detail, null);
        } catch (RuntimeException e) {
            return detail;
        }
    }

    /** Whether an exception started in library code, not in a callback of the application or in the JDK alone. */
    static boolean fromLibrary(RuntimeException e) {
        for (StackTraceElement f : e.getStackTrace()) {
            String c = f.getClassName();
            if (c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("sun.")) {
                continue;
            }
            return c.startsWith(LIBRARY_PACKAGE);
        }
        return false;
    }

    // ---- bounds --------------------------------------------------------------------------------------------------

    private String report(DiagnosticEvent.Type type, Received received, String detail, RuntimeException unexpected) {
        byte[] octets = received.octets.get();
        if (octets == null || octets.length == 0 || octets.length > MAX_FRAME_OCTETS) {
            return detail;
        }
        PeerIdentity identity = received.from == null ? null : identities.apply(received.from);
        String key = type + "|" + DIGITS.matcher(String.valueOf(detail)).replaceAll("#") + "|"
                + (identity == null || identity.vendorId() < 0 ? "-" : identity.vendorId());
        String id;
        long occurrences;
        long now = clock.getAsLong();
        synchronized (seen) {
            Seen s = seen.get(key);
            if (s != null) {
                s.occurrences++;
                if (now - s.loggedAt < REPEAT_NANOS) {
                    return withId(detail, s.id);
                }
            } else if (seen.size() >= MAX_SIGNATURES) {
                return detail;
            }
            if (!budget(now)) {
                return s == null ? detail : withId(detail, s.id);
            }
            if (s == null) {
                s = new Seen();
                s.occurrences = 1;
                seen.put(key, s);
            }
            s.id = String.format("%08x", random.nextInt());
            s.loggedAt = now;
            id = s.id;
            occurrences = s.occurrences;
        }
        MessageRedaction.Pseudonyms pseudonyms = new MessageRedaction.Pseudonyms();
        String peer = received.from == null ? null : pseudonyms.address(received.from);
        MessageRedaction.Redacted redacted = MessageRedaction.redact(octets, octets.length, received.layer,
                pseudonyms);
        Report r = new Report(id, type, received.transport, Diagnostics.sanitize(detail),
                unexpected == null ? List.of() : stack(unexpected), peer, identity, received.layer, redacted,
                occurrences, Instant.now().truncatedTo(ChronoUnit.SECONDS));
        try {
            executor.execute(() -> sink.accept(line(r)));
        } catch (RejectedExecutionException e) {
            return detail;
        }
        return withId(detail, id);
    }

    /** The detail with the report id, within the bound of a diagnostic event detail. */
    private static String withId(String detail, String id) {
        String suffix = " (report " + id + ")";
        String d = Diagnostics.sanitize(String.valueOf(detail));
        int room = MAX_DETAIL - suffix.length();
        return (d.length() > room ? d.substring(0, room) : d) + suffix;
    }

    /** At most {@value #REPORTS_PER_MINUTE} reports in a minute. Called holding the lock. */
    private boolean budget(long now) {
        if (now - windowStart >= MINUTE_NANOS) {
            windowStart = now;
            inWindow = 0;
        }
        if (inWindow >= REPORTS_PER_MINUTE) {
            return false;
        }
        inWindow++;
        return true;
    }

    /** The library frames of an unchecked exception: class, method and line; nothing from its message. */
    private static List<String> stack(RuntimeException e) {
        List<String> lines = new ArrayList<>();
        for (StackTraceElement f : e.getStackTrace()) {
            String line = f.getClassName() + "." + f.getMethodName() + ":" + f.getLineNumber();
            if (f.getClassName().startsWith("com.monindo.") && line.length() <= 200 && lines.size() < MAX_STACK) {
                lines.add(line);
            }
        }
        return lines;
    }

    // ---- the report ----------------------------------------------------------------------------------------------

    private record Report(String id, DiagnosticEvent.Type type, String transport, String message, List<String> stack,
                          String peer, PeerIdentity identity, MessageRedaction.Layer layer,
                          MessageRedaction.Redacted frame, long occurrences, Instant time) {

        boolean security() {
            return !stack.isEmpty();
        }
    }

    /**
     * Where decoding of the redacted message stops, with what it names.
     *
     * @param stage   {@code encapsulation}, {@code cpf}, {@code cip}, {@code path}, {@code service}, {@code io} or
     *                {@code transaction}
     * @param command the encapsulation command, or {@code null}
     * @param cip     {@code request} or {@code reply}, or {@code null}
     * @param service the CIP service, or {@code null}
     */
    record Stage(String stage, String command, String cip, String service) {

        Stage with(String newStage) {
            return new Stage(newStage, command, cip, service);
        }
    }

    /** The stage of a message as this role reads it. Visible for the tests. */
    static Stage stage(String role, DiagnosticEvent.Type type, MessageRedaction.Layer layer, byte[] octets) {
        Stage s = switch (layer) {
            case ENCAPSULATION -> encapsulationStage(role, octets);
            case IO -> ioStage(octets);
            case CIP -> cipStage(role, CipData.of(octets), null).with("service");
        };
        boolean decoded = s.stage().equals("service") || s.stage().equals("io");
        return type == DiagnosticEvent.Type.SECURITY_UNMATCHED && decoded ? s.with("transaction") : s;
    }

    private static Stage ioStage(byte[] octets) {
        try {
            IoDatagram.decode(octets);
            return new Stage("io", null, null, null);
        } catch (RuntimeException e) {
            return new Stage("cpf", null, null, null);
        }
    }

    private static Stage encapsulationStage(String role, byte[] octets) {
        String command = octets.length >= 2 ? commandName((octets[0] & 0xFF) | (octets[1] & 0xFF) << 8) : null;
        Encapsulation m;
        try {
            m = Encapsulation.decode(octets);
        } catch (RuntimeException e) {
            return new Stage("encapsulation", command, null, null);
        }
        try {
            return switch (m.command()) {
                case Encapsulation.SEND_RR_DATA ->
                        cipStage(role, Cpf.unconnectedData(Cpf.parseMessage(m.data())), command);
                case Encapsulation.SEND_UNIT_DATA ->
                        cipStage(role, Cpf.connectedData(Cpf.parseMessage(m.data())).messageRouter(), command);
                case Encapsulation.LIST_IDENTITY -> {
                    if (role.equals("server")) {
                        yield new Stage("encapsulation", command, null, null);
                    }
                    for (Cpf.Item item : Cpf.decode(Octets.Reader.of(m.data()))) {
                        if (item.type() == Cpf.LIST_IDENTITY) {
                            // Decoded or not, the anomaly is in the identity item: the service data.
                            yield new Stage("service", command, null, null);
                        }
                    }
                    yield new Stage("cpf", command, null, null);
                }
                default -> new Stage("encapsulation", command, null, null);
            };
        } catch (RuntimeException e) {
            return new Stage("cpf", command, null, null);
        }
    }

    /** The stage of a Message Router message: its header, its path, then its service data. */
    private static Stage cipStage(String role, CipData message, String command) {
        if (message.length() == 0) {
            return new Stage("cip", command, null, null);
        }
        int first = (int) message.unsigned(0, 1);
        boolean reply = (first & MessageRouter.REPLY_BIT) != 0;
        String cip = reply ? "reply" : "request";
        if (reply && role.equals("server")) {
            // The server receives requests only: a reply is wrong in its header.
            return new Stage("cip", command, cip, serviceName(first & 0x7F, -1));
        }
        if (reply) {
            String service = serviceName(first & 0x7F, -1);
            try {
                MessageRouter.parseReply(message, true);
                return new Stage("service", command, cip, service);
            } catch (RuntimeException e) {
                return new Stage("cip", command, cip, service);
            }
        }
        if (role.equals("client")) {
            // The client receives replies only: a request is wrong in its header.
            return new Stage("cip", command, cip, serviceName(first, -1));
        }
        MessageRouter.Request request;
        try {
            if (message.length() < 2 || 2 + 2 * message.unsigned(1, 1) > message.length()) {
                return new Stage("cip", command, cip, serviceName(first, -1));
            }
            request = MessageRouter.parseRequest(message);
        } catch (RuntimeException e) {
            return new Stage("cip", command, cip, serviceName(first, -1));
        }
        try {
            List<com.monindo.protocol.ethip.CipPath.Segment> segments = EPath.decode(request.path().bytes())
                    .segments();
            // A tag path names the Symbol class of a controller.
            int classId = !segments.isEmpty() && segments.get(0) instanceof com.monindo.protocol.ethip.CipPath.Symbol
                    ? 0x6B : -1;
            for (var segment : segments) {
                if (segment instanceof com.monindo.protocol.ethip.CipPath.Logical l
                        && l.type() == com.monindo.protocol.ethip.CipPath.LogicalType.CLASS) {
                    classId = classId < 0 ? (int) l.value() : classId;
                    break;
                }
            }
            return new Stage("service", command, cip, serviceName(first, classId));
        } catch (RuntimeException e) {
            return new Stage("path", command, cip, serviceName(first, -1));
        }
    }

    /** The name of an encapsulation command. */
    static String commandName(int command) {
        return switch (command) {
            case Encapsulation.NOP -> "nop";
            case Encapsulation.LIST_SERVICES -> "list-services";
            case Encapsulation.LIST_IDENTITY -> "list-identity";
            case Encapsulation.LIST_INTERFACES -> "list-interfaces";
            case Encapsulation.REGISTER_SESSION -> "register-session";
            case Encapsulation.UNREGISTER_SESSION -> "unregister-session";
            case Encapsulation.SEND_RR_DATA -> "send-rr-data";
            case Encapsulation.SEND_UNIT_DATA -> "send-unit-data";
            default -> String.format("command-%04x", command);
        };
    }

    /**
     * The name of a CIP service code, without the reply bit. Two codes mean another service outside the Connection
     * Manager: with the class unknown ({@code -1}), they keep their number.
     */
    static String serviceName(int service, int classId) {
        return switch (service) {
            case 0x01 -> "get-attributes-all";
            case 0x02 -> "set-attributes-all";
            case 0x03 -> "get-attribute-list";
            case 0x04 -> "set-attribute-list";
            case 0x05 -> "reset";
            case 0x0A -> "multiple-service-packet";
            case 0x0E -> "get-attribute-single";
            case 0x10 -> "set-attribute-single";
            case 0x4B -> "execute-pccc";
            case 0x4C -> "read-tag";
            case 0x4D -> "write-tag";
            case 0x4E -> classId == 0x06 ? "forward-close" : classId < 0 ? "service-4e" : "read-modify-write-tag";
            case 0x52 -> classId == 0x06 ? "unconnected-send" : classId < 0 ? "service-52" : "read-tag-fragmented";
            case 0x53 -> "write-tag-fragmented";
            case 0x54 -> "forward-open";
            case 0x55 -> "get-instance-attribute-list";
            case 0x5B -> "large-forward-open";
            default -> String.format("service-%02x", service);
        };
    }

    private String line(Report r) {
        Stage stage = stage(role, r.type(), r.layer(), r.frame().octets());
        String what = stage.service() != null ? stage.service() : stage.command() != null ? stage.command() : "-";
        String hashed = r.type() + "|" + stage.stage() + "|" + stage.command() + "|" + stage.cip() + "|"
                + stage.service() + "|" + DIGITS.matcher(r.message()).replaceAll("#");
        String signature = stage.stage() + "/" + r.type() + "/" + what + "/"
                + sha256(hashed.getBytes(StandardCharsets.UTF_8)).substring(0, 4);
        String json = json(r, stage, signature);
        String repository = "ethip-java-" + role;
        if (r.security()) {
            return "EtherNet/IP anomaly report " + r.id() + " (" + r.type() + "): possible security issue in the"
                    + " library. Do not open a public issue: send this whole line privately, as " + TRACKER
                    + repository + "/security/policy says. " + json;
        }
        return "EtherNet/IP anomaly report " + r.id() + " (" + r.type() + "). Please report it: open " + TRACKER
                + repository + "/issues/new?template=protocol-anomaly.yml&title="
                + URLEncoder.encode("Protocol anomaly " + signature, StandardCharsets.UTF_8)
                + " and paste this whole line (addresses, tag names and process data are removed). " + json;
    }

    private String json(Report r, Stage stage, String signature) {
        Json j = new Json();
        j.open();
        j.field("schema", SCHEMA);
        j.field("id", r.id());
        j.field("signature", signature);
        j.field("security", r.security());
        j.field("time", r.time().toString());
        environment(j, r);
        event(j, r, stage);
        peer(j, r);
        frames(j, r);
        j.field("occurrences", r.occurrences());
        j.close();
        return j.toString();
    }

    /** Who saw the message: library, runtime, role, transport and settings. */
    private void environment(Json j, Report r) {
        j.name("library").open();
        new TreeMap<>(libraries).forEach(j::field);
        j.close();
        j.field("java", Runtime.version().toString());
        String os = System.getProperty("os.name", "unknown");
        j.field("os", os.length() <= 40 ? os : os.substring(0, 40));
        j.field("role", role);
        j.field("transport", r.transport());
        if (!settings.isEmpty()) {
            j.name("settings").open();
            settings.forEach(j::field);
            j.close();
        }
    }

    private static void event(Json j, Report r, Stage stage) {
        j.name("event").open();
        j.field("type", r.type().name());
        j.field("stage", stage.stage());
        j.field("frame", 0);
        j.field("message", r.message());
        if (stage.command() != null) {
            j.field("command", stage.command());
        }
        if (stage.cip() != null) {
            j.field("cip", stage.cip());
        }
        if (stage.service() != null) {
            j.field("service", stage.service());
        }
        if (!r.stack().isEmpty()) {
            String top = r.stack().get(0);
            String site = top.substring(top.lastIndexOf('.', top.lastIndexOf('.') - 1) + 1, top.lastIndexOf(':'));
            j.field("site", site.length() <= 120 ? site : site.substring(0, 120));
            j.name("stack").array();
            r.stack().forEach(j::value);
            j.closeArray();
        }
        j.close();
    }

    private static void peer(Json j, Report r) {
        if (r.peer() != null || r.identity() != null) {
            j.name("peer").open();
            if (r.peer() != null) {
                j.field("address", r.peer());
            }
            PeerIdentity i = r.identity();
            if (i != null) {
                number(j, "vendorId", i.vendorId());
                number(j, "deviceType", i.deviceType());
                number(j, "productCode", i.productCode());
                if (i.revisionMajor() >= 0 && i.revisionMinor() >= 0) {
                    j.field("revision", i.revisionMajor() + "." + i.revisionMinor());
                }
                text(j, "productName", i.productName());
            }
            j.close();
        }
    }

    private static void frames(Json j, Report r) {
        byte[] octets = r.frame().octets();
        j.name("frames").array();
        j.open();
        j.field("dir", "in");
        j.field("t", 0);
        j.field("layer", r.layer().label());
        j.field("hex", HexFormat.of().formatHex(octets));
        j.field("sha256", sha256(octets));
        j.name("redacted").array();
        for (MessageRedaction.Redaction x : r.frame().redactions()) {
            j.open();
            j.field("offset", x.offset());
            j.field("length", x.length());
            j.field("why", x.why());
            j.close();
        }
        j.closeArray();
        j.close();
        j.closeArray();
    }

    private static void number(Json j, String name, int value) {
        if (value >= 0) {
            j.field(name, value);
        }
    }

    /** A text from the peer: printable characters only, at most {@value #MAX_TEXT}. */
    private static void text(Json j, String name, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length() && sb.length() < MAX_TEXT; i++) {
            char c = value.charAt(i);
            int type = Character.getType(c);
            boolean hidden = type == Character.CONTROL || type == Character.FORMAT || type == Character.SURROGATE
                    || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
            sb.append(hidden ? '?' : c);
        }
        j.field(name, sb.toString());
    }

    static String version(Class<?> c) {
        ModuleDescriptor d = c.getModule().getDescriptor();
        String v = d != null && d.version().isPresent() ? d.version().get().toString() : null;
        if (v == null) {
            v = c.getPackage() != null ? c.getPackage().getImplementationVersion() : null;
        }
        return v != null && VERSION.matcher(v).matches() ? v : "unknown";
    }

    private static String sha256(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }

    /** A compact JSON writer for the report: the library writes every name, and escapes every string. */
    private static final class Json {

        private final StringBuilder sb = new StringBuilder(4096);
        private boolean first = true;

        void open() {
            comma();
            sb.append('{');
            first = true;
        }

        void close() {
            sb.append('}');
            first = false;
        }

        void array() {
            comma();
            sb.append('[');
            first = true;
        }

        void closeArray() {
            sb.append(']');
            first = false;
        }

        Json name(String name) {
            comma();
            string(name);
            sb.append(':');
            first = true; // the value follows without a comma
            return this;
        }

        void field(String name, Object value) {
            name(name);
            value(value);
        }

        void value(Object value) {
            comma();
            if (value instanceof String s) {
                string(s);
            } else if (value instanceof Boolean || value instanceof Integer || value instanceof Long) {
                sb.append(value);
            } else {
                string(String.valueOf(value));
            }
            first = false;
        }

        private void comma() {
            if (!first) {
                sb.append(',');
            }
            first = false;
        }

        private void string(String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"' || c == '\\') {
                    sb.append('\\').append(c);
                } else if (c < 0x20 || c > 0x7E) {
                    sb.append(String.format("\\u%04x", (int) c));
                } else {
                    sb.append(c);
                }
            }
            sb.append('"');
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
