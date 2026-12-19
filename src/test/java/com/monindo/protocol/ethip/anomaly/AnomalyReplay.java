package com.monindo.protocol.ethip.anomaly;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.EthipException;
import com.monindo.protocol.ethip.codec.ConnectionManager;
import com.monindo.protocol.ethip.codec.Cpf;
import com.monindo.protocol.ethip.codec.EPath;
import com.monindo.protocol.ethip.codec.Encapsulation;
import com.monindo.protocol.ethip.codec.IdentityItem;
import com.monindo.protocol.ethip.codec.IoDatagram;
import com.monindo.protocol.ethip.codec.MessageRouter;
import com.monindo.protocol.ethip.codec.MultipleService;
import com.monindo.protocol.ethip.codec.Octets;
import com.monindo.protocol.ethip.codec.TagCodec;
import java.util.List;
import java.util.Optional;

/**
 * Replays the decoding of the frame of a report with the codecs of this library, as the role of the report reads it:
 * a client reads replies, a server reads requests. The outcome is where decoding stops, or that it went through.
 *
 * <p>Decoding only: the replay does not run a client or a server. It decodes the encapsulation header, the item
 * list, the Message Router header, the path of a request, and the data of the services that the library decodes
 * itself (Forward_Open, Forward_Close, Unconnected_Send, Multiple Service Packet, tag reads and writes, the tag list,
 * ListIdentity, class 1 datagrams). Add a service here before you write the fixture of an anomaly in its data.
 */
public final class AnomalyReplay {

    private static final int MAX_DEPTH = 4;

    private AnomalyReplay() {
    }

    /** The result of a replay. */
    public sealed interface Outcome {

        /** Decoding went through; {@code stage} is the deepest stage reached. */
        record Decoded(String stage) implements Outcome {
        }

        /** The library refuses the frame at {@code stage}, with the message of its decode failure. */
        record Refused(String stage, String message) implements Outcome {
        }

        /** An unchecked exception escaped a decoder: a library bug, and maybe a vulnerability. */
        record Crashed(RuntimeException error) implements Outcome {
        }
    }

    /** Thrown inside the replay to stop at a stage. */
    private static final class Stop extends RuntimeException {

        private static final long serialVersionUID = 1L;
        private final String stage;

        private Stop(String stage, String message) {
            super(message, null, false, false);
            this.stage = stage;
        }
    }

    /** Replays the frame at fault of a report. */
    public static Outcome replay(AnomalyReport report) {
        AnomalyReport.Frame frame = report.frameAtFault();
        boolean client = report.role().equals("client");
        boolean lenient = report.setting("acceptRepliesWithoutReplyBit");
        try {
            String stage = switch (frame.layer()) {
                case "io" -> io(frame.octets());
                case "cip" -> client ? reply(CipData.of(frame.octets()), lenient, 0)
                        : request(CipData.of(frame.octets()), 0);
                default -> encapsulation(frame.octets(), client, lenient);
            };
            return new Outcome.Decoded(stage);
        } catch (Stop s) {
            return new Outcome.Refused(s.stage, s.getMessage());
        } catch (RuntimeException e) {
            return new Outcome.Crashed(e);
        }
    }

    /** The outcome in words. */
    public static String describe(Outcome outcome) {
        return switch (outcome) {
            case Outcome.Decoded d -> "decoded (deepest stage " + d.stage() + ")";
            case Outcome.Refused r -> "refused at stage " + r.stage() + ": " + r.message();
            case Outcome.Crashed c -> "unchecked exception " + c.error().getClass().getName()
                    + " (a library bug; handle it as a possible vulnerability)";
        };
    }

    /** Whether the outcome is the expected one. */
    public static boolean matches(AnomalyReport.Expected expected, Outcome outcome) {
        return switch (outcome) {
            case Outcome.Decoded d -> expected.outcome().equals("decoded")
                    && expected.stage().map(d.stage()::equals).orElse(true);
            case Outcome.Refused r -> expected.outcome().equals("refused")
                    && expected.stage().map(r.stage()::equals).orElse(false);
            case Outcome.Crashed c -> false;
        };
    }

    // ---- stages --------------------------------------------------------------------------------------------------

    /** Runs a decoding step: a decode failure stops the replay at {@code stage}. */
    private static <T> T at(String stage, java.util.function.Supplier<T> step) {
        try {
            return step.get();
        } catch (EthipException e) {
            throw new Stop(stage, e.getMessage());
        }
    }

    private static String io(byte[] octets) {
        at("cpf", () -> IoDatagram.decode(octets));
        return "io";
    }

    private static String encapsulation(byte[] octets, boolean client, boolean lenient) {
        Encapsulation m = at("encapsulation", () -> Encapsulation.decode(octets));
        return switch (m.command()) {
            case Encapsulation.SEND_RR_DATA -> {
                CipData message = at("cpf", () -> Cpf.unconnectedData(Cpf.parseMessage(m.data())));
                yield client ? reply(message, lenient, 0) : request(message, 0);
            }
            case Encapsulation.SEND_UNIT_DATA -> {
                CipData message = at("cpf", () -> Cpf.connectedData(Cpf.parseMessage(m.data())).messageRouter());
                yield client ? reply(message, lenient, 0) : request(message, 0);
            }
            case Encapsulation.LIST_IDENTITY -> {
                if (!client) {
                    yield "encapsulation";
                }
                List<Cpf.Item> items = at("cpf", () -> Cpf.decode(Octets.Reader.of(m.data())));
                Cpf.Item identity = items.stream().filter(i -> i.type() == Cpf.LIST_IDENTITY).findFirst()
                        .orElseThrow(() -> new Stop("cpf", "no identity item"));
                at("service", () -> IdentityItem.decode(identity.data()));
                yield "service";
            }
            case Encapsulation.LIST_SERVICES, Encapsulation.LIST_INTERFACES -> {
                if (client) {
                    at("cpf", () -> Cpf.decode(Octets.Reader.of(m.data())));
                    yield "cpf";
                }
                yield "encapsulation";
            }
            default -> "encapsulation";
        };
    }

