# jherdr

Java client for the [herdr](https://herdr.dev) socket API. One artifact, three layers:

- **Facade** (`dk.xam.jherdr`) — one-liner scripting: `Herdr.connect()`, fluent refs, events
- **Typed API** (`dk.xam.jherdr.api`) — generated from the herdr JSON schema, every method callable with records
- **Protocol** (`dk.xam.jherdr.protocol`) — raw `connection.call("method", jsonNode)` for anything

Requires JDK 21+. Single runtime dependency: Jackson.

## Quick start

### JBang

```sh
jbang examples/info.java
```

Lists server info, workspaces, and tabs — works from any terminal:

```java
///usr/bin/env jbang "$0" "$@" ; exit $?
//DEPS dk.xam:jherdr:0.1.0-SNAPSHOT

import dk.xam.jherdr.*;
import dk.xam.jherdr.api.params.*;

public class info {
    public static void main(String... args) throws Exception {
        try (var herdr = Herdr.connect()) {
            System.out.println("herdr " + herdr.serverVersion());
            var workspaces = herdr.api().workspace().list(new EmptyParams()).workspaces();
            for (var ws : workspaces)
                System.out.println("  " + ws.label() + " (" + ws.paneCount() + " panes)");
        }
    }
}
```

> **Note:** `herdr.currentPane()` only works from inside a herdr-managed pane.
> From a regular terminal, use explicit pane ids via `herdr.api().pane().get(...)`.

### Workspace/tab/pane orchestration

```java
try (var herdr = Herdr.connect()) {
    var ws = herdr.workspace("myproject").orCreate();
    var tab = ws.tab("build").orCreate();
    var pane = tab.pane();
    pane.sendLine("mvn -q verify");
    pane.waitFor("BUILD SUCCESS", Duration.ofMinutes(10));
}
```

### Events

```java
try (var herdr = Herdr.connect();
     var sub = herdr.events().subscribe(EventFilter.panes())) {
    for (var event : sub) {
        System.out.println(event);
        // EventData.PaneFocusedEvent, EventData.PaneClosedEvent, ...
        // Unknown event types → EventData.Unknown (never throws)
    }
}
```

Or with a callback:

```java
try (var sub = herdr.events().subscribe(EventFilter.panes())
        .onEvent(ev -> System.out.println(ev))) {
    Thread.sleep(60_000); // events dispatched on a virtual thread
}
```

### Typed API (generated)

```java
var herdr = Herdr.connect();
// Dot-namespaced like the wire protocol
var info = herdr.api().pane().get(new PaneTarget(new PaneId("p1")));
System.out.println(info.pane().paneId());

// Every method is callable, even unmapped ones (returns ResponseResult)
var raw = herdr.api().server().stop(new EmptyParams());
```

### Raw protocol

```java
var herdr = Herdr.connect();
JsonNode result = herdr.raw("some.future.method", paramsNode);
```

## Building from source

Requires JDK 21+ and [JBang](https://www.jbang.dev) (for codegen).

```sh
mvn test
```

The build runs `codegen/GenerateHerdrProtocol.java` during `generate-sources` to produce
typed records from `schema/herdr-schema.json`. Generated sources land in
`target/generated-sources/jherdr/`.

## Regenerating after a herdr update

```sh
herdr api schema --json > schema/herdr-schema.json
shasum -a 256 schema/herdr-schema.json | awk '{print $1}' > schema/herdr-schema.sha256
mvn generate-sources
```

Review the diff in generated sources. If herdr added new methods, map their return types
in `codegen/method-results.properties` to get typed returns instead of the `ResponseResult`
fallback. The build fails on typos (unknown method or result type in the mapping).

## Test jar

`FakeHerdrServer` is published as a test-jar for downstream projects:

```xml
<dependency>
    <groupId>dk.xam</groupId>
    <artifactId>jherdr</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <type>test-jar</type>
    <scope>test</scope>
</dependency>
```

## Limitations

- **Windows support untested** — `NamedPipeTransport` and pipe path resolution are implemented but not yet verified on a real Windows herdr install.
- **Facade coverage** — `workspace()`, `tab()`, `pane()`, `events()` have ergonomic wrappers. Everything else is callable via `api()` (typed) or `raw()` (any method).
- **Socket resolution** — follows `HERDR_SOCKET_PATH` → `HERDR_SESSION` → platform default.
- **No `HerdrModel`/runtime helpers** yet — agent activity, layout DSL, plugin tooling are on the roadmap.
- **Not on Maven Central** — build from source or install locally with `mvn install`.
