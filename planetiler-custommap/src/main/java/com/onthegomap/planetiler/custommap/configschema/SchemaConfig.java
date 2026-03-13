package com.onthegomap.planetiler.custommap.configschema;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.onthegomap.planetiler.util.YAML;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An object representation of a vector tile server schema. This object is mapped to a schema YML file using SnakeYAML.
 */
public record SchemaConfig(
  @JsonProperty("schema_name") String schemaName,
  @JsonProperty("schema_description") String schemaDescription,
  String attribution,
  @JsonProperty("version") String version,
  @JsonProperty("is_overlay") Boolean isOverlay,
  Map<String, DataSource> sources,
  Object definitions,
  @JsonProperty("tag_mappings") Map<String, Object> inputMappings,
  Collection<FeatureLayer> layers,
  Object examples,
  Map<String, Object> args
) {

  private static final String DEFAULT_ATTRIBUTION = """
    <a href="https://www.openstreetmap.org/copyright" target="_blank">&copy; OpenStreetMap contributors</a>
    """.trim();

  @Override
  public String attribution() {
    return attribution == null ? DEFAULT_ATTRIBUTION : attribution;
  }

  @Override
  public Map<String, Object> args() {
    return args == null ? Map.of() : args;
  }

  @Override
  public Boolean isOverlay() {
    return isOverlay == null ? false : isOverlay;
  }

  public static SchemaConfig load(Path path) {
    return YAML.load(path, SchemaConfig.class);
  }

  public static SchemaConfig load(String string) {
    return YAML.load(string, SchemaConfig.class);
  }

  /**
   * Merges multiple schema configs into one. Sources from later configs override earlier ones (same key);
   * layers are concatenated in order. Metadata (name, attribution, etc.) is taken from the first config.
   */
  public static SchemaConfig merge(List<SchemaConfig> configs) {
    if (configs == null || configs.isEmpty()) {
      throw new IllegalArgumentException("At least one schema config required");
    }
    if (configs.size() == 1) {
      return configs.getFirst();
    }
    SchemaConfig first = configs.getFirst();
    Map<String, DataSource> sources = new LinkedHashMap<>(first.sources() != null ? first.sources() : Map.of());
    List<FeatureLayer> layers = new ArrayList<>(first.layers() != null ? first.layers() : List.of());
    Map<String, Object> args = new LinkedHashMap<>(first.args());
    Object definitions = first.definitions();
    Map<String, Object> inputMappings = new LinkedHashMap<>(first.inputMappings() != null ? first.inputMappings() : Map.of());

    for (int i = 1; i < configs.size(); i++) {
      SchemaConfig c = configs.get(i);
      if (c.sources() != null) {
        sources.putAll(c.sources());
      }
      if (c.layers() != null) {
        layers.addAll(c.layers());
      }
      if (c.args() != null) {
        args.putAll(c.args());
      }
      if (c.inputMappings() != null) {
        inputMappings.putAll(c.inputMappings());
      }
      if (c.definitions() != null) {
        definitions = c.definitions();
      }
    }

    return new SchemaConfig(
      first.schemaName(),
      first.schemaDescription(),
      first.attribution(),
      first.version(),
      first.isOverlay(),
      sources,
      definitions,
      inputMappings,
      layers,
      first.examples(),
      args
    );
  }
}