    /** A reply, as the client reads it. */
    private static String reply(CipData message, boolean lenient, int depth) {
        if (!lenient && message.length() > 0 && (message.unsigned(0, 1) & MessageRouter.REPLY_BIT) == 0) {
            throw new Stop("cip", "reply without the reply bit refused");
        }
        MessageRouter.Reply r = at("cip", () -> MessageRouter.parseReply(message, !lenient));
        boolean data = r.status().isSuccess() || r.status().general() == 0x06;
        switch (r.service()) {
            case MultipleService.SERVICE -> {
                if (depth < MAX_DEPTH && data) {
                    for (CipData one : at("service", () -> MultipleService.decode(r.data()))) {
                        reply(one, lenient, depth + 1);
                    }
                }
            }
            case TagCodec.READ, TagCodec.READ_FRAGMENTED -> {
                if (data && r.data().length() > 0) {
                    at("service", () -> {
                        Octets.Reader reader = Octets.Reader.of(r.data());
                        TagCodec.Type type = TagCodec.Type.read(reader);
                        return r.status().isSuccess() ? TagCodec.decodeValues(type, reader.rest()) : type;
                    });
                }
            }
            case TagCodec.INSTANCE_LIST -> {
                if (data) {
                    at("service", () -> instances(r.data()));
                }
            }
            case ConnectionManager.FORWARD_OPEN, ConnectionManager.LARGE_FORWARD_OPEN -> {
                if (r.status().isSuccess()) {
                    at("service", () -> ConnectionManager.decodeOpened(r.data()));
                }
            }
            default -> {
                // The client gives the data of the other services to the application as they are.
            }
        }
        return "service";
    }

    /** The entries of one page of the tag list. */
    private static Integer instances(CipData data) {
        Octets.Reader r = Octets.Reader.of(data);
        int n = 0;
        while (r.remaining() > 0) {
            r.u32();
            r.latin1(r.u16());
            r.u16();
            n++;
        }
        return n;
    }

    /** A request, as the server reads it. */
    private static String request(CipData message, int depth) {
        if (message.length() < 2) {
            throw new Stop("cip", "request without header");
        }
        if ((message.unsigned(0, 1) & MessageRouter.REPLY_BIT) != 0) {
            throw new Stop("cip", "request with the reply bit set");
        }
        if (2 + 2 * message.unsigned(1, 1) > message.length()) {
            throw new Stop("path", "path size invalid");
        }
        MessageRouter.Request r = at("cip", () -> MessageRouter.parseRequest(message));
        CipPath path = at("path", () -> EPath.decode(r.path().bytes()));
        int classId = path.segments().stream()
                .filter(s -> s instanceof CipPath.Logical l && l.type() == CipPath.LogicalType.CLASS)
                .map(s -> (int) ((CipPath.Logical) s).value()).findFirst().orElse(-1);
        boolean symbolic = !path.segments().isEmpty() && path.segments().get(0) instanceof CipPath.Symbol;
        int service = r.service();
        if (classId == 0x06 && service == ConnectionManager.UNCONNECTED_SEND) {
            ConnectionManager.Routed routed = at("service", () -> ConnectionManager.decodeUnconnectedSend(r.data()));
            at("path", () -> EPath.decode(routed.routePath().bytes()));
            if (depth < MAX_DEPTH) {
                return request(routed.request(), depth + 1);
            }
        } else if (classId == 0x06 && (service == ConnectionManager.FORWARD_OPEN
                || service == ConnectionManager.LARGE_FORWARD_OPEN)) {
            ConnectionManager.ForwardOpen open = at("service", () -> ConnectionManager.decodeForwardOpen(r.data(),
                    service == ConnectionManager.LARGE_FORWARD_OPEN));
            at("path", () -> EPath.decode(open.connectionPath().bytes()));
        } else if (classId == 0x06 && service == ConnectionManager.FORWARD_CLOSE) {
            at("service", () -> ConnectionManager.decodeForwardClose(r.data()));
        } else if (classId == 0x02 && service == MultipleService.SERVICE) {
            for (CipData one : at("service", () -> MultipleService.decode(r.data()))) {
                if (depth < MAX_DEPTH) {
                    request(one, depth + 1);
                }
            }
        } else if (symbolic && (service == TagCodec.WRITE || service == TagCodec.WRITE_FRAGMENTED)) {
            at("service", () -> {
                Octets.Reader reader = Octets.Reader.of(r.data());
                TagCodec.Type type = TagCodec.Type.read(reader);
                int count = reader.u16();
                if (service == TagCodec.WRITE_FRAGMENTED) {
                    reader.u32();
                    return Optional.of(count);
                }
                return Optional.of(TagCodec.decodeValues(type, reader.rest()));
            });
        }
        return "service";
    }
}
