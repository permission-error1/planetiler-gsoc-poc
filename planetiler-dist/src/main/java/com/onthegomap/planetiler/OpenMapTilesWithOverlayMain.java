package com.onthegomap.planetiler;

import com.onthegomap.planetiler.config.Arguments;
import com.onthegomap.planetiler.custommap.ConfiguredMapMain;
import com.onthegomap.planetiler.custommap.Contexts;
import com.onthegomap.planetiler.custommap.ConfiguredProfile;
import com.onthegomap.planetiler.custommap.Source;
import com.onthegomap.planetiler.custommap.configschema.SchemaConfig;
import com.onthegomap.planetiler.util.YAML;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.openmaptiles.OpenMapTilesMain;
import org.openmaptiles.OpenMapTilesProfile;
import org.openmaptiles.generated.OpenMapTilesSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs OpenMapTiles with an optional YAML overlay: use {@code --schema=overlay.yml} (or comma-separated multiple
 * files) to add layers and sources from YAML on top of the Java OpenMapTiles profile.
 */
public class OpenMapTilesWithOverlayMain {

  private static final Logger LOGGER = LoggerFactory.getLogger(OpenMapTilesWithOverlayMain.class);

  public static void main(String[] args) throws Exception {
    Arguments arguments = Arguments.fromArgsOrConfigFile(args);
    List<String> schemaFiles = arguments.getList("schema",
      "YAML overlay schema file(s); comma-separated for multiple",
      List.of());
    if (schemaFiles.isEmpty()) {
      OpenMapTilesMain.run(arguments);
      return;
    }

    List<SchemaConfig> configs = new ArrayList<>();
    for (String schemaFile : schemaFiles) {
      Path path = Path.of(schemaFile);
      SchemaConfig loaded;
      if (Files.exists(path)) {
        loaded = SchemaConfig.load(path);
      } else {
        String resourcePath = schemaFile.startsWith("/samples/") ? schemaFile : "/samples/" + schemaFile;
        if (OpenMapTilesWithOverlayMain.class.getResource(resourcePath) != null) {
          loaded = YAML.loadResource(resourcePath, SchemaConfig.class);
        } else {
          throw new IllegalArgumentException("Schema file not found: " + schemaFile);
        }
      }
      configs.add(loaded);
    }
    SchemaConfig overlaySchema = SchemaConfig.merge(configs);
    Contexts.Root rootContext = Contexts.buildRootContext(arguments, overlaySchema.args());
    ConfiguredProfile overlayProfile = new ConfiguredProfile(overlaySchema, rootContext);

    Path dataDir = Path.of("data");
    Path sourcesDir = arguments.file("download_dir", "download directory", dataDir.resolve("sources"));
    String area = arguments.getString(
      "area",
      "name of the extract to download if osm_url/osm_path not specified",
      "monaco"
    );

    Planetiler planetiler = Planetiler.create(rootContext.arguments())
      .setDefaultLanguages(OpenMapTilesSchema.LANGUAGES)
      .fetchWikidataNameTranslations(sourcesDir.resolve("wikidata_names.json"))
      .setProfile(planetilerRunner -> new CompositeProfile(
        new OpenMapTilesProfile(planetilerRunner),
        overlayProfile))
      .addShapefileSource("EPSG:3857", OpenMapTilesProfile.LAKE_CENTERLINE_SOURCE,
        sourcesDir.resolve("lake_centerline.shp.zip"),
        "https://github.com/acalcutt/osm-lakelines/releases/download/v12/lake_centerline.shp.zip")
      .addShapefileSource(OpenMapTilesProfile.WATER_POLYGON_SOURCE,
        sourcesDir.resolve("water-polygons-split-3857.zip"),
        "https://osmdata.openstreetmap.de/download/water-polygons-split-3857.zip")
      .addNaturalEarthSource(OpenMapTilesProfile.NATURAL_EARTH_SOURCE,
        sourcesDir.resolve("natural_earth_vector.sqlite.zip"),
        "https://naciscdn.org/naturalearth/packages/natural_earth_vector.sqlite.zip")
      .addOsmSource(OpenMapTilesProfile.OSM_SOURCE,
        sourcesDir.resolve(area.replaceAll("[^a-zA-Z]+", "_") + ".osm.pbf"),
        "planet".equalsIgnoreCase(area) ? "aws:latest" : ("geofabrik:" + area));

    var registeredSources = java.util.Set.of(
      OpenMapTilesProfile.OSM_SOURCE,
      OpenMapTilesProfile.LAKE_CENTERLINE_SOURCE,
      OpenMapTilesProfile.WATER_POLYGON_SOURCE,
      OpenMapTilesProfile.NATURAL_EARTH_SOURCE
    );
    for (Source source : overlayProfile.sources()) {
      if (!registeredSources.contains(source.id())) {
        ConfiguredMapMain.addSource(planetiler, sourcesDir, source);
      } else {
        LOGGER.debug("Skipping overlay source '{}' — already registered by OpenMapTiles", source.id());
      }
    }

    planetiler
      .setOutput("mbtiles", dataDir.resolve("output.mbtiles"))
      .run();

    LOGGER.info("""
      Acknowledgments
      Generated vector tiles are produced work of OpenStreetMap data.
      Such tiles are reusable under CC-BY license granted by OpenMapTiles team:
      - https://github.com/openmaptiles/openmaptiles/#license
      Maps made with these vector tiles must display a visible credit:
      - © OpenMapTiles © OpenStreetMap contributors
      Thanks to all free, open source software developers and Open Data Contributors!
      """);
  }
}
