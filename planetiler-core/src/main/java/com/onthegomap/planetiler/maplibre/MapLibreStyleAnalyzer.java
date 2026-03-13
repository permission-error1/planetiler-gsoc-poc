package com.onthegomap.planetiler.maplibre;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Analyzes a MapLibre GL JS style JSON and produces a {@link PruneSpec}: which source layers and which
 * properties per layer are actually used by the style.
 * <p>
 * This is the "Layer 3" POC: MapLibre style JSON in → configuration for the exclude API (PruneSpec) out.
 * The result can later drive a programmatic API (Layer 1) to drop unused features and attributes when
 * building tiles.
 */
public final class MapLibreStyleAnalyzer {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final Set<String> EXPRESSION_DATA_OPERATORS = Set.of("get", "has", "properties");

  private MapLibreStyleAnalyzer() {}

  /**
   * Parses a MapLibre style from the given path and returns a PruneSpec of used layers and properties.
   *
   * @param stylePath path to the style JSON file
   * @return PruneSpec describing which layers and properties are referenced
   * @throws IOException if the file cannot be read or parsed
   */
  public static PruneSpec analyze(Path stylePath) throws IOException {
    try (var in = Files.newInputStream(stylePath)) {
      return analyze(in);
    }
  }

  /**
   * Parses a MapLibre style from the given input stream and returns a PruneSpec of used layers and properties.
   *
   * @param styleInputStream input stream of the style JSON (will not be closed by this method)
   * @return PruneSpec describing which layers and properties are referenced
   * @throws IOException if the stream cannot be parsed
   */
  public static PruneSpec analyze(InputStream styleInputStream) throws IOException {
    JsonNode root = MAPPER.readTree(styleInputStream);
    if (root == null || !root.isObject()) {
      return PruneSpec.empty();
    }
    JsonNode layers = root.get("layers");
    if (layers == null || !layers.isArray()) {
      return PruneSpec.empty();
    }

    Set<String> layerNames = new HashSet<>();
    Map<String, Set<String>> propertiesByLayer = new HashMap<>();

    for (JsonNode layerNode : layers) {
      if (!layerNode.isObject()) {
        continue;
      }
      String sourceLayer = getText(layerNode.get("source-layer"));
      if (sourceLayer == null || sourceLayer.isEmpty()) {
        continue;
      }
      layerNames.add(sourceLayer);

      Set<String> properties = propertiesByLayer.computeIfAbsent(sourceLayer, k -> new HashSet<>());

      collectPropertiesFromNode(layerNode.get("paint"), properties);
      collectPropertiesFromNode(layerNode.get("layout"), properties);
      collectPropertiesFromNode(layerNode.get("filter"), properties);
    }

    return new PruneSpec(layerNames, propertiesByLayer);
  }

  /**
   * Parses a MapLibre style from a JSON string (useful for tests).
   *
   * @param styleJson the style JSON string
   * @return PruneSpec describing which layers and properties are referenced
   * @throws IOException if the string cannot be parsed
   */
  public static PruneSpec analyze(String styleJson) throws IOException {
    JsonNode root = MAPPER.readTree(styleJson);
    if (root == null || !root.isObject()) {
      return PruneSpec.empty();
    }
    JsonNode layers = root.get("layers");
    if (layers == null || !layers.isArray()) {
      return PruneSpec.empty();
    }

    Set<String> layerNames = new HashSet<>();
    Map<String, Set<String>> propertiesByLayer = new HashMap<>();

    for (JsonNode layerNode : layers) {
      if (!layerNode.isObject()) {
        continue;
      }
      String sourceLayer = getText(layerNode.get("source-layer"));
      if (sourceLayer == null || sourceLayer.isEmpty()) {
        continue;
      }
      layerNames.add(sourceLayer);

      Set<String> properties = propertiesByLayer.computeIfAbsent(sourceLayer, k -> new HashSet<>());

      collectPropertiesFromNode(layerNode.get("paint"), properties);
      collectPropertiesFromNode(layerNode.get("layout"), properties);
      collectPropertiesFromNode(layerNode.get("filter"), properties);
    }

    return new PruneSpec(layerNames, propertiesByLayer);
  }

  private static String getText(JsonNode node) {
    if (node == null || !node.isTextual()) {
      return null;
    }
    return node.asText();
  }

  /**
   * Recursively walks a JSON value (paint, layout, or filter) and collects property names from expression
   * operators like "get" and "has". MapLibre expressions are JSON arrays, e.g. ["get", "name"] or
   * ["has", "population"].
   */
  private static void collectPropertiesFromNode(JsonNode node, Set<String> out) {
    if (node == null) {
      return;
    }
    if (node.isArray()) {
      Iterator<JsonNode> it = node.iterator();
      if (!it.hasNext()) {
        return;
      }
      JsonNode first = it.next();
      String op = getText(first);
      if (op != null && EXPRESSION_DATA_OPERATORS.contains(op)) {
        if (it.hasNext()) {
          JsonNode second = it.next();
          String prop = getText(second);
          if (prop != null && !prop.isEmpty()) {
            out.add(prop);
          }
        }
      }
      for (JsonNode child : node) {
        collectPropertiesFromNode(child, out);
      }
      return;
    }
    if (node.isObject()) {
      for (JsonNode value : node) {
        collectPropertiesFromNode(value, out);
      }
    }
  }
}
