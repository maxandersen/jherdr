package dk.xam.jherdr.api;

import dk.xam.jherdr.api.ids.PaneId;
import dk.xam.jherdr.protocol.JherdrJson;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IdsTest {
    record Holder(PaneId paneId) {}

    @Test
    void idSerializesAsPlainString() throws Exception {
        assertEquals("\"p1\"", JherdrJson.MAPPER.writeValueAsString(new PaneId("p1")));
        var h = JherdrJson.MAPPER.readValue("{\"paneId\":\"p2\"}", Holder.class);
        assertEquals(new PaneId("p2"), h.paneId());
    }
}
