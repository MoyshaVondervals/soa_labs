import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.swagger.v3.core.util.Yaml;
import io.swagger.v3.jaxrs2.Reader;
import io.swagger.v3.oas.integration.SwaggerConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import jakarta.ws.rs.core.Application;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public class OpenApiCheck {
  private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
  private static final Map<Path, JsonNode> documents = new HashMap<>();

  public static void main(String[] args) throws Exception {
    String applicationClass = args[0];
    Path specFile = Path.of(args[1]).toAbsolutePath().normalize();
    Path outputFile = Path.of(args[2]);

    Application application =
        (Application) Class.forName(applicationClass).getDeclaredConstructor().newInstance();
    Set<Class<?>> classes = new HashSet<>(application.getClasses());
    classes.add(application.getClass());
    Reader reader = new Reader(new SwaggerConfiguration().sortOutput(true));
    reader.setApplication(application);
    OpenAPI generated = reader.read(classes);
    Files.createDirectories(outputFile.toAbsolutePath().getParent());
    Files.writeString(outputFile, Yaml.pretty(generated));

    JsonNode expected = normalize(resolve(load(specFile), specFile, 0));
    Path generatedFile = outputFile.toAbsolutePath().normalize();
    JsonNode actual = normalize(resolve(load(generatedFile), generatedFile, 0));

    List<String> differences = new ArrayList<>();
    compare("", expected, actual, differences);
    System.out.println("Spec from code: " + outputFile);
    if (differences.isEmpty()) {
      System.out.println("OK: " + specFile.getFileName() + " matches the spec generated from code");
      return;
    }
    System.out.println(differences.size() + " difference(s) with " + specFile.getFileName() + ":");
    differences.forEach(d -> System.out.println("  " + d));
    System.exit(1);
  }

  private static JsonNode load(Path file) throws Exception {
    JsonNode document = documents.get(file);
    if (document == null) {
      document = YAML.readTree(file.toFile());
      documents.put(file, document);
    }
    return document;
  }

  private static JsonNode resolve(JsonNode node, Path file, int depth) throws Exception {
    if (depth > 64) throw new IllegalStateException("Reference cycle in " + file);
    if (node.isObject() && node.has("$ref")) {
      String ref = node.get("$ref").asText();
      int hash = ref.indexOf('#');
      Path target = hash == 0 ? file : file.resolveSibling(ref.substring(0, hash)).normalize();
      JsonNode resolved = load(target).at(ref.substring(hash + 1));
      if (resolved.isMissingNode()) throw new IllegalStateException("Unresolved $ref " + ref);
      return resolve(resolved, target, depth + 1);
    }
    if (node.isObject()) {
      ObjectNode copy = JsonNodeFactory.instance.objectNode();
      for (Map.Entry<String, JsonNode> field : node.properties())
        copy.set(field.getKey(), resolve(field.getValue(), file, depth));
      return copy;
    }
    if (node.isArray()) {
      ArrayNode copy = JsonNodeFactory.instance.arrayNode();
      for (JsonNode item : node) copy.add(resolve(item, file, depth));
      return copy;
    }
    return node;
  }

  private static final Set<String> METHODS =
      Set.of("get", "put", "post", "delete", "options", "head", "patch", "trace");

  private static JsonNode normalize(JsonNode root) {
    ObjectNode document = (ObjectNode) root.deepCopy();
    document.remove("openapi");
    document.remove("components");
    JsonNode security = document.get("security");
    if (security != null && security.isEmpty()) document.remove("security");
    for (JsonNode pathItem : document.path("paths")) {
      JsonNode shared = ((ObjectNode) pathItem).remove("parameters");
      for (Map.Entry<String, JsonNode> entry : pathItem.properties()) {
        if (!METHODS.contains(entry.getKey())) continue;
        ObjectNode operation = (ObjectNode) entry.getValue();
        operation.set("parameters", parameters(shared, operation.get("parameters")));
        if (operation.get("parameters").isEmpty()) operation.remove("parameters");
      }
    }
    for (JsonNode pathItem : document.path("paths"))
      for (JsonNode operation : pathItem)
        for (JsonNode response : operation.path("responses"))
          for (JsonNode header : response.path("headers")) {
            removeIf((ObjectNode) header, "style", JsonNodeFactory.instance.textNode("simple"));
            removeIf((ObjectNode) header, "explode", JsonNodeFactory.instance.booleanNode(false));
            removeIf((ObjectNode) header, "required", JsonNodeFactory.instance.booleanNode(false));
            removeIf((ObjectNode) header, "deprecated", JsonNodeFactory.instance.booleanNode(false));
          }
    sortRequired(document);
    canonicalizeSchemas(document);
    return document;
  }

  private static ArrayNode parameters(JsonNode shared, JsonNode own) {
    Map<String, JsonNode> byKey = new TreeMap<>();
    for (JsonNode list : new JsonNode[] {shared, own})
      if (list != null)
        for (JsonNode parameter : list)
          byKey.put(parameter.path("in").asText() + ":" + parameter.path("name").asText(), withoutDefaults(parameter));
    ArrayNode result = JsonNodeFactory.instance.arrayNode();
    byKey.values().forEach(result::add);
    return result;
  }

  private static JsonNode withoutDefaults(JsonNode source) {
    ObjectNode parameter = source.deepCopy();
    String in = parameter.path("in").asText();
    String defaultStyle = in.equals("query") || in.equals("cookie") ? "form" : "simple";
    removeIf(parameter, "required", JsonNodeFactory.instance.booleanNode(false));
    removeIf(parameter, "deprecated", JsonNodeFactory.instance.booleanNode(false));
    removeIf(parameter, "allowEmptyValue", JsonNodeFactory.instance.booleanNode(false));
    removeIf(parameter, "allowReserved", JsonNodeFactory.instance.booleanNode(false));
    removeIf(parameter, "style", JsonNodeFactory.instance.textNode(defaultStyle));
    String style = parameter.path("style").asText(defaultStyle);
    removeIf(parameter, "explode", JsonNodeFactory.instance.booleanNode(style.equals("form")));
    return parameter;
  }

  private static void removeIf(ObjectNode node, String field, JsonNode defaultValue) {
    if (defaultValue.equals(node.get(field))) node.remove(field);
  }

  private static void canonicalizeSchemas(JsonNode node) {
    if (node.isObject()) {
      JsonNode values = node.get("enum");
      if (node.path("nullable").asBoolean(false) && values != null && values.isArray()) {
        boolean hasNull = false;
        for (JsonNode value : values) hasNull |= value.isNull();
        if (!hasNull) ((ArrayNode) values).addNull();
      }
    }
    node.forEach(OpenApiCheck::canonicalizeSchemas);
  }

  private static void sortRequired(JsonNode node) {
    if (node.isObject()) {
      JsonNode required = node.get("required");
      if (required != null && required.isArray()) {
        List<String> names = new ArrayList<>();
        required.forEach(name -> names.add(name.asText()));
        names.sort(null);
        ArrayNode sorted = JsonNodeFactory.instance.arrayNode();
        names.forEach(sorted::add);
        ((ObjectNode) node).set("required", sorted);
      }
    }
    node.forEach(OpenApiCheck::sortRequired);
  }

  private static void compare(String path, JsonNode expected, JsonNode actual, List<String> out) {
    if (expected == null || expected.isNull()) {
      if (actual != null && !actual.isNull()) out.add("extra    " + path + " = " + actual);
      return;
    }
    if (actual == null || actual.isNull()) {
      out.add("missing  " + path + " = " + expected);
      return;
    }
    if (expected.isObject() && actual.isObject()) {
      Set<String> keys = new TreeSet<>();
      expected.fieldNames().forEachRemaining(keys::add);
      actual.fieldNames().forEachRemaining(keys::add);
      for (String key : keys)
        compare(path + "/" + key.replace("~", "~0").replace("/", "~1"), expected.get(key), actual.get(key), out);
      return;
    }
    if (expected.isArray() && actual.isArray() && expected.size() == actual.size()) {
      for (int i = 0; i < expected.size(); i++)
        compare(path + "/" + i, expected.get(i), actual.get(i), out);
      return;
    }
    if (expected.isNumber() && actual.isNumber()
        ? expected.decimalValue().compareTo(actual.decimalValue()) != 0
        : !expected.equals(actual))
      out.add("changed  " + path + ": expected " + expected + ", actual " + actual);
  }
}
