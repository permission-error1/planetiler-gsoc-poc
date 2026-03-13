package com.onthegomap.planetiler.maplibre;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * CLI to run the MapLibre style analyzer and print the resulting {@link PruneSpec}.
 * Optionally writes the spec to a JSON file for use as config (Layer 2).
 * <p>
 * Usage: {@code java ... StyleAnalyzerCLI <path-to-style.json> [prune-spec-output.json]}
 * <p>
 * If a second argument is given, the PruneSpec is written to that path as JSON (in addition to printing).
 */
public final class StyleAnalyzerCLI {

  public static void main(String[] args) {
    if (args.length < 1 || args.length > 2) {
      System.err.println("Usage: StyleAnalyzerCLI <path-to-style.json> [prune-spec-output.json]");
      System.exit(1);
    }
    Path stylePath = Path.of(args[0]);
    if (!stylePath.toFile().exists()) {
      System.err.println("File not found: " + stylePath);
      System.exit(1);
    }
    Path outputJson = args.length == 2 ? Path.of(args[1]) : null;
    try {
      PruneSpec spec = MapLibreStyleAnalyzer.analyze(stylePath);
      printSpec(spec);
      if (outputJson != null) {
        spec.writeJson(outputJson);
        System.out.println("\nWrote PruneSpec to: " + outputJson);
      }
    } catch (IOException e) {
      System.err.println("Error: " + e.getMessage());
      System.exit(1);
    }
  }

  private static void printSpec(PruneSpec spec) {
    System.out.println("PruneSpec (layers and properties used by the style)");
    System.out.println("----------------------------------------");
    Set<String> layers = spec.layerNames();
    if (layers.isEmpty()) {
      System.out.println("(no vector layers found)");
      return;
    }
    System.out.println("Layers to keep: " + layers.size());
    for (String layer : layers.stream().sorted().toList()) {
      Set<String> props = spec.propertiesToKeep(layer);
      if (props.isEmpty()) {
        System.out.println("  - " + layer + " (all properties)");
      } else {
        String propList = props.stream().sorted().collect(Collectors.joining(", "));
        System.out.println("  - " + layer + ": " + propList);
      }
    }
  }
}
