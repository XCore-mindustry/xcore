package org.xcore.crucible;

import arc.files.Fi;
import arc.struct.Seq;
import mindustry.mod.data.DataAsset;
import mindustry.mod.data.PatchAsset;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A set of data patches, as text. The files go to the engine as they are on a server.
 *
 * @param name how the report calls the set
 */
public record Patches(String name, List<Source> sources) {
    /** One patch file: its path is only used in messages. */
    public record Source(String path, String text) {
    }

    public Patches {
        sources = List.copyOf(sources);
    }

    public static Patches none(String name) {
        return new Patches(name, List.of());
    }

    public static Patches of(String name, String... texts) {
        List<Source> sources = new ArrayList<>();
        for (String text : texts) {
            sources.add(new Source(name + "-" + (sources.size() + 1) + ".hjson", text));
        }
        return new Patches(name, sources);
    }

    /** Every {@code .json}, {@code .hjson} and {@code .json5} file of a folder, or one such file. */
    public static Patches read(String name, Path path) {
        if (!Files.exists(path)) {
            throw new IllegalArgumentException("No patches at " + path);
        }
        try (Stream<Path> files = Files.walk(path)) {
            List<Source> sources = new ArrayList<>();
            for (Path file : files.filter(Files::isRegularFile).filter(Patches::isPatch).sorted().toList()) {
                sources.add(new Source(file.toString(), Files.readString(file)));
            }
            return new Patches(name, sources);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean isPatch(Path file) {
        String extension = new Fi(file.toFile()).extension();
        return extension.equals("hjson") || extension.equals("json") || extension.equals("json5");
    }

    /** Fresh assets for the engine, which keeps its parse results in them. */
    Seq<DataAsset> assets() {
        Seq<DataAsset> assets = new Seq<>();
        for (Source source : sources) {
            PatchAsset asset = new PatchAsset(source.text());
            asset.setPath(source.path());
            assets.add(asset);
        }
        return assets;
    }
}
