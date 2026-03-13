package com.onthegomap.planetiler.custommap;

import com.onthegomap.planetiler.Planetiler;
import com.onthegomap.planetiler.config.Arguments;
import com.onthegomap.planetiler.custommap.configschema.DataSourceType;
import com.onthegomap.planetiler.custommap.configschema.SchemaConfig;
import com.onthegomap.planetiler.custommap.expression.ParseException;
import com.onthegomap.planetiler.util.YAML;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Main driver to create maps configured by a YAML file.
 * <p>
 * Parses the config file into a {@link ConfiguredProfile}, loads sources into {@link Planetiler} runner and kicks off
 * the map generation process.
 */
public class ConfiguredMapMain {

  /*
   * Main entrypoint
   */
  public static void main(String... args) throws Exception {
    Arguments arguments = Arguments.fromEnvOrArgs(args);
    var dataDir = Path.of("data");
    var sourcesDir = dataDir.resolve("sources");

    List<String> schemaFiles = arguments.getList("schema",
      "YAML schema file(s); comma-separated for multiple (e.g. --schema=base.yml,overlay.yml)",
      List.of());
    if (schemaFiles.isEmpty()) {
      String single = arguments.getString("schema", "Location of YML-format schema definition file");
      schemaFiles = List.of(single);
    }

    List<SchemaConfig> configs = new java.util.ArrayList<>();
    for (String schemaFile : schemaFiles) {
      var path = Path.of(schemaFile);
      SchemaConfig loaded;
      if (Files.exists(path)) {
        loaded = SchemaConfig.load(path);
      } else {
        String resourcePath = schemaFile.startsWith("/samples/") ? schemaFile : "/samples/" + schemaFile;
        if (ConfiguredMapMain.class.getResource(resourcePath) != null) {
          loaded = YAML.loadResource(resourcePath, SchemaConfig.class);
        } else {
          throw new IllegalArgumentException("Schema file not found: " + schemaFile);
        }
      }
      configs.add(loaded);
    }
    SchemaConfig schema = SchemaConfig.merge(configs);

    // use default argument values from config file as fallback if not set from command-line or env vars
    Contexts.Root rootContext = Contexts.buildRootContext(arguments, schema.args());

    var planetiler = Planetiler.create(rootContext.arguments());
    var profile = new ConfiguredProfile(schema, rootContext);
    planetiler.setProfile(profile);

    for (var source : profile.sources()) {
      configureSource(planetiler, sourcesDir, source);
    }

    planetiler.overwriteOutput(Path.of("data", "output.mbtiles")).run();
  }

  /**
   * Adds one YAML-defined source to a Planetiler run. Used by OpenMapTiles-with-overlay and other composite runners.
   */
  public static void addSource(Planetiler planetiler, Path sourcesDir, Source source) {
    configureSource(planetiler, sourcesDir, source);
  }

  private static void configureSource(Planetiler planetiler, Path sourcesDir, Source source) {

    DataSourceType sourceType = source.type();
    Path localPath = source.localPath();
    String projection = source.projection();
    if (localPath == null) {
      if (source.url() == null) {
        throw new ParseException("Must provide either a url or path for " + source.id());
      }
      localPath = sourcesDir.resolve(source.defaultFileUrl());
    }

    switch (sourceType) {
      case OSM -> planetiler.addOsmSource(source.id(), localPath, source.url());
      case SHAPEFILE -> planetiler.addShapefileSource(projection, source.id(), localPath, source.url());
      case GEOPACKAGE -> planetiler.addGeoPackageSource(projection, source.id(), localPath, source.url());
      case GEOJSON -> planetiler.addGeoJsonSource(source.id(), localPath, source.url());
      default -> throw new IllegalArgumentException("Unhandled source type for " + source.id() + ": " + sourceType);
    }
  }
}
