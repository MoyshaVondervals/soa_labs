package lab.codegen;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableMap;
import com.samskivert.mustache.Mustache;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.openapitools.codegen.CodegenOperation;
import org.openapitools.codegen.CodegenParameter;
import org.openapitools.codegen.CodegenProperty;
import org.openapitools.codegen.CodegenResponse;
import org.openapitools.codegen.SupportingFile;
import org.openapitools.codegen.languages.JavaJAXRSSpecServerCodegen;
import org.openapitools.codegen.model.ModelMap;
import org.openapitools.codegen.model.OperationsMap;

public class LabJaxrsCodegen extends JavaJAXRSSpecServerCodegen {
  public static final String EXAMPLE_JSON = "x-example-json";
  public static final String EXAMPLE_TEXT = "x-example-text";
  public static final String FULL_PATH = "x-full-path";
  public static final String SCHEMA_TYPE = "x-schema-type";
  public static final String HAS_CONTENT = "x-has-content";

  public LabJaxrsCodegen() {
    typeMapping.put("BigInteger", "BigInteger");
    importMapping.put("BigInteger", "java.math.BigInteger");
  }

  @Override
  public String getName() {
    return "lab-jaxrs";
  }

  @Override
  public void processOpts() {
    super.processOpts();
    supportingFiles.clear();
    String folder = (sourceFolder + File.separator + apiPackage).replace('.', File.separatorChar);
    supportingFiles.add(
        new SupportingFile("openApiDefinition.mustache", folder, "OpenApiDefinition.java"));
  }

  @Override
  protected ImmutableMap.Builder<String, Mustache.Lambda> addMustacheLambdas() {
    return super.addMustacheLambdas()
        .put("javaString", (fragment, writer) -> writer.write(javaString(fragment.execute())));
  }

  @Override
  public void preprocessOpenAPI(OpenAPI openAPI) {
    super.preprocessOpenAPI(openAPI);
    additionalProperties.put("specInfo", openAPI.getInfo());
    additionalProperties.put("specServers", openAPI.getServers());
    additionalProperties.put("specTags", openAPI.getTags());
  }

  @Override
  public OperationsMap postProcessOperationsWithModels(OperationsMap objs, List<ModelMap> allModels) {
    for (CodegenOperation operation : objs.getOperations().getOperation())
      operation.vendorExtensions.put(FULL_PATH, operation.path);
    return super.postProcessOperationsWithModels(objs, allModels);
  }

  @Override
  public String getSchemaType(Schema schema) {
    if ("integer".equals(schema.getType()) && schema.getFormat() == null) return "BigInteger";
    return super.getSchemaType(schema);
  }

  @Override
  public String toEnumValue(String value, String datatype) {
    if ("BigInteger".equals(datatype)) return "BigInteger.valueOf(" + value + ")";
    return super.toEnumValue(value, datatype);
  }

  @Override
  public CodegenParameter fromParameter(Parameter parameter, Set<String> imports) {
    CodegenParameter result = super.fromParameter(parameter, imports);
    result.unescapedDescription = parameter.getDescription();
    Object example = parameter.getExample();
    if (example == null && parameter.getContent() != null)
      example = jsonExample(parameter.getContent());
    putExample(result.vendorExtensions, example);
    Schema<?> schema = parameter.getSchema();
    if (schema != null && schema.get$ref() == null && schema.getType() != null)
      result.vendorExtensions.put(SCHEMA_TYPE, schema.getType());
    return result;
  }

  @Override
  public CodegenProperty fromProperty(
      String name, Schema schema, boolean required, boolean schemaIsFromAdditionalProperties) {
    CodegenProperty result =
        super.fromProperty(name, schema, required, schemaIsFromAdditionalProperties);
    if (schema != null) putExample(result.vendorExtensions, schema.getExample());
    return result;
  }

  @Override
  public CodegenResponse fromResponse(String responseCode, ApiResponse response) {
    CodegenResponse result = super.fromResponse(responseCode, response);
    if (response.getContent() != null && !response.getContent().isEmpty())
      result.vendorExtensions.put(HAS_CONTENT, true);
    putExample(
        result.vendorExtensions,
        response.getContent() == null ? null : jsonExample(response.getContent()));
    if (response.getHeaders() == null) return result;
    for (CodegenProperty header : result.headers) {
      Header source = response.getHeaders().get(header.baseName);
      if (source == null) continue;
      header.description = source.getDescription();
      header.unescapedDescription = source.getDescription();
      putExample(header.vendorExtensions, source.getExample());
    }
    return result;
  }

  private static void putExample(Map<String, Object> extensions, Object example) {
    if (example == null) return;
    JsonNode node = Json.mapper().valueToTree(example);
    extensions.put(EXAMPLE_JSON, node.toString());
    extensions.put(EXAMPLE_TEXT, node.isTextual() ? node.asText() : node.toString());
  }

  private static Object jsonExample(Content content) {
    MediaType mediaType = content.get("application/json");
    return mediaType == null ? null : mediaType.getExample();
  }

  private static String javaString(String text) {
    StringBuilder out = new StringBuilder("\"");
    for (char c : text.toCharArray()) {
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> out.append(c);
      }
    }
    return out.append('"').toString();
  }

  private static String json(Object value) {
    try {
      return Json.mapper().writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Cannot serialize example " + value, e);
    }
  }
}
