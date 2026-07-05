package dk.xam.jherdr;

import dk.xam.jherdr.api.params.EventsSubscribeParams;
import dk.xam.jherdr.api.params.Subscription;
import java.util.ArrayList;
import java.util.List;

/** Builds the subscriptions list for events.subscribe. */
public final class EventFilter {
    private final List<Subscription> subscriptions = new ArrayList<>();

    public static EventFilter of(Subscription... subs) {
        var f = new EventFilter();
        for (var s : subs) f.subscriptions.add(s);
        return f;
    }

    public static EventFilter panes() {
        return of(new Subscription.PaneCreatedSub(), new Subscription.PaneClosedSub(),
                new Subscription.PaneFocusedSub(), new Subscription.PaneMovedSub(),
                new Subscription.PaneExitedSub(), new Subscription.PaneAgentDetectedSub());
    }

    public static EventFilter tabs() {
        return of(new Subscription.TabCreatedSub(), new Subscription.TabClosedSub(),
                new Subscription.TabFocusedSub(), new Subscription.TabRenamedSub(),
                new Subscription.TabMovedSub());
    }

    public static EventFilter workspaces() {
        return of(new Subscription.WorkspaceCreatedSub(), new Subscription.WorkspaceUpdatedSub(),
                new Subscription.WorkspaceRenamedSub(), new Subscription.WorkspaceMovedSub(),
                new Subscription.WorkspaceClosedSub(), new Subscription.WorkspaceFocusedSub());
    }

    public EventFilter and(EventFilter other) {
        subscriptions.addAll(other.subscriptions);
        return this;
    }

    EventsSubscribeParams toParams() { return new EventsSubscribeParams(List.copyOf(subscriptions)); }
}
