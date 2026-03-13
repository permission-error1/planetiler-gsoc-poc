package com.onthegomap.planetiler.maplibre;

import com.onthegomap.planetiler.VectorTile;
import com.onthegomap.planetiler.render.RenderedFeature;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Wraps a {@link Consumer}{@code <}{@link RenderedFeature}{@code >} so that features and attributes are filtered
 * by a {@link PruneSpec} before being passed downstream. Used by the pipeline to implement Layer 1 (programmatic
 * exclude API).
 */
public final class PruningConsumer {

  private PruningConsumer() {}

  /**
   * Returns a consumer that filters rendered features by {@code spec} before passing to {@code downstream}.
   * Features in layers not in the spec are dropped. Attributes not in the spec for that layer are removed.
   *
   * @param spec       prune spec (which layers and properties to keep); if empty, all features pass through
   * @param downstream consumer to receive filtered features
   * @return consumer that applies the spec then forwards to downstream
   */
  public static Consumer<RenderedFeature> wrap(Optional<PruneSpec> spec, Consumer<RenderedFeature> downstream) {
    if (spec == null || spec.isEmpty()) {
      return downstream;
    }
    PruneSpec s = spec.get();
    return rendered -> {
      var vf = rendered.vectorTileFeature();
      String layer = vf.layer();
      if (!s.keepLayer(layer)) {
        return;
      }
      Map<String, Object> filteredTags = filterTags(s, layer, vf.tags());
      VectorTile.Feature filteredFeature =
        new VectorTile.Feature(layer, vf.id(), vf.geometry(), filteredTags, vf.group());
      downstream.accept(new RenderedFeature(
        rendered.tile(),
        filteredFeature,
        rendered.sortKey(),
        rendered.group()
      ));
    };
  }

  private static Map<String, Object> filterTags(PruneSpec spec, String layer, Map<String, Object> tags) {
    if (tags == null || tags.isEmpty()) {
      return tags;
    }
    if (spec.propertiesToKeep(layer).isEmpty()) {
      return tags;
    }
    return tags.entrySet().stream()
      .filter(e -> spec.keepProperty(layer, e.getKey()))
      .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, HashMap::new));
  }
}
