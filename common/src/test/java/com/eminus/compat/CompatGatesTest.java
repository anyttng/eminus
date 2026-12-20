package com.eminus.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.google.common.base.Splitter;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class CompatGatesTest {
    private static final String RESOURCE_DIRS_PROPERTY = "eminus.resourceDirs";
    private static final String COMPAT_CONFIGS = "eminus.compat.*.mixins.json";
    private static final String PLUGIN_KEY = "plugin";
    private static final String PACKAGE_KEY = "package";
    private static final List<String> MIXIN_LIST_KEYS = List.of("mixins", "client", "server");
    private static final String COMPAT_PACKAGE = "com/eminus/compat/";
    private static final String SHIPPED_CLASS = "ModPresence.class";
    private static final String CLASS_SUFFIX = ".class";

    static List<Path> configs() throws IOException {
        String resourceDirs = System.getProperty(RESOURCE_DIRS_PROPERTY);
        assertNotNull(resourceDirs, "the " + RESOURCE_DIRS_PROPERTY + " system property names no resource folder");
        List<Path> configs = new ArrayList<>();
        for (String resourceDir : Splitter.on(File.pathSeparatorChar).split(resourceDirs)) {
            Path resources = Path.of(resourceDir);
            if (!Files.isDirectory(resources)) {
                continue;
            }

            try (DirectoryStream<Path> found = Files.newDirectoryStream(resources, COMPAT_CONFIGS)) {
                found.forEach(configs::add);
            }
        }

        assertTrue(!configs.isEmpty(), "no compat config found under " + resourceDirs);
        return configs;
    }

    @ParameterizedTest
    @MethodSource("configs")
    void everyMixinOfTheConfigHasExactlyOneGate(Path config) throws Exception {
        JsonObject json = read(config);
        ModPresenceGatePlugin plugin = instantiatePlugin(json);
        String mixinPackage = json.get(PACKAGE_KEY).getAsString();

        for (String mixin : getMixins(json)) {
            String mixinClass = mixinPackage + "." + mixin;
            long gates = plugin.getGates().stream().filter(gate -> gate.isCovering(mixinClass)).count();
            assertEquals(1, gates, config.getFileName() + ": " + mixin + " is covered by " + gates + " gates");
        }
    }

    @ParameterizedTest
    @MethodSource("configs")
    void everyGateAdmitsTheModBuildTheSuiteCarries(Path config) throws Exception {
        for (ModPresence gate : instantiatePlugin(read(config)).getGates()) {
            assertTrue(gate.isAdmitted(), config.getFileName() + ": a gate refuses the build this suite runs against; "
                    + "the refusal line in the test log names the mixin and the member");
        }
    }

    @Test
    void theClassIndexListsEveryCompiledClassOfAPluginPackage() throws Exception {
        assertEquals(readCompiledPluginClasses(), readIndexedClasses(),
                "the jar's class index and the compiled packages of the compat plugins hold the same classes");
    }

    @Test
    void everyClassOfAGatePackageBelongsToExactlyOneGate() throws Exception {
        List<Set<String>> owned = new ArrayList<>();
        for (Path config : configs()) {
            for (ModPresence gate : instantiatePlugin(read(config)).getGates()) {
                owned.add(Set.copyOf(gate.readOwnedClasses()));
            }
        }

        for (String listed : readIndexedClasses()) {
            String className = listed.replace('/', '.');
            long owners = owned.stream().filter(classes -> classes.contains(className)).count();
            assertEquals(1, owners, className + " belongs to " + owners + " gates");
        }
    }

    private static List<String> readCompiledPluginClasses() throws Exception {
        Path compat = Path.of(Objects.requireNonNull(ModPresence.class.getResource(SHIPPED_CLASS)).toURI())
                .getParent();
        Path root = classesRoot(compat);
        Set<String> classes = new TreeSet<>();
        for (Path config : configs()) {
            String plugin = read(config).get(PLUGIN_KEY).getAsString();
            Path pluginPackage = root.resolve(plugin.substring(0, plugin.lastIndexOf('.')).replace('.', '/'));
            try (Stream<Path> files = Files.walk(pluginPackage)) {
                files.map(file -> root.relativize(file).toString().replace('\\', '/'))
                        .filter(name -> name.endsWith(CLASS_SUFFIX))
                        .map(name -> name.substring(0, name.length() - CLASS_SUFFIX.length()))
                        .forEach(classes::add);
            }
        }

        return List.copyOf(classes);
    }

    private static Path classesRoot(Path compat) {
        int depth = Path.of(COMPAT_PACKAGE).getNameCount();
        return compat.getRoot().resolve(compat.subpath(0, compat.getNameCount() - depth));
    }

    private static List<String> readIndexedClasses() throws IOException {
        try (InputStream index = ModPresence.class.getClassLoader().getResourceAsStream(ModPresence.CLASS_INDEX)) {
            assertNotNull(index, ModPresence.CLASS_INDEX + " is not in common's main output");
            return new String(index.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> !line.isBlank())
                    .sorted()
                    .toList();
        }
    }

    private static ModPresenceGatePlugin instantiatePlugin(JsonObject config) throws ReflectiveOperationException {
        return Class.forName(config.get(PLUGIN_KEY).getAsString()).asSubclass(ModPresenceGatePlugin.class)
                .getDeclaredConstructor().newInstance();
    }

    private static List<String> getMixins(JsonObject config) {
        List<String> mixins = new ArrayList<>();
        for (String key : MIXIN_LIST_KEYS) {
            if (config.get(key) instanceof JsonArray list) {
                for (JsonElement mixin : list) {
                    mixins.add(mixin.getAsString());
                }
            }
        }

        return mixins;
    }

    private static JsonObject read(Path config) throws IOException {
        try (Reader reader = Files.newBufferedReader(config)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
