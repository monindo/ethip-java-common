package com.monindo.protocol.ethip.codec;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.EthipException;
import com.monindo.protocol.ethip.MalformedMessageException;
import com.monindo.protocol.ethip.kb.Kb;
import com.monindo.protocol.ethip.kb.MiniJson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import com.monindo.protocol.ethip.kb.Requirement;
import org.junit.jupiter.api.Test;

/** Frames of the lab targets and the lab harness: decode, compare, encode again. */
class FrameVectorTest {

    private static final Path PUBLIC = Path.of("src/test/resources/fixtures/regression/frame-vectors.json");
    private static final Path PRIVATE = Path.of("src/test/fixtures/private/frame-vectors.json");

    @Test
    @Requirement({"REQ-ENCAP-001", "REQ-DISC-002", "REQ-MR-001", "REQ-ROB-002", "REQ-IO-001"})
    void publicVectors() throws IOException {
        replay(PUBLIC);
    }

    @Test
    void privateVectors() throws IOException {
        Path file = Kb.privateFixture("frame-vectors.json");
        assertThat(file).endsWith(PRIVATE.getFileName());
        replay(file);
    }

    @SuppressWarnings("unchecked")
    private static void replay(Path file) throws IOException {
        Map<String, Object> root = (Map<String, Object>) MiniJson.parse(Files.readString(file));
        List<String> failures = new ArrayList<>();
        int decoded = 0;
        for (Object o : (List<Object>) root.get("vectors")) {
            Map<String, Object> v = (Map<String, Object>) o;
            Map<String, Object> expected = (Map<String, Object>) v.get("decode");
            byte[] octets = HexFormat.of().parseHex((String) v.get("hex"));
            if (!expected.containsKey("command")) {
                try {
                    checkDatagram(expected, octets);
                    decoded++;
                } catch (EthipException | AssertionError e) {
                    failures.add(v.get("id") + ": " + e.getMessage());
                }
                continue;
            }
            // Lab replies that do not decode, and the requests that EPATH-003 malforms on purpose.
            boolean bad = !((List<Object>) expected.get("problems")).isEmpty()
                    || "EPATH-003".equals(v.get("scenario")) && "to-target".equals(v.get("direction"))
                            && octets.length == 46 && octets[octets.length - 5] == 8;
            try {
                check(expected, octets, "from-target".equals(v.get("direction")));
                decoded++;
                if (bad) {
                    failures.add(v.get("id") + ": accepted a frame that must be rejected");
                }
            } catch (EthipException e) {
                if (!bad) {
                    failures.add(v.get("id") + ": " + e.getMessage());
                }
            } catch (AssertionError e) {
                failures.add(v.get("id") + ": " + e.getMessage());
            }
        }
        assertThat(failures).isEmpty();
        assertThat(decoded).isPositive();
    }

    private static void checkDatagram(Map<String, Object> expected, byte[] octets) {
        IoDatagram d = IoDatagram.decode(octets);
        assertThat(d.connectionId()).isEqualTo(number(expected, "conn_id"));
        assertThat(d.sequence()).isEqualTo(number(expected, "encap_seq"));
        assertThat((long) d.cipSequence()).isEqualTo(number(expected, "cip_seq"));
        assertThat((long) d.body().length()).isEqualTo(number(expected, "data_len"));
        assertThat(d.encode()).isEqualTo(octets);
    }

    private static void check(Map<String, Object> expected, byte[] octets, boolean reply) {
        Encapsulation m = Encapsulation.decode(octets);
        assertThat((long) m.command()).isEqualTo(number(expected, "command"));
        assertThat(m.session()).isEqualTo(number(expected, "session"));
        assertThat(m.status()).isEqualTo(number(expected, "status"));
        assertThat((long) m.data().length()).isEqualTo(number(expected, "length"));
        assertThat(m.encode()).isEqualTo(octets);
        if (!expected.containsKey("cpf")) {
            return;
        }
        List<Cpf.Item> items = m.command() == Encapsulation.SEND_RR_DATA || m.command() == Encapsulation.SEND_UNIT_DATA
                ? Cpf.parseMessage(m.data()) : Cpf.decode(Octets.Reader.of(m.data()));
        assertThat(items.stream().map(Cpf.Item::type).map(Integer::longValue).toList())
                .isEqualTo(expected.get("cpf") instanceof List<?> l
                        ? l.stream().map(n -> ((Number) n).longValue()).toList() : List.of());
        CipData mr;
        if (m.command() == Encapsulation.SEND_RR_DATA) {
            mr = Cpf.unconnectedData(items);
        } else if (m.command() == Encapsulation.SEND_UNIT_DATA) {
            mr = Cpf.connectedData(items).messageRouter();
        } else {
            if (expected.containsKey("identity")) {
                IdentityItem.Decoded id = IdentityItem.decode(items.get(0).data());
                Map<?, ?> want = (Map<?, ?>) expected.get("identity");
                assertThat(id.identity().productName()).isEqualTo(want.get("product_name"));
                assertThat((long) id.identity().vendorId()).isEqualTo(((Number) want.get("vendor_id")).longValue());
                assertThat(IdentityItem.encode(id.address(), id.identity())).isEqualTo(items.get(0).data());
            }
            return;
        }
        if (reply && expected.containsKey("general_status")) {
            MessageRouter.Reply r = MessageRouter.parseReply(mr);
            assertThat((long) r.status().general()).isEqualTo(number(expected, "general_status"));
            assertThat(MessageRouter.reply(r)).isEqualTo(mr);
        } else if (!reply && expected.containsKey("mr_service")) {
            MessageRouter.Request r = MessageRouter.parseRequest(mr);
            assertThat((long) r.service()).isEqualTo(number(expected, "mr_service"));
            CipPath path = EPath.decode(r.path().bytes());
            assertThat(path).isNotNull();
        }
    }

    private static long number(Map<String, Object> map, String key) {
        Object n = map.get(key);
        if (!(n instanceof Number number)) {
            throw new MalformedMessageException("vector without " + key);
        }
        return number.longValue();
    }
}
