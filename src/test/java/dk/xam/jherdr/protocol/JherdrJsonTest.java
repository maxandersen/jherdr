package dk.xam.jherdr.protocol;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JherdrJsonTest {
    record Sample(@JsonProperty("pane_id") String paneId) {}

    @Test
    void unknownFieldsAreIgnored() throws Exception {
        var s = JherdrJson.MAPPER.readValue("{\"pane_id\":\"p1\",\"brand_new_field\":42}", Sample.class);
        assertEquals("p1", s.paneId());
    }

    @Test
    void errorExceptionCarriesCode() {
        var e = new HerdrErrorException("not_found", "pane not found");
        assertEquals("not_found", e.code());
        assertTrue(e.getMessage().contains("pane not found"));
    }
}
