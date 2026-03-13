package com.onthegomap.planetiler;

import com.onthegomap.planetiler.expression.Expression;
import com.onthegomap.planetiler.geo.GeometryException;
import com.onthegomap.planetiler.geo.TileCoord;
import com.onthegomap.planetiler.reader.SourceFeature;
import com.onthegomap.planetiler.reader.osm.OsmElement;
import com.onthegomap.planetiler.reader.osm.OsmRelationInfo;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A profile that runs multiple sub-profiles: each source feature is processed by every sub-profile, and their output
 * is combined. Used to add a YAML-defined overlay (e.g. extra layers) on top of a Java profile like OpenMapTiles.
 */
public class CompositeProfile implements Profile {

  private final List<Profile> profiles;

  public CompositeProfile(List<Profile> profiles) {
    if (profiles == null || profiles.isEmpty()) {
      throw new IllegalArgumentException("At least one profile required");
    }
    this.profiles = List.copyOf(profiles);
  }

  public CompositeProfile(Profile... profiles) {
    this(List.of(profiles));
  }

  @Override
  public void processFeature(SourceFeature sourceFeature, FeatureCollector features) {
    for (Profile p : profiles) {
      p.processFeature(sourceFeature, features);
    }
  }

  @Override
  public void preprocessOsmNode(OsmElement.Node node) {
    for (Profile p : profiles) {
      p.preprocessOsmNode(node);
    }
  }

  @Override
  public void preprocessOsmWay(OsmElement.Way way) {
    for (Profile p : profiles) {
      p.preprocessOsmWay(way);
    }
  }

  @Override
  public boolean splitOsmWayAtIntersections(OsmElement.Way way) {
    for (Profile p : profiles) {
      if (p.splitOsmWayAtIntersections(way)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public List<OsmRelationInfo> preprocessOsmRelation(OsmElement.Relation relation) {
    List<OsmRelationInfo> result = null;
    for (Profile p : profiles) {
      List<OsmRelationInfo> info = p.preprocessOsmRelation(relation);
      if (info != null) {
        if (result == null) {
          result = new java.util.ArrayList<>(info);
        } else {
          result.addAll(info);
        }
      }
    }
    return result;
  }

  @Override
  public List<VectorTile.Feature> postProcessLayerFeatures(String layer, int zoom,
    List<VectorTile.Feature> items) throws GeometryException {
    List<VectorTile.Feature> result = items;
    for (Profile p : profiles) {
      result = p.postProcessLayerFeatures(layer, zoom, result);
      if (result == null) {
        return items;
      }
    }
    return result;
  }

  @Override
  public Map<String, List<VectorTile.Feature>> postProcessTileFeatures(TileCoord tileCoord,
    Map<String, List<VectorTile.Feature>> layers) throws GeometryException {
    Map<String, List<VectorTile.Feature>> result = layers;
    for (Profile p : profiles) {
      result = p.postProcessTileFeatures(tileCoord, result);
      if (result == null) {
        return layers;
      }
    }
    return result;
  }

  @Override
  public String name() {
    return profiles.getFirst().name();
  }

  @Override
  public String description() {
    for (Profile p : profiles) {
      String d = p.description();
      if (d != null && !d.isBlank()) {
        return d;
      }
    }
    return null;
  }

  @Override
  public String attribution() {
    for (Profile p : profiles) {
      String a = p.attribution();
      if (a != null && !a.isBlank()) {
        return a;
      }
    }
    return null;
  }

  @Override
  public String version() {
    for (Profile p : profiles) {
      String v = p.version();
      if (v != null && !v.isBlank()) {
        return v;
      }
    }
    return null;
  }

  @Override
  public boolean isOverlay() {
    return profiles.stream().anyMatch(Profile::isOverlay);
  }

  @Override
  public Map<String, String> extraArchiveMetadata() {
    Map<String, String> merged = new java.util.LinkedHashMap<>();
    for (Profile p : profiles) {
      Map<String, String> extra = p.extraArchiveMetadata();
      if (extra != null) {
        merged.putAll(extra);
      }
    }
    return merged;
  }

  @Override
  public boolean caresAboutWikidataTranslation(OsmElement elem) {
    return profiles.stream().anyMatch(p -> p.caresAboutWikidataTranslation(elem));
  }

  @Override
  public void finish(String sourceName, FeatureCollector.Factory featureCollectors,
    Consumer<FeatureCollector.Feature> next) {
    for (Profile p : profiles) {
      p.finish(sourceName, featureCollectors, next);
    }
  }

  @Override
  public void release() {
    for (Profile p : profiles) {
      p.release();
    }
  }

  @Override
  public boolean caresAboutSource(String name) {
    return profiles.stream().anyMatch(p -> p.caresAboutSource(name));
  }

  @Override
  public long estimateIntermediateDiskBytes(long osmFileSize) {
    return profiles.stream().mapToLong(p -> p.estimateIntermediateDiskBytes(osmFileSize)).sum();
  }

  @Override
  public long estimateOutputBytes(long osmFileSize) {
    return profiles.stream().mapToLong(p -> p.estimateOutputBytes(osmFileSize)).max().orElse(0L);
  }

  @Override
  public long estimateRamRequired(long osmFileSize) {
    return profiles.stream().mapToLong(p -> p.estimateRamRequired(osmFileSize)).sum();
  }

  @Override
  public boolean caresAbout(Expression.PartialInput input) {
    return profiles.stream().anyMatch(p -> p.caresAbout(input));
  }
}
