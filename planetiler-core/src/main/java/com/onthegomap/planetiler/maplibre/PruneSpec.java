package com.onthegomap.planetiler.maplibre;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.onthegomap.planetiler.util.YAML;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Specifies which vector tile layers and their attributes should be kept when pruning tiles to match a MapLibre style.
 * <p>
 * This is the output of the MapLibre style analyzer (Layer 3) and the kind of configuration that a programmatic
 * exclude API (Layer 1) would consume. Used as a POC for "Customizable Planetiler Profiles and MapLibre Style
 * Optimization."
 *
 * @param layerNames       Set of source-layer names to keep. Layers not in this set should be excluded from output.
 * @param propertiesByLayer For each kept layer, the set of property keys to keep. If a layer is in layerNames but
 *                          not in this map, or its set is empty, all properties for that layer are kept.
 */
public record PruneSpec(Set<String> layerNames, Map<String, Set<String>> propertiesByLayer) {

  private static final PruneSpec EMPTY = new PruneSpec(Set.of(), Map.of());

  /**
   * Creates a PruneSpec. Defensive copies are made so the spec is immutable.
   */
  public PruneSpec {
    layerNames = layerNames == null ? Set.of() : Set.copyOf(layerNames);
    if (propertiesByLayer == null || propertiesByLayer.isEmpty()) {
      propertiesByLayer = Map.of();
    } else {
      propertiesByLayer = propertiesByLayer.entrySet().stream()
        .collect(java.util.stream.Collectors.toUnmodifiableMap(
          Map.Entry::getKey,
          e -> e.getValue() == null ? Set.of() : Set.copyOf(e.getValue())
        ));
    }
  }

  /**
   * Returns a spec that keeps no layers (empty prune spec).
   */
  public static PruneSpec empty() {
    return EMPTY;
  }

  /**
   * Returns true if the given source-layer name should be kept.
   */
  public boolean keepLayer(String layerName) {
    return layerNames.contains(layerName);
  }

  /**
   * Returns the set of property keys to keep for the given layer, or empty set meaning "keep all properties."
   */
  public Set<String> propertiesToKeep(String layerName) {
    Set<String> props = propertiesByLayer.get(layerName);
    return props == null ? Set.of() : props;
  }

  /**
   * Returns true if the given property on the given layer should be kept. If the layer has no property filter
   * (empty set), all properties are kept.
   */
  public boolean keepProperty(String layerName, String propertyKey) {
    Set<String> props = propertiesByLayer.get(layerName);
    if (props == null || props.isEmpty()) {
      return true;
    }
    return props.contains(propertyKey);
  }

  // --- JSON serialization (for Layer 2: config file input/output) ---

  private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

  /**
   * JSON shape for reading/writing a prune spec. Fields are "layers" (array of layer names) and
   * "propertiesByLayer" (object: layer name → array of property keys). Omit a layer from
   * propertiesByLayer or use an empty array to mean "keep all properties" for that layer.
   */
  private record PruneSpecJson(
    @JsonProperty("layers") List<String> layers,
    @JsonProperty("propertiesByLayer") Map<String, List<String>> propertiesByLayer
  ) {}

  /**
   * Reads a PruneSpec from a JSON file. Format: {@code {"layers": ["a","b"], "propertiesByLayer": {"a": ["x","y"]}}}.
   *
   * @param path path to the JSON file
   * @return parsed PruneSpec
   * @throws IOException if the file cannot be read or parsed
   */
  public static PruneSpec fromJson(Path path) throws IOException {
    return fromJson(Files.readString(path));
  }

  /**
   * Reads a PruneSpec from a YAML file. Same structure as JSON: {@code layers: [a, b]} and
   * {@code propertiesByLayer: { a: [x, y] }} (or {@code properties_by_layer}).
   *
   * @param path path to the YAML file
   * @return parsed PruneSpec
   * @throws IOException if the file cannot be read or parsed
   */
  @SuppressWarnings("unchecked")
  public static PruneSpec fromYaml(Path path) throws IOException {
    Map<String, Object> map = YAML.load(path, Map.class);
    if (map == null) {
      return empty();
    }
    List<String> layers = toList(map.get("layers"));
    Object propsObj = map.get("propertiesByLayer");
    if (propsObj == null) {
      propsObj = map.get("properties_by_layer");
    }
    Map<String, Set<String>> propertiesByLayer = new LinkedHashMap<>();
    if (propsObj instanceof Map<?, ?> propsMap) {
      for (Map.Entry<?, ?> e : propsMap.entrySet()) {
        if (e.getKey() instanceof String layer) {
          propertiesByLayer.put(layer, Set.copyOf(toList(e.getValue())));
        }
      }
    }
    return new PruneSpec(Set.copyOf(layers), Map.copyOf(propertiesByLayer));
  }

  private static List<String> toList(Object o) {
    if (o == null) {
      return List.of();
    }
    if (o instanceof List<?> list) {
      return list.stream()
        .filter(e -> e != null)
        .map(String::valueOf)
        .toList();
    }
    return List.of();
  }

  /**
   * Reads a PruneSpec from a JSON string.
   *
   * @param json JSON string (e.g. from a file or API)
   * @return parsed PruneSpec
   * @throws IOException if the string cannot be parsed
   */
  public static PruneSpec fromJson(String json) throws IOException {
    PruneSpecJson dto = JSON_MAPPER.readValue(json, PruneSpecJson.class);
    List<String> layers = dto.layers() != null ? dto.layers() : List.of();
    Map<String, List<String>> propsMap = dto.propertiesByLayer() != null ? dto.propertiesByLayer() : Map.of();
    Map<String, Set<String>> propertiesByLayer = propsMap.entrySet().stream()
      .collect(Collectors.toUnmodifiableMap(
        Map.Entry::getKey,
        e -> e.getValue() != null ? Set.copyOf(e.getValue()) : Set.of()
      ));
    return new PruneSpec(Set.copyOf(layers), propertiesByLayer);
  }

  /**
   * Writes this PruneSpec to a JSON file. Format: {@code {"layers": ["a","b"], "propertiesByLayer": {"a": ["x","y"]}}}.
   *
   * @param path path to write to (overwritten if exists)
   * @throws IOException if the file cannot be written
   */
  public void writeJson(Path path) throws IOException {
    JSON_MAPPER.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), toJsonMap());
  }

  /**
   * Returns this PruneSpec as a JSON string (compact, no pretty-print).
   */
  public String toJsonString() throws JsonProcessingException {
    return JSON_MAPPER.writeValueAsString(toJsonMap());
  }

  private Map<String, Object> toJsonMap() {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("layers", new ArrayList<>(layerNames.stream().sorted().toList()));
    Map<String, List<String>> props = new LinkedHashMap<>();
    for (String layer : layerNames.stream().sorted().toList()) {
      Set<String> p = propertiesByLayer.get(layer);
      if (p != null && !p.isEmpty()) {
        props.put(layer, new ArrayList<>(p.stream().sorted().toList()));
      }
    }
    map.put("propertiesByLayer", props);
    return map;
  }
}
