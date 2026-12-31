package org.xcore.crucible;

import arc.files.Fi;
import arc.struct.Seq;
import mindustry.ctype.ContentType;
import mindustry.mod.data.ContentAsset;
import mindustry.mod.data.DataAsset;
import mindustry.mod.data.PatchAsset;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * What a server's {@code config} folder changes about the balance: data patches, content they add
 * and {@code rules.hjson}. Everything is kept as text and goes to the engine as on a server.
 *
 * @param name  how the report calls the set
 * @param rules text of {@code rules.hjson}, or null for none
 */
public record Patches(String name, List<Source> sources, String rules) {
    private static final String RULES = "rules.hjson";
    private static final String ASSETS = "assets";
    private static final String PATCHES = "patches";
    private static final String CONTENT = "content";

    /**
     * One file.
     *
     * @param path path within the folder; messages name it
     * @param type type of the content the file adds, or null for a patch
     */
    public record Source(String path, ContentType type, String text) {
    }

    public Patches {
        sources = List.copyOf(sources);
    }

    public static Patches none(String name) {
        return new Patches(name, List.of(), null);
    }

    public static Patches of(String name, String... texts) {
        List<Source> sources = new ArrayList<>();
        for (String text : texts) {
            sources.add(new Source(name + "-" + (sources.size() + 1) + ".hjson", null, text));
        }
        return new Patches(name, sources, null);
    }

    public Patches withRules(String text) {
        return new Patches(name, sources, text);
    }

    /**
     * One patch file, or a folder laid out like a server's {@code config}: {@code rules.hjson},
     * {@code assets/patches} and {@code assets/content/<type>}. Whatever else lies there, such as
     * the settings of plugins, is left alone, as the server does. A plain folder of patches works too.
     */
    public static Patches read(String name, Path path) {
        if (Files.isRegularFile(path)) {
            return new Patches(name, List.of(source(path.toAbsolutePath().getParent(), path.toAbsolutePath())), null);
        }
        if (!Files.isDirectory(path)) {
            throw new IllegalArgumentException("No patches at " + path);
        }
        try {
            Path rules = path.resolve(RULES);
            List<Source> sources = new ArrayList<>();
            for (Path folder : dataFolders(path)) {
                try (Stream<Path> files = Files.walk(folder)) {
                    files.filter(Files::isRegularFile)
                            .filter(file -> isData(file) && !file.equals(rules))
                            .sorted()
                            .forEach(file -> sources.add(source(path, file)));
                }
            }
            return new Patches(name, sources, Files.exists(rules) ? Files.readString(rules) : null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The folders a server reads, or the folder itself if it is not laid out like a server's. */
    private static List<Path> dataFolders(Path path) {
        Path assets = Files.isDirectory(path.resolve(ASSETS)) ? path.resolve(ASSETS) : path;
        List<Path> folders = Stream.of(CONTENT, PATCHES).map(assets::resolve).filter(Files::isDirectory).toList();
        return folders.isEmpty() ? List.of(assets) : folders;
    }

    private static boolean isData(Path file) {
        String extension = new Fi(file.toFile()).extension().toLowerCase(Locale.ROOT);
        return extension.equals("hjson") || extension.equals("json") || extension.equals("json5");
    }

    private static Source source(Path root, Path file) {
        Path relative = root.relativize(file);
        ContentType type = null;
        for (int i = 0; i + 1 < relative.getNameCount(); i++) {
            if (relative.getName(i).toString().equals(CONTENT)) {
                type = contentType(relative.getName(i + 1).toString(), relative);
                break;
            }
        }
        try {
            return new Source(relative.toString(), type, Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ContentType contentType(String folder, Path file) {
        for (ContentType type : ContentAsset.loadableContent) {
            if (type.folderName.equals(folder)) {
                return type;
            }
        }
        throw new IllegalArgumentException(file + ": servers load no content from a folder called " + folder);
    }

    /** Fresh assets for the engine, which keeps its parse results in them. */
    Seq<DataAsset> assets() {
        Seq<DataAsset> assets = new Seq<>();
        for (Source source : sources) {
            if (source.type() == null) {
                PatchAsset patch = new PatchAsset(source.text());
                patch.setPath(source.path());
                assets.add(patch);
            } else {
                assets.add(new ContentAsset(source.path(), source.type(), source.text()));
            }
        }
        return assets;
    }
}
