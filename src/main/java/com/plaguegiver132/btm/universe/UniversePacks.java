package com.plaguegiver132.btm.universe;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Creators' packs that are on in every world, as both datapack and resource pack: every folder, .zip or .jar in
 * {@code <game folder>/universes}, and the BTM packs in {@code mods} that NeoForge does not load as mods itself.
 */
public final class UniversePacks {
    public static final String FOLDER = "universes";
    private static final String META = "pack.mcmeta";
    private static final String MODS_TOML = "META-INF/neoforge.mods.toml";
    private static final Pattern BTM_DATA = Pattern.compile("data/[^/]+/btm/.+");
    private static final PackSelectionConfig ALWAYS_ON = new PackSelectionConfig(true, Pack.Position.TOP, false);

    private UniversePacks() {}

    public static void onAddPackFinders(AddPackFindersEvent event) {
        // The trusted repository stands in for the server's packs on a client, which must not mix in its own.
        if (event.isTrusted()) return;
        Path universes = FMLPaths.GAMEDIR.get().resolve(FOLDER);
        try {
            Files.createDirectories(universes);
        } catch (IOException e) {
            BeyondTheMultiverse.LOGGER.error("Could not make the folder {}", universes, e);
        }
        event.addRepositorySource(packs -> find(universes, false, event.getPackType(), packs));
        event.addRepositorySource(packs -> find(FMLPaths.MODSDIR.get(), true, event.getPackType(), packs));
    }

    /** Gives {@code packs} every pack directly in {@code folder}. In the {@code mods} folder, only BTM packs without a neoforge.mods.toml: NeoForge loads the others. */
    static void find(Path folder, boolean mods, PackType type, Consumer<Pack> packs) {
        if (!Files.isDirectory(folder)) return;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                try {
                    Pack.ResourcesSupplier resources = open(entry, mods);
                    if (resources == null) continue;
                    PackLocationInfo info = new PackLocationInfo((mods ? "mods/" : FOLDER + "/") + name, Component.literal(name), PackSource.DEFAULT, Optional.empty());
                    Pack pack = Pack.readMetaAndCreate(info, resources, type, ALWAYS_ON); // null, with a warning in the log, for a broken pack.mcmeta
                    if (pack != null) packs.accept(pack);
                } catch (IOException e) {
                    BeyondTheMultiverse.LOGGER.warn("Could not read the pack {}", entry, e);
                }
            }
        } catch (IOException e) {
            BeyondTheMultiverse.LOGGER.warn("Could not list the packs in {}", folder, e);
        }
    }

    /** Null if {@code entry} is not a pack; in {@code universes} the log then says why. */
    private static Pack.ResourcesSupplier open(Path entry, boolean mods) throws IOException {
        if (Files.isDirectory(entry)) {
            if (mods) return null;
            if (Files.isRegularFile(entry.resolve(META))) return new PathPackResources.PathResourcesSupplier(entry);
        } else {
            String name = entry.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".zip") && !name.endsWith(".jar")) return null;
            try (ZipFile zip = new ZipFile(entry.toFile())) {
                boolean pack = zip.getEntry(META) != null;
                if (mods && (!pack || zip.getEntry(MODS_TOML) != null || zip.stream().noneMatch(e -> BTM_DATA.matcher(e.getName()).matches()))) return null;
                if (pack) return new FilePackResources.FileResourcesSupplier(entry);
            }
        }
        BeyondTheMultiverse.LOGGER.warn("Ignored {}: {} must be directly inside it, not in a folder further in", entry, META);
        return null;
    }
}
