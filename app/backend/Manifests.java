package app.backend;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.springframework.boot.json.JsonParserFactory;

/** Reads core/manifest.json and features/&#42;/manifest.json. */
final class Manifests {

    record Module(String id, Map<String, Object> manifest) {
        String javaPackage() {
            return id.equals("core") ? "core" : "features." + id;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> list(String name) {
            return (List<Map<String, Object>>) manifest.getOrDefault(name, List.of());
        }

        List<?> requires() {
            return (List<?>) manifest.getOrDefault("requires", List.of());
        }
    }

    private Manifests() {
    }

    static Map<String, Object> json(Path file) {
        try {
            return JsonParserFactory.getJsonParser().parseMap(Files.readString(file));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static Map<String, Module> features() {
        Map<String, Module> found = new TreeMap<>();
        try (Stream<Path> folders = Files.list(Path.of("features"))) {
            folders.filter(folder -> Files.exists(folder.resolve("manifest.json"))).forEach(folder -> {
                String id = folder.getFileName().toString();
                found.put(id, new Module(id, json(folder.resolve("manifest.json"))));
            });
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        return found;
    }

    /** Core and every feature that is on and has everything it requires. */
    static List<Module> active() {
        Map<String, Module> pending = new LinkedHashMap<>();
        pending.put("core", new Module("core", json(Path.of("core/manifest.json"))));
        pending.putAll(features());
        pending.values().removeIf(module -> Boolean.FALSE.equals(module.manifest().get("enabled")));
        Map<String, Module> on = new LinkedHashMap<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Module module : new ArrayList<>(pending.values())) {
                if (on.keySet().containsAll(module.requires())) {
                    on.put(module.id(), module);
                    pending.remove(module.id());
                    grew = true;
                }
            }
        }
        pending.keySet().forEach(id -> System.err.println("\"" + id + "\" is off: something it requires is off."));
        return List.copyOf(on.values());
    }
}
