package com.onthegomap.planetiler.maplibre;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapLibreStyleAnalyzerTest {

  @Test
  void emptyStyleReturnsEmptySpec() throws IOException {
    String style = "{}";
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertTrue(spec.layerNames().isEmpty());
    assertTrue(spec.propertiesByLayer().isEmpty());
  }

  @Test
  void styleWithNoLayersReturnsEmptySpec() throws IOException {
    String style = "{\"version\": 8, \"sources\": {}, \"layers\": []}";
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertTrue(spec.layerNames().isEmpty());
  }

  @Test
  void layerWithoutSourceLayerIsSkipped() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "bg", "type": "background", "paint": {"background-color": "#fff"}}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertTrue(spec.layerNames().isEmpty());
  }

  @Test
  void singleLayerWithGetInPaint() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "water", "type": "fill", "source": "tiles", "source-layer": "water",
         "paint": {"fill-color": ["get", "color"]}}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertEquals(Set.of("water"), spec.layerNames());
    assertEquals(Set.of("color"), spec.propertiesToKeep("water"));
    assertTrue(spec.keepProperty("water", "color"));
    assertFalse(spec.keepProperty("water", "other"));
  }

  @Test
  void singleLayerWithGetInLayout() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "labels", "type": "symbol", "source": "tiles", "source-layer": "place",
         "layout": {"text-field": ["get", "name"]}}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertEquals(Set.of("place"), spec.layerNames());
    assertEquals(Set.of("name"), spec.propertiesToKeep("place"));
  }

  @Test
  void singleLayerWithGetInFilter() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "roads", "type": "line", "source": "tiles", "source-layer": "transportation",
         "filter": ["==", ["get", "class"], "motorway"]}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertEquals(Set.of("transportation"), spec.layerNames());
    assertEquals(Set.of("class"), spec.propertiesToKeep("transportation"));
  }

  @Test
  void hasOperatorCollectsProperty() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "poi", "type": "symbol", "source": "tiles", "source-layer": "poi",
         "filter": ["has", "name"]}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertEquals(Set.of("poi"), spec.layerNames());
    assertEquals(Set.of("name"), spec.propertiesToKeep("poi"));
  }

  @Test
  void multipleLayersAndProperties() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "water-fill", "type": "fill", "source": "tiles", "source-layer": "water",
         "paint": {"fill-color": ["get", "color"], "fill-opacity": ["get", "opacity"]}},
        {"id": "water-line", "type": "line", "source": "tiles", "source-layer": "water",
         "paint": {"line-width": 1}}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertEquals(Set.of("water"), spec.layerNames());
    assertEquals(Set.of("color", "opacity"), spec.propertiesToKeep("water"));
  }

  @Test
  void nestedExpressionsCollected() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "l", "type": "symbol", "source": "tiles", "source-layer": "place",
         "layout": {"text-field": ["coalesce", ["get", "name:en"], ["get", "name"]]}}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertEquals(Set.of("place"), spec.layerNames());
    assertTrue(spec.propertiesToKeep("place").contains("name:en"));
    assertTrue(spec.propertiesToKeep("place").contains("name"));
    assertEquals(2, spec.propertiesToKeep("place").size());
  }

  @Test
  void openmaptilesLikeStyle() throws IOException {
    String style = """
      {"version": 8, "layers": [
        {"id": "water", "type": "fill", "source": "openmaptiles", "source-layer": "water",
         "paint": {"fill-color": "#aad3df"}},
        {"id": "place-village", "type": "symbol", "source": "openmaptiles", "source-layer": "place",
         "filter": ["in", ["get", "class"], "literal", ["village", "hamlet"]],
         "layout": {"text-field": ["get", "name"], "text-size": 10}}
      ]}
      """;
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(style);
    assertTrue(spec.layerNames().contains("water"));
    assertTrue(spec.layerNames().contains("place"));
    assertEquals(2, spec.layerNames().size());
    assertTrue(spec.propertiesToKeep("place").contains("name"));
    assertTrue(spec.propertiesToKeep("place").contains("class"));
    assertTrue(spec.propertiesToKeep("water").isEmpty());
  }

  @Test
  void analyzeFromPath(@TempDir Path dir) throws IOException {
    Path styleFile = dir.resolve("style.json");
    String style = """
      {"version": 8, "layers": [
        {"id": "x", "type": "fill", "source": "s", "source-layer": "layer1",
         "paint": {"fill-color": ["get", "color"]}}
      ]}
      """;
    Files.writeString(styleFile, style);
    PruneSpec spec = MapLibreStyleAnalyzer.analyze(styleFile);
    assertEquals(Set.of("layer1"), spec.layerNames());
    assertEquals(Set.of("color"), spec.propertiesToKeep("layer1"));
  }

  @Test
  void invalidJsonThrows() {
    assertThrows(IOException.class, () -> MapLibreStyleAnalyzer.analyze("not json"));
  }

  @Test
  void loadSampleStyleFromResources() throws IOException {
    try (var in = MapLibreStyleAnalyzerTest.class.getResourceAsStream("sample-style.json")) {
      assert in != null;
      PruneSpec spec = MapLibreStyleAnalyzer.analyze(in);
      assertTrue(spec.layerNames().contains("water"));
      assertTrue(spec.layerNames().contains("waterway"));
      assertTrue(spec.layerNames().contains("place"));
      assertEquals(3, spec.layerNames().size());
      assertEquals(Set.of("color"), spec.propertiesToKeep("waterway"));
      assertTrue(spec.propertiesToKeep("place").contains("name"));
      assertTrue(spec.propertiesToKeep("place").contains("name:en"));
      assertTrue(spec.propertiesToKeep("place").contains("class"));
    }
  }
}
