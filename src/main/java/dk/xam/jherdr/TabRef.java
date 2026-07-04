package dk.xam.jherdr;

import dk.xam.jherdr.api.ids.TabId;
import dk.xam.jherdr.api.params.TabCreateParams;
import dk.xam.jherdr.api.params.TabListParams;

public final class TabRef {
    private final Herdr herdr;
    private final WorkspaceRef workspace;
    private final String label;
    private TabId id;
    private PaneRef rootPane;

    TabRef(Herdr herdr, WorkspaceRef workspace, String label) {
        this.herdr = herdr; this.workspace = workspace; this.label = label;
    }

    public TabRef orCreate() {
        var existing = herdr.api().tab().list(new TabListParams(workspace.id())).tabs().stream()
                .filter(t -> label.equals(t.label())).findFirst();
        if (existing.isPresent()) {
            id = existing.get().tabId();
        } else {
            var created = herdr.api().tab().create(
                    new TabCreateParams(null, null, false, label, workspace.id()));
            id = created.tab().tabId();
            rootPane = new PaneRef(herdr, created.rootPane().paneId());
        }
        return this;
    }

    public TabId id() { if (id == null) orCreate(); return id; }

    /** The tab's root pane (from creation) — or the tab's first listed pane. */
    public PaneRef pane() {
        orCreate();
        if (rootPane != null) return rootPane;
        // PaneListParams has one component: workspace_id (nullable)
        var panes = herdr.api().pane().list(new dk.xam.jherdr.api.params.PaneListParams(workspace.id())).panes();
        return panes.stream().filter(p -> id().equals(p.tabId())).findFirst()
                .map(p -> new PaneRef(herdr, p.paneId()))
                .orElseThrow(() -> new dk.xam.jherdr.protocol.HerdrProtocolException("tab " + id() + " has no panes"));
    }
}
