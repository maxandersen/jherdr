///usr/bin/env jbang "$0" "$@" ; exit $?
//DEPS com.fasterxml.jackson.core:jackson-databind:2.18.2
//JAVA 21
package dk.xam.jherdr.codegen;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * Generates dk.xam.jherdr.api sources from the herdr JSON schema.
 * Usage: GenerateHerdrProtocol <schema.json> <outDir> <method-results.properties>
 */
public class GenerateHerdrProtocol {
    static final String HEADER = "// Generated from herdr api schema --json. Do not edit by hand.\n";
    static final String BASE_PKG = "dk.xam.jherdr.api";
    // property-name → hand-written id wrapper (dk.xam.jherdr.api.ids)
    static final Map<String, String> ID_TYPES = Map.of(
            "workspace_id", "WorkspaceId", "tab_id", "TabId", "pane_id", "PaneId",
            "terminal_id", "TerminalId", "agent_id", "AgentId", "worktree_id", "WorktreeId",
            "target_pane_id", "PaneId", "caller_pane_id", "PaneId", "active_tab_id", "TabId");
    // schema section → subpackage
    static final Map<String, String> SECTIONS = new LinkedHashMap<>(Map.of(
            "request", "params", "success_response", "results",
            "event", "events", "subscription_event", "subevents"));
    // union interface → variant-record suffix
    static final Map<String, String> UNION_SUFFIX = Map.of(
            "ResponseResult", "Result", "EventData", "Event",
            "SubscriptionEventData", "Event", "Subscription", "Sub", "OutputMatch", "Match");

    JsonNode schema;
    Path outDir;
    Properties methodResults = new Properties();
    // $defs we could not model (no enum/const-union/object shape), per section, and every
    // simple name any generated $ref resolved to — cross-checked after generation.
    final Map<String, String> skippedDefs = new LinkedHashMap<>(); // name → section
    final Set<String> referencedDefs = new LinkedHashSet<>();

    public static void main(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException(
                "usage: GenerateHerdrProtocol <schema.json> <outDir> <method-results.properties>");
        var g = new GenerateHerdrProtocol();
        g.schema = new ObjectMapper().readTree(Path.of(args[0]).toFile());
        g.outDir = Path.of(args[1]);
        try (var in = Files.newInputStream(Path.of(args[2]))) { g.methodResults.load(in); }
        g.run();
    }

    void run() throws IOException {
        emit(BASE_PKG, "HerdrProtocol", HEADER + "package " + BASE_PKG + ";\n\n"
                + "public final class HerdrProtocol {\n"
                + "    public static final int PROTOCOL = " + schema.path("protocol").asInt() + ";\n"
                + "    private HerdrProtocol() {}\n}\n");
        for (var e : SECTIONS.entrySet()) emitSection(e.getKey(), e.getValue());
        emitApi();
        checkSkipped();
    }

    /** Fail if generated code references a def we skipped; otherwise just warn about skips. */
    void checkSkipped() {
        List<String> broken = new ArrayList<>();
        for (var e : skippedDefs.entrySet())
            if (referencedDefs.contains(e.getKey()))
                broken.add(e.getKey() + " (skipped in schemas." + e.getValue() + ".$defs)");
        if (!broken.isEmpty())
            throw new IllegalStateException(
                    "generated code $ref-erences defs the generator skipped as unmodelable: " + broken);
        if (!skippedDefs.isEmpty())
            System.err.println("// skipped: " + skippedDefs.keySet());
    }

    // ---- per-section defs ----

    void emitSection(String section, String sub) throws IOException {
        JsonNode defs = schema.path("schemas").path(section).path("$defs");
        String pkg = BASE_PKG + "." + sub;
        for (var it = defs.fields(); it.hasNext(); ) {
            var e = it.next();
            String name = e.getKey();
            JsonNode def = e.getValue();
            String disc = discriminator(def);
            if (def.has("enum")) emit(pkg, name, genEnum(pkg, name, def));
            else if (disc != null) emit(pkg, name, genSealed(pkg, name, def, section, disc));
            else if ("object".equals(def.path("type").asText()) || def.has("properties"))
                emit(pkg, name, genRecordFile(pkg, name, def, section));
            else skippedDefs.put(name, section); // aliases, bare anyOf unions — checked post-generation
        }
    }

