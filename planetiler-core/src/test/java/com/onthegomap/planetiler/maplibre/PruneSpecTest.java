package com.onthegomap.planetiler.maplibre;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PruneSpecTest {

  @Test
  void emptySpecKeepsNoLayers() {
    PruneSpec spec = PruneSpec.empty();
    assertTrue(spec.layerNames().isEmpty());
    assertTrue(spec.propertiesByLayer().isEmpty());
    assertFalse(spec.keepLayer("water"));
    assertTrue(spec.propertiesToKeep("water").isEmpty());
  }

  @Test
  void keepLayerReturnsTrueOnlyForIncludedLayers() {
    PruneSpec spec = new PruneSpec(Set.of("water", "roads"), Map.of());
    assertTrue(spec.keepLayer("water"));
    assertTrue(spec.keepLayer("roads"));
    assertFalse(spec.keepLayer("buildings"));
    assertFalse(spec.keepLayer(""));
  }

  @Test
  void propertiesToKeepReturnsEmptyWhenNoFilter() {
    PruneSpec spec = new PruneSpec(Set.of("water"), Map.of());
    assertTrue(spec.propertiesToKeep("water").isEmpty());
  }

  @Test
  void propertiesToKeepReturnsSpecifiedProperties() {
    PruneSpec spec = new PruneSpec(
      Set.of("poi"),
      Map.of("poi", Set.of("name", "class"))
    );
    assertEquals(Set.of("name", "class"), spec.propertiesToKeep("poi"));
    assertTrue(spec.propertiesToKeep("water").isEmpty());
  }

  @Test
  void keepPropertyWhenLayerHasNoFilterKeepsAll() {
    PruneSpec spec = new PruneSpec(Set.of("water"), Map.of());
    assertTrue(spec.keepProperty("water", "name"));
    assertTrue(spec.keepProperty("water", "any"));
  }

  @Test
  void keepPropertyWhenLayerHasFilterChecksSet() {
    PruneSpec spec = new PruneSpec(
      Set.of("poi"),
      Map.of("poi", Set.of("name", "class"))
    );
    assertTrue(spec.keepProperty("poi", "name"));
    assertTrue(spec.keepProperty("poi", "class"));
    assertFalse(spec.keepProperty("poi", "population"));
    assertFalse(spec.keepProperty("poi", ""));
  }

  @Test
  void specIsImmutableCopiesInput() {
    Set<String> layers = new java.util.HashSet<>(Set.of("water"));
    Map<String, Set<String>> props = new java.util.HashMap<>(Map.of("water", new java.util.HashSet<>(Set.of("name"))));
    PruneSpec spec = new PruneSpec(layers, props);
    layers.add("roads");
    props.put("roads", Set.of("type"));
    assertFalse(spec.keepLayer("roads"));
    assertEquals(Set.of("water"), spec.layerNames());
    assertEquals(Set.of("name"), spec.propertiesToKeep("water"));
  }

  @Test
  void nullLayerNamesTreatedAsEmpty() {
    PruneSpec spec = new PruneSpec(null, Map.of());
    assertTrue(spec.layerNames().isEmpty());
    assertFalse(spec.keepLayer("anything"));
  }

  @Test
  void nullPropertiesByLayerTreatedAsEmpty() {
    PruneSpec spec = new PruneSpec(Set.of("water"), null);
    assertTrue(spec.propertiesByLayer().isEmpty());
    assertTrue(spec.keepProperty("water", "any"));
  }

  @Test
  void roundTripJsonPreservesSpec() throws IOException {
    PruneSpec original = new PruneSpec(
      Set.of("water", "place"),
      Map.of("place", Set.of("name", "class"))
    );
    String json = original.toJsonString();
    PruneSpec roundTripped = PruneSpec.fromJson(json);
    assertEquals(original.layerNames(), roundTripped.layerNames());
    assertEquals(original.propertiesByLayer(), roundTripped.propertiesByLayer());
    assertTrue(roundTripped.keepLayer("water"));
    assertTrue(roundTripped.keepLayer("place"));
    assertEquals(Set.of("name", "class"), roundTripped.propertiesToKeep("place"));
    assertTrue(roundTripped.propertiesToKeep("water").isEmpty());
  }

  @Test
  void fromJsonWithEmptyObjectGivesEmptySpec() throws IOException {
    PruneSpec spec = PruneSpec.fromJson("{}");
    assertTrue(spec.layerNames().isEmpty());
    assertTrue(spec.propertiesByLayer().isEmpty());
  }

  @Test
  void fromJsonWithLayersOnly() throws IOException {
    PruneSpec spec = PruneSpec.fromJson("{\"layers\": [\"water\", \"roads\"]}");
    assertEquals(Set.of("water", "roads"), spec.layerNames());
    assertTrue(spec.propertiesToKeep("water").isEmpty());
  }

  @Test
  void writeJsonThenFromJsonRoundTrip(@TempDir Path dir) throws IOException {
    PruneSpec original = new PruneSpec(
      Set.of("poi"),
      Map.of("poi", Set.of("name", "class"))
    );
    Path file = dir.resolve("spec.json");
    original.writeJson(file);
    PruneSpec loaded = PruneSpec.fromJson(file);
    assertEquals(original.layerNames(), loaded.layerNames());
    assertEquals(original.propertiesByLayer(), loaded.propertiesByLayer());
  }

  @Test
  void fromYamlParsesLayersAndPropertiesByLayer(@TempDir Path dir) throws IOException {
    Path yaml = dir.resolve("spec.yaml");
    Files.writeString(yaml, """
      layers:
        - water
        - place
      propertiesByLayer:
        place:
          - name
          - class
      """);
    PruneSpec spec = PruneSpec.fromYaml(yaml);
    assertEquals(Set.of("water", "place"), spec.layerNames());
    assertTrue(spec.propertiesToKeep("water").isEmpty());
    assertEquals(Set.of("name", "class"), spec.propertiesToKeep("place"));
  }

  @Test
  void fromYamlAcceptsPropertiesUnderScore(@TempDir Path dir) throws IOException {
    Path yaml = dir.resolve("spec.yaml");
    Files.writeString(yaml, """
      layers: [roads]
      properties_by_layer:
        roads: [name, type]
      """);
    PruneSpec spec = PruneSpec.fromYaml(yaml);
    assertEquals(Set.of("roads"), spec.layerNames());
    assertEquals(Set.of("name", "type"), spec.propertiesToKeep("roads"));
  }
}
