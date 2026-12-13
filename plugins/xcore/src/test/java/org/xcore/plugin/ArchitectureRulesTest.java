package org.xcore.plugin;

import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the plugin from growing back into the shapes the 2026-12 cleanup removes.
 */
class ArchitectureRulesTest {

    private static final int MAX_FILE_LINES = 500;

    @Test
    void beansHaveOneConstructor() throws Exception {
        var offenders = new TreeSet<String>();
        for (Class<?> type : pluginClasses()) {
            if (!type.isAnnotationPresent(Singleton.class) || Modifier.isAbstract(type.getModifiers())) continue;
            long constructors = Stream.of(type.getDeclaredConstructors()).filter(c -> !c.isSynthetic()).count();
            if (constructors > 1) offenders.add(type.getName());
        }
        assertThat(offenders)
                .as("@Singleton classes need exactly one constructor. Tests build them with mocks or a fixture"
                        + " instead of extra constructors.")
                .isEmpty();
    }

    @Test
    void sourceFilesStayShort() throws IOException {
        var root = Path.of("src/main/java");
        var offenders = new TreeSet<String>();
        try (var files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                long lines;
                try (var content = Files.lines(file)) {
                    lines = content.count();
                }
                if (lines > MAX_FILE_LINES) offenders.add(root.relativize(file).toString().replace('\\', '/'));
            }
        }
        assertThat(offenders)
                .as("Source files over %d lines should be split.", MAX_FILE_LINES)
                .isEmpty();
    }

    private static Set<Class<?>> pluginClasses() throws IOException, URISyntaxException, ClassNotFoundException {
        var root = Path.of(XcorePlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var loader = XcorePlugin.class.getClassLoader();
        var classes = new java.util.HashSet<Class<?>>();
        try (var files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                String name = root.relativize(file).toString().replace('/', '.').replace('\\', '.');
                name = name.substring(0, name.length() - ".class".length());
                if (!name.startsWith("org.xcore.plugin.") || name.endsWith("$DI") || name.equals("org.xcore.plugin.XcoreModule")) continue;
                classes.add(Class.forName(name, false, loader));
            }
        }
        return classes;
    }
}
