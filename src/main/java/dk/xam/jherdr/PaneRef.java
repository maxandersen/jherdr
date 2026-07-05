package dk.xam.jherdr;

import dk.xam.jherdr.api.ids.PaneId;
import dk.xam.jherdr.api.params.*;
import dk.xam.jherdr.api.results.PaneInfo;
import dk.xam.jherdr.api.results.ResponseResult;
import java.time.Duration;

public final class PaneRef {
    private final Herdr herdr;
    private final PaneId id;

    PaneRef(Herdr herdr, PaneId id) { this.herdr = herdr; this.id = id; }

    static PaneRef current(Herdr herdr) {
        try {
            return new PaneRef(herdr, herdr.api().pane().current(new PaneCurrentParams(null)).pane().paneId());
        } catch (dk.xam.jherdr.protocol.HerdrException e) {
            throw new dk.xam.jherdr.protocol.HerdrProtocolException(
                    "pane.current failed — is this running inside a herdr pane? "
                    + "(use herdr.api().pane().get(paneId) with an explicit pane id instead)", e);
        }
    }

    public PaneId id() { return id; }
    public PaneInfo info() { return herdr.api().pane().get(new PaneTarget(id)).pane(); }
    public void sendText(String text) { herdr.api().pane().sendText(new PaneSendTextParams(id, text)); }
    public void sendLine(String line) { sendText(line + "\n"); }

    /** Waits until the pane's recent output contains {@code substring}. */
    public ResponseResult.OutputMatchedResult waitFor(String substring, Duration timeout) {
        // OutputMatch is a generated sealed union: substring | regex.
        var match = new OutputMatch.SubstringMatch(substring);
        return herdr.api().pane().waitForOutput(new PaneWaitForOutputParams(
                null, match, id, ReadSource.RECENT, true, timeout.toMillis()));
    }
}
