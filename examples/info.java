///usr/bin/env jbang "$0" "$@" ; exit $?
//DEPS dk.xam:jherdr:0.1.0-SNAPSHOT

import dk.xam.jherdr.*;
import dk.xam.jherdr.api.params.*;

public class info {
    public static void main(String... args) throws Exception {
        try (var herdr = Herdr.connect()) {
            System.out.println("herdr " + herdr.serverVersion()
                    + " (protocol " + herdr.serverProtocol() + ")");

            var workspaces = herdr.api().workspace().list(new EmptyParams()).workspaces();
            System.out.println("\nWorkspaces (" + workspaces.size() + "):");
            for (var ws : workspaces) {
                System.out.println("  " + ws.label()
                        + " [" + ws.workspaceId().value() + "]"
                        + " tabs=" + ws.tabCount()
                        + " panes=" + ws.paneCount()
                        + (ws.focused() ? " *focused*" : ""));

                var tabs = herdr.api().tab().list(new TabListParams(ws.workspaceId())).tabs();
                for (var tab : tabs) {
                    System.out.println("    tab: " + tab.label()
                            + " [" + tab.tabId().value() + "]"
                            + " panes=" + tab.paneCount()
                            + (tab.focused() ? " *focused*" : ""));
                }
            }

            // pane.current only works from inside a herdr pane
            try {
                var pane = herdr.api().pane().current(new PaneCurrentParams(null)).pane();
                System.out.println("\nCurrent pane: " + pane.paneId().value()
                        + " (agent: " + pane.agentStatus() + ")");
            } catch (Exception e) {
                System.out.println("\nNo current pane (not running inside herdr)");
            }
        }
    }
}