    // Discriminator property names a const-union may use (herdr uses "type" everywhere except EventMatch).
    static final String[] DISCRIMINATORS = {"type", "event"};

    /** Returns the discriminator property if def is a oneOf whose every variant carries the same const prop, else null. */
    static String discriminator(JsonNode def) {
        JsonNode oneOf = def.path("oneOf");
        if (!oneOf.isArray() || oneOf.isEmpty()) return null;
        for (String d : DISCRIMINATORS) {
            boolean all = true;
            for (JsonNode v : oneOf) if (!v.path("properties").path(d).has("const")) { all = false; break; }
            if (all) return d;
        }
        return null;
    }

    String genEnum(String pkg, String name, JsonNode def) {
        var sb = new StringBuilder(HEADER).append("package ").append(pkg).append(";\n\n")
                .append("import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;\n")
                .append("import com.fasterxml.jackson.annotation.JsonProperty;\n\n")
                .append("public enum ").append(name).append(" {\n");
        boolean hasUnknown = false;
        for (JsonNode v : def.get("enum")) {
            String raw = v.asText();
            String constant = raw.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "_");
            if (constant.equals("UNKNOWN")) { hasUnknown = true; sb.append("    @JsonEnumDefaultValue\n"); }
            sb.append("    @JsonProperty(\"").append(raw).append("\") ").append(constant).append(",\n");
        }
        if (!hasUnknown) sb.append("    @JsonEnumDefaultValue UNKNOWN,\n");
        sb.append("}\n");
        return sb.toString();
    }

    String genSealed(String pkg, String name, JsonNode def, String section, String disc) {
        String suffix = UNION_SUFFIX.getOrDefault(name, name);
        record Variant(String constName, String recordName, JsonNode node) {}
        List<Variant> variants = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        for (JsonNode v : def.get("oneOf")) {
            String c = v.path("properties").path(disc).path("const").asText();
            String rec = pascal(c) + suffix;
            // Guard against variant-name collisions (e.g. dotted vs underscored consts colliding after pascal).
            while (!usedNames.add(rec)) rec = rec + "_";
            variants.add(new Variant(c, rec, v));
        }
        var sb = new StringBuilder(HEADER).append("package ").append(pkg).append(";\n\n")
                .append(commonImports(pkg))
                .append("import com.fasterxml.jackson.annotation.JsonSubTypes;\n")
                .append("import com.fasterxml.jackson.annotation.JsonTypeInfo;\n\n")
                // As.PROPERTY (not EXISTING_PROPERTY): the discriminator is stripped from variant
                // record components, so Jackson must write it itself on serialization. visible = true
                // is still required so the Unknown fallback's discriminator component is populated
                // on deserialization (empirically: without it, Unknown's discriminator is null).
                .append("@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY,\n")
                .append("        property = \"").append(disc).append("\", visible = true, defaultImpl = ").append(name).append(".Unknown.class)\n")
                .append("@JsonSubTypes({\n");
        for (var v : variants)
            sb.append("    @JsonSubTypes.Type(value = ").append(name).append('.').append(v.recordName())
              .append(".class, name = \"").append(v.constName()).append("\"),\n");
        sb.append("})\npublic sealed interface ").append(name).append(" {\n\n");
        for (var v : variants) {
            sb.append("    @JsonIgnoreProperties(ignoreUnknown = true)\n")
              .append("    @JsonInclude(JsonInclude.Include.NON_NULL)\n")
              .append("    record ").append(v.recordName()).append('(')
              .append(components(v.node(), section, Set.of(disc)))
              .append(") implements ").append(name).append(" {}\n\n");
        }
        sb.append("    @JsonIgnoreProperties(ignoreUnknown = true)\n")
          .append("    record Unknown(@JsonProperty(\"").append(disc).append("\") String ").append(camel(disc))
          .append(") implements ").append(name).append(" {}\n")
          .append("}\n");
        return sb.toString();
    }

    String genRecordFile(String pkg, String name, JsonNode def, String section) {
        return HEADER + "package " + pkg + ";\n\n" + commonImports(pkg)
                + "\n@JsonIgnoreProperties(ignoreUnknown = true)\n"
                + "@JsonInclude(JsonInclude.Include.NON_NULL)\n"
                + "public record " + name + "(" + components(def, section, Set.of()) + ") {}\n";
    }

    String commonImports(String pkg) {
        return "import com.fasterxml.jackson.annotation.JsonIgnoreProperties;\n"
                + "import com.fasterxml.jackson.annotation.JsonInclude;\n"
                + "import com.fasterxml.jackson.annotation.JsonProperty;\n"
                + "import com.fasterxml.jackson.databind.JsonNode;\n"
                + "import dk.xam.jherdr.api.ids.*;\n"
                + "import java.util.List;\n"
                + "import java.util.Map;\n";
    }

    /** Record components "@JsonProperty("a_b") X aB, ..." from an object schema. */
    String components(JsonNode objectDef, String section, Set<String> skip) {
        JsonNode props = objectDef.path("properties");
        Set<String> required = new HashSet<>();
        for (JsonNode r : objectDef.path("required")) required.add(r.asText());
        List<String> parts = new ArrayList<>();
        for (var it = props.fields(); it.hasNext(); ) {
            var e = it.next();
            if (skip.contains(e.getKey())) continue;
            String type = javaType(e.getValue(), e.getKey(), required.contains(e.getKey()));
            parts.add("\n        @JsonProperty(\"" + e.getKey() + "\") " + type + " " + camel(e.getKey()));
        }
        return String.join(",", parts);
    }

    String javaType(JsonNode prop, String propName, boolean required) {
        if (prop.has("$ref")) return refName(prop.get("$ref"));
        // anyOf [X, null] → X (boxed/nullable)
        if (prop.has("anyOf")) {
            List<JsonNode> nonNull = new ArrayList<>();
            for (JsonNode a : prop.get("anyOf"))
                if (!"null".equals(a.path("type").asText())) nonNull.add(a);
            if (nonNull.size() == 1) return javaType(nonNull.get(0), propName, false);
            return "JsonNode";
        }
        JsonNode t = prop.path("type");
        boolean nullable = false;
        String type = null;
        if (t.isArray()) { // e.g. ["string","null"]
            for (JsonNode x : t)
                if ("null".equals(x.asText())) nullable = true;
                else type = x.asText();
        } else type = t.asText(null);
        if (type == null || type.isEmpty()) return "JsonNode";
        boolean box = nullable || !required;
        return switch (type) {
            case "string" -> ID_TYPES.getOrDefault(propName, "String");
            case "integer" -> box ? "Long" : "long";
            case "number" -> box ? "Double" : "double";
            case "boolean" -> box ? "Boolean" : "boolean";
            case "array" -> "List<" + boxOf(javaType(prop.path("items"), propName, true)) + ">";
            case "object" -> prop.has("additionalProperties") && prop.get("additionalProperties").isObject()
                    ? "Map<String, " + boxOf(javaType(prop.get("additionalProperties"), propName, true)) + ">"
                    : "JsonNode";
            default -> "JsonNode";
        };
    }

    static String boxOf(String t) {
        return switch (t) { case "long" -> "Long"; case "double" -> "Double"; case "boolean" -> "Boolean"; default -> t; };
    }

    String refName(JsonNode ref) {
        if (ref == null || !ref.isTextual() || ref.asText().isEmpty())
            throw new IllegalStateException("missing or non-textual $ref: " + ref);
        String s = ref.asText();
        String name = s.substring(s.lastIndexOf('/') + 1);
        referencedDefs.add(name);
        return name;
    }

    // ---- HerdrApi ----

    void emitApi() throws IOException {
        // union of result const → nested record name, for mapping validation
        Map<String, String> resultTypes = new LinkedHashMap<>();
        JsonNode rr = schema.path("schemas").path("success_response").path("$defs").path("ResponseResult");
        for (JsonNode v : rr.path("oneOf")) {
            String c = v.path("properties").path("type").path("const").asText();
            resultTypes.put(c, "ResponseResult." + pascal(c) + "Result");
        }
        for (Object m : methodResults.keySet()) {
            String want = methodResults.getProperty((String) m);
            if (!resultTypes.containsKey(want))
                throw new IllegalStateException("method-results.properties maps " + m + " to unknown result type '" + want + "'");
        }

        record Method(String wire, String namespace, String javaName, String paramsType, String returnType) {}
        Map<String, List<Method>> namespaces = new TreeMap<>();
        Set<String> knownMethods = new HashSet<>();
        for (JsonNode v : schema.path("schemas").path("request").path("oneOf")) {
            String wire = v.path("properties").path("method").path("const").asText();
            knownMethods.add(wire);
            String paramsType = refName(v.path("properties").path("params").path("$ref"));
            String[] segs = wire.split("\\.");
            String ns = segs.length == 1 ? "server" : segs[0];
            String javaName = camel(String.join("_", Arrays.copyOfRange(segs, segs.length == 1 ? 0 : 1, segs.length)).replace('.', '_'));
            String mapped = methodResults.getProperty(wire);
            String ret = mapped == null ? "ResponseResult" : resultTypes.get(mapped);
            namespaces.computeIfAbsent(ns, k -> new ArrayList<>())
                    .add(new Method(wire, ns, javaName, paramsType, ret));
        }
        for (Object m : methodResults.keySet())
            if (!knownMethods.contains((String) m))
                throw new IllegalStateException("method-results.properties lists unknown method '" + m + "'");

        var sb = new StringBuilder(HEADER).append("package ").append(BASE_PKG).append(";\n\n")
                .append("import com.fasterxml.jackson.databind.JsonNode;\n")
                .append("import dk.xam.jherdr.api.params.*;\n")
                .append("import dk.xam.jherdr.api.results.ResponseResult;\n")
                .append("import dk.xam.jherdr.protocol.HerdrProtocolException;\n")
                .append("import dk.xam.jherdr.protocol.JherdrJson;\n\n")
                .append("public final class HerdrApi {\n")
                .append("    private final ApiChannel channel;\n\n")
                .append("    public HerdrApi(ApiChannel channel) { this.channel = channel; }\n\n")
                .append("    public JsonNode raw(String method, Object params) {\n")
                .append("        return channel.call(method, params == null ? null : JherdrJson.MAPPER.valueToTree(params));\n")
                .append("    }\n\n")
                .append("    private <T extends ResponseResult> T call(String method, Object params, Class<T> expected) {\n")
                .append("        ResponseResult r = callAny(method, params);\n")
                .append("        if (!expected.isInstance(r)) throw new HerdrProtocolException(\n")
                .append("                method + \": expected \" + expected.getSimpleName() + \", got \" + r.getClass().getSimpleName());\n")
                .append("        return expected.cast(r);\n")
                .append("    }\n\n")
                .append("    private ResponseResult callAny(String method, Object params) {\n")
                .append("        JsonNode node = raw(method, params);\n")
                .append("        try { return JherdrJson.MAPPER.treeToValue(node, ResponseResult.class); }\n")
                .append("        catch (com.fasterxml.jackson.core.JacksonException e) {\n")
                .append("            throw new HerdrProtocolException(method + \": cannot decode result\", e);\n")
                .append("        }\n    }\n\n");
        for (var e : namespaces.entrySet()) {
            String cls = pascal(e.getKey());
            sb.append("    private final ").append(cls).append(' ').append(e.getKey())
              .append(" = new ").append(cls).append("();\n")
              .append("    public ").append(cls).append(' ').append(e.getKey()).append("() { return ").append(e.getKey()).append("; }\n\n")
              .append("    public final class ").append(cls).append(" {\n");
            for (var m : e.getValue()) {
                boolean typed = !m.returnType().equals("ResponseResult");
                String ret = m.returnType();
                sb.append("        public ").append(ret).append(' ').append(m.javaName())
                  .append('(').append(m.paramsType()).append(" params) {\n")
                  .append(typed
                          ? "            return call(\"" + m.wire() + "\", params, " + ret + ".class);\n"
                          : "            return callAny(\"" + m.wire() + "\", params);\n")
                  .append("        }\n");
            }
            sb.append("    }\n\n");
        }
        sb.append("}\n");
        emit(BASE_PKG, "HerdrApi", sb.toString());
    }

    // ---- helpers ----

    void emit(String pkg, String cls, String content) throws IOException {
        Path dir = outDir.resolve(pkg.replace('.', '/'));
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(cls + ".java"), content);
    }

    static String pascal(String s) {
        var sb = new StringBuilder();
        for (String part : s.split("[._]"))
            if (!part.isEmpty())
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        return sb.toString();
    }

    static String camel(String s) {
        String p = pascal(s);
        return Character.toLowerCase(p.charAt(0)) + p.substring(1);
    }
}
