package dk.xam.jherdr;

import dk.xam.jherdr.api.ids.WorkspaceId;
import dk.xam.jherdr.api.params.EmptyParams;
import dk.xam.jherdr.api.params.WorkspaceCreateParams;
import dk.xam.jherdr.api.results.WorkspaceInfo;
import java.util.Optional;

/** A workspace addressed by label; resolve/materialize with orCreate(). */
public final class WorkspaceRef {
    private final Herdr herdr;
    private final String label;
    private WorkspaceId id;

    WorkspaceRef(Herdr herdr, String label) { this.herdr = herdr; this.label = label; }

    public WorkspaceRef orCreate() {
        find().ifPresentOrElse(
                ws -> id = ws.workspaceId(),
                () -> id = herdr.api().workspace()
                        .create(new WorkspaceCreateParams(null, null, false, label))
                        .workspace().workspaceId());
        return this;
    }

    public Optional<WorkspaceInfo> find() {
        return herdr.api().workspace().list(new EmptyParams()).workspaces().stream()
                .filter(w -> label.equals(w.label()))
                .findFirst();
    }

    public WorkspaceId id() {
        if (id == null) orCreate();
        return id;
    }

    public TabRef tab(String label) { return new TabRef(herdr, this, label); }
}
