package com.monindo.protocol.ethip.anomaly;

import com.monindo.protocol.ethip.kb.MiniJson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * An anomaly report of the library (format {@code ethip-anomaly/1}), or a regression fixture made from one: the
 * report plus {@code issue}, {@code expected} and {@code note}.
 *
 * <p>A report comes from a public issue: it is untrusted input. Validation is strict. Every field has a type, a range
 * and a size. Unknown keys and duplicate keys are refused. Each frame must match its SHA-256, and each redaction must
 * lie inside its frame. {@link #parse} throws {@link IllegalArgumentException} with the path of the first bad field.
 * {@code scripts/anomaly.py} of ethip-home applies the same rules: change both together.
 */
public record AnomalyReport(String id, String signature, boolean security, String role, String transport,
                            Map<String, Object> settings, Event event, List<Frame> frames, Optional<String> issue,
                            Optional<Expected> expected) {

    public static final String SCHEMA = "ethip-anomaly/1";

    /** Most frames in one report. */
    public static final int MAX_FRAMES = 8;
    /** Most octets in one frame. */
    public static final int MAX_FRAME_OCTETS = 8192;
    /** Most redactions in one frame. */
    public static final int MAX_REDACTIONS = 256;

    public static final Set<String> STAGES = Set.of("encapsulation", "cpf", "cip", "path", "service", "io",
            "transaction");
    public static final Set<String> LAYERS = Set.of("encapsulation", "io", "cip");
    public static final Set<String> REDACTIONS = Set.of("address", "symbol", "service-data", "io-data");

    private static final Set<String> REPORT_KEYS = Set.of("schema", "id", "signature", "security", "time", "library",
            "java", "os", "role", "transport", "settings", "event", "peer", "frames", "occurrences");
    private static final Set<String> FIXTURE_KEYS = Set.of("issue", "expected", "note");
    private static final Set<String> LIBRARIES = Set.of("ethip-common", "ethip-client", "ethip-server");
    private static final Set<String> EVENT_KEYS = Set.of("type", "stage", "frame", "message", "command", "cip",
            "service", "offset", "site", "stack");
    /**
     * The identity of the peer device, to tell a vendor's behaviour from a library bug: from its ListIdentity reply, or
     * the originator vendor of a connection. Product data, not site data: the library logs them as they are.
     */
    private static final Set<String> PEER_KEYS = Set.of("address", "vendorId", "deviceType", "productCode",
            "revision", "productName");
    private static final Set<String> FRAME_KEYS = Set.of("dir", "t", "layer", "hex", "sha256", "redacted");
    private static final Set<String> REDACTION_KEYS = Set.of("offset", "length", "why");
    private static final Set<String> EXPECTED_KEYS = Set.of("outcome", "stage");

    private static final Pattern ID = Pattern.compile("[0-9a-f]{8}");
    private static final Pattern SIGNATURE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._/-]{0,159}");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");
    private static final Pattern TYPE = Pattern.compile("[A-Z][A-Z_]{0,63}");
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{0,63}");
    private static final Pattern HEX = Pattern.compile("([0-9a-f]{2})*");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern SETTING = Pattern.compile("[A-Za-z][A-Za-z0-9.]{0,63}");
    private static final Pattern REVISION = Pattern.compile("[0-9]{1,3}\\.[0-9]{1,3}");
    private static final Pattern ISSUE = Pattern.compile("https://[A-Za-z0-9./_-]{1,200}");

    public AnomalyReport {
        settings = Map.copyOf(settings);
        frames = List.copyOf(frames);
    }

    /**
     * What the library saw.
     *
     * @param type    the diagnostic event type, for example {@code SECURITY_MALFORMED}
     * @param stage   where decoding stopped
     * @param command the encapsulation command, when the header decodes
     * @param cip     {@code request} or {@code reply}, when the frame holds a Message Router message
     * @param service the CIP service, when the Message Router header decodes
     */
    public record Event(String type, String stage, int frame, String message, Optional<String> command,
                        Optional<String> cip, Optional<String> service, Optional<String> site) {
    }

    /**
     * One frame, as the library logged it: the redacted octets, not those of the wire.
     *
     * @param dir   {@code in} (received) or {@code out} (sent)
     * @param layer where {@link #octets()} start: {@code encapsulation} (the 24-octet header), {@code io} (a class 1
     *              datagram) or {@code cip} (a Message Router message alone)
     */
    public record Frame(String dir, String layer, byte[] octets, List<Redaction> redacted) {

        public Frame {
            octets = octets.clone();
            redacted = List.copyOf(redacted);
        }

        @Override
        public byte[] octets() {
            return octets.clone();
        }
    }

    /** Octets the library changed before it logged the frame, and why. */
    public record Redaction(int offset, int length, String why) {
    }

    /**
     * The outcome that the protocol requires, written by the maintainer in a fixture.
     *
     * @param outcome {@code decoded} or {@code refused}
     * @param stage   for {@code refused}, where; for {@code decoded}, optionally the deepest stage reached
     */
    public record Expected(String outcome, Optional<String> stage) {
    }

    /** Reads a fixture file: a report, optionally with {@code issue}, {@code expected} and {@code note}. */
    public static AnomalyReport read(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8), true);
    }

    /**
     * Parses and validates a report.
     *
     * @param fixture whether the fixture keys ({@code issue}, {@code expected}, {@code note}) are allowed
     */
    public static AnomalyReport parse(String json, boolean fixture) {
        Object root;
        try {
            root = MiniJson.parse(json);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("not valid JSON: " + e.getMessage(), e);
        }
        Map<String, Object> o = object(root, "report");
        Set<String> allowed = new HashSet<>(REPORT_KEYS);
        if (fixture) {
            allowed.addAll(FIXTURE_KEYS);
        }
        keys(o, allowed, "report");
        if (!SCHEMA.equals(o.get("schema"))) {
            throw bad("schema", "expected \"" + SCHEMA + "\"");
        }
        String id = text(o, "id", ID, true, "id").orElseThrow();
        String signature = text(o, "signature", SIGNATURE, true, "signature").orElseThrow();
        boolean security = bool(o, "security", "security");
        optionalText(o, "time", 40, "time");
        Map<String, Object> library = object(required(o, "library", "library"), "library");
        keys(library, LIBRARIES, "library");
        if (!library.containsKey("ethip-common")) {
            throw bad("library", "ethip-common is missing");
        }
        for (String k : library.keySet()) {
            text(library, k, VERSION, true, "library." + k);
        }
        optionalText(o, "java", 40, "java").orElseThrow(() -> bad("java", "missing"));
        optionalText(o, "os", 40, "os");
        String role = oneOf(o, "role", Set.of("client", "server"), "role");
        String transport = oneOf(o, "transport", Set.of("tcp", "udp"), "transport");
        Map<String, Object> settings = o.containsKey("settings") ? settings(o.get("settings")) : Map.of();
        List<Frame> frames = frames(o.get("frames"));
        Event event = event(object(required(o, "event", "event"), "event"), frames.size());
        for (int i = 0; i < frames.size(); i++) {
            if (frames.get(i).layer().equals("cip") && i != event.frame()) {
                throw bad("frames[" + i + "].layer", "cip is allowed only for the frame of the event");
            }
        }
        if (o.containsKey("peer")) {
            peer(object(o.get("peer"), "peer"));
        }
        if (o.containsKey("occurrences")) {
            integer(o, "occurrences", 1, Integer.MAX_VALUE, "occurrences");
        }
        Optional<String> issue = text(o, "issue", ISSUE, false, "issue");
        Optional<Expected> expected = o.get("expected") == null ? Optional.empty()
                : Optional.of(expected(object(o.get("expected"), "expected")));
        optionalText(o, "note", 2000, "note");
        return new AnomalyReport(id, signature, security, role, transport, settings, event, frames, issue,
                expected);
    }

    /** The frame the event is about. */
    public Frame frameAtFault() {
        return frames.get(event.frame());
    }

    /** A boolean setting of the report, {@code false} when absent. */
    public boolean setting(String name) {
        return Boolean.TRUE.equals(settings.get(name));
    }

    private static Event event(Map<String, Object> e, int frameCount) {
        keys(e, EVENT_KEYS, "event");
        String type = text(e, "type", TYPE, true, "event.type").orElseThrow();
        String stage = oneOf(e, "stage", STAGES, "event.stage");
        int frame = integer(e, "frame", 0, frameCount - 1, "event.frame");
        String message = optionalText(e, "message", 300, "event.message")
                .orElseThrow(() -> bad("event.message", "missing"));
        Optional<String> command = text(e, "command", NAME, false, "event.command");
        Optional<String> cip = e.containsKey("cip")
                ? Optional.of(oneOf(e, "cip", Set.of("request", "reply"), "event.cip")) : Optional.empty();
        Optional<String> service = text(e, "service", NAME, false, "event.service");
        if (e.containsKey("offset")) {
            integer(e, "offset", 0, MAX_FRAME_OCTETS, "event.offset");
        }
        Optional<String> site = optionalText(e, "site", 120, "event.site");
        if (e.containsKey("stack")) {
            List<Object> stack = array(e.get("stack"), "event.stack");
            if (stack.size() > 16) {
                throw bad("event.stack", "more than 16 lines");
            }
            for (int i = 0; i < stack.size(); i++) {
                if (!(stack.get(i) instanceof String s) || s.length() > 200 || !s.startsWith("com.monindo.")) {
                    throw bad("event.stack[" + i + "]", "a library frame of at most 200 characters");
                }
            }
        }
        return new Event(type, stage, frame, message, command, cip, service, site);
    }

    private static List<Frame> frames(Object value) {
        List<Object> list = array(value, "frames");
        if (list.isEmpty() || list.size() > MAX_FRAMES) {
            throw bad("frames", "1 to " + MAX_FRAMES + " frames");
        }
        List<Frame> frames = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String at = "frames[" + i + "]";
            Map<String, Object> f = object(list.get(i), at);
            keys(f, FRAME_KEYS, at);
            String dir = oneOf(f, "dir", Set.of("in", "out"), at + ".dir");
            if (f.containsKey("t")) {
                integer(f, "t", 0, Integer.MAX_VALUE, at + ".t");
            }
            String layer = oneOf(f, "layer", LAYERS, at + ".layer");
            String hex = text(f, "hex", HEX, true, at + ".hex").orElseThrow();
            byte[] octets = HexFormat.of().parseHex(hex);
            if (octets.length == 0 || octets.length > MAX_FRAME_OCTETS) {
                throw bad(at + ".hex", "1 to " + MAX_FRAME_OCTETS + " octets");
            }
            String sha = text(f, "sha256", SHA256, true, at + ".sha256").orElseThrow();
            if (!sha.equals(sha256(octets))) {
                throw bad(at + ".sha256", "does not match the octets (the hex was changed or cut)");
            }
            List<Redaction> redacted = new ArrayList<>();
            if (f.containsKey("redacted")) {
                List<Object> rs = array(f.get("redacted"), at + ".redacted");
                if (rs.size() > MAX_REDACTIONS) {
                    throw bad(at + ".redacted", "more than " + MAX_REDACTIONS + " redactions");
                }
                for (int j = 0; j < rs.size(); j++) {
                    String rat = at + ".redacted[" + j + "]";
                    Map<String, Object> r = object(rs.get(j), rat);
                    keys(r, REDACTION_KEYS, rat);
                    int offset = integer(r, "offset", 0, octets.length - 1, rat + ".offset");
                    int length = integer(r, "length", 1, octets.length - offset, rat + ".length");
                    redacted.add(new Redaction(offset, length, oneOf(r, "why", REDACTIONS, rat + ".why")));
                }
            }
            frames.add(new Frame(dir, layer, octets, redacted));
        }
        return frames;
    }

    private static void peer(Map<String, Object> p) {
        keys(p, PEER_KEYS, "peer");
        optionalText(p, "address", 64, "peer.address");
        for (String k : List.of("vendorId", "deviceType", "productCode")) {
            if (p.containsKey(k)) {
                integer(p, k, 0, 0xFFFF, "peer." + k);
            }
        }
        text(p, "revision", REVISION, false, "peer.revision");
        optionalText(p, "productName", 64, "peer.productName");
    }

    private static Map<String, Object> settings(Object value) {
        Map<String, Object> s = object(value, "settings");
        if (s.size() > 32) {
            throw bad("settings", "more than 32 entries");
        }
        for (Map.Entry<String, Object> e : s.entrySet()) {
            String at = "settings." + e.getKey();
            if (!SETTING.matcher(e.getKey()).matches()) {
                throw bad(at, "not a setting name");
            }
            Object v = e.getValue();
            boolean ok = v instanceof Boolean || v instanceof Long
                    || v instanceof String str && str.length() <= 64 && printable(str);
            if (!ok) {
                throw bad(at, "a boolean, an integer or a short string");
            }
        }
        return s;
    }

    private static Expected expected(Map<String, Object> x) {
        keys(x, EXPECTED_KEYS, "expected");
        String outcome = oneOf(x, "outcome", Set.of("decoded", "refused"), "expected.outcome");
        Optional<String> stage = x.containsKey("stage")
                ? Optional.of(oneOf(x, "stage", STAGES, "expected.stage")) : Optional.empty();
        if (outcome.equals("refused") && stage.isEmpty()) {
            throw bad("expected.stage", "required when the outcome is refused");
        }
        return new Expected(outcome, stage);
    }

    // ---- field helpers ---------------------------------------------------------------------------------------------

    private static Object required(Map<String, Object> o, String key, String at) {
        Object v = o.get(key);
        if (v == null) {
            throw bad(at, "missing");
        }
        return v;
    }

    private static Map<String, Object> object(Object value, String at) {
        if (!(value instanceof Map<?, ?>)) {
            throw bad(at, "expected an object");
        }
        return MiniJson.object(value);
    }

    private static List<Object> array(Object value, String at) {
        if (!(value instanceof List<?>)) {
            throw bad(at, "expected an array");
        }
        return MiniJson.array(value);
    }

    private static void keys(Map<String, Object> o, Set<String> allowed, String at) {
        for (String k : o.keySet()) {
            if (!allowed.contains(k)) {
                throw bad(at, "unknown key \"" + (k.length() > 40 ? k.substring(0, 40) + "..." : k) + "\"");
            }
        }
    }

    private static Optional<String> text(Map<String, Object> o, String key, Pattern pattern, boolean required,
                                         String at) {
        Object v = o.get(key);
        if (v == null) {
            if (required) {
                throw bad(at, "missing");
            }
            return Optional.empty();
        }
        if (!(v instanceof String s) || !pattern.matcher(s).matches()) {
            throw bad(at, "does not match " + pattern.pattern());
        }
        return Optional.of(s);
    }

    private static Optional<String> optionalText(Map<String, Object> o, String key, int max, String at) {
        Object v = o.get(key);
        if (v == null) {
            return Optional.empty();
        }
        if (!(v instanceof String s) || s.length() > max || !printable(s)) {
            throw bad(at, "a printable string of at most " + max + " characters");
        }
        return Optional.of(s);
    }

    private static String oneOf(Map<String, Object> o, String key, Set<String> values, String at) {
        Object v = o.get(key);
        if (!(v instanceof String s) || !values.contains(s)) {
            throw bad(at, "expected one of " + new TreeSet<>(values));
        }
        return s;
    }

    private static boolean bool(Map<String, Object> o, String key, String at) {
        if (!(o.get(key) instanceof Boolean b)) {
            throw bad(at, "expected true or false");
        }
        return b;
    }

    private static int integer(Map<String, Object> o, String key, int min, int max, String at) {
        if (!(o.get(key) instanceof Long n) || n < min || n > max) {
            throw bad(at, "expected an integer in " + min + ".." + max);
        }
        return n.intValue();
    }

    /** No control, format or line-separator character: the text of a report stays on one log line. */
    private static boolean printable(String s) {
        for (int i = 0; i < s.length(); i++) {
            int type = Character.getType(s.charAt(i));
            if (type == Character.CONTROL || type == Character.FORMAT || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR || type == Character.SURROGATE) {
                return false;
            }
        }
        return true;
    }

    static String sha256(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static IllegalArgumentException bad(String at, String why) {
        return new IllegalArgumentException(at + ": " + why);
    }
}
