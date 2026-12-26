package com.plaguegiver132.btm.universe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.commons.io.FileUtils;

/** Which entries of the universes and mods folders become packs. */
@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class UniversePacksGameTests {
    private static final String META = "{\"pack\":{\"pack_format\":48,\"supported_formats\":[34,48],\"description\":\"test\"}}";
    private static final String UNIVERSE = "data/a/btm/universe/u.json";
    private static final String TOML = "META-INF/neoforge.mods.toml";

    @GameTest(template = "empty")
    public static void universesFolderIsMade(GameTestHelper helper) {
        helper.assertTrue(Files.isDirectory(FMLPaths.GAMEDIR.get().resolve(UniversePacks.FOLDER)), "no universes folder");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void universesTakesFoldersZipsAndJars(GameTestHelper helper) throws IOException {
        Path folder = Files.createTempDirectory("btm_universes");
        try {
            Files.createDirectories(folder.resolve("dir/data/a/btm/universe"));
            Files.writeString(folder.resolve("dir/pack.mcmeta"), META);
            Files.writeString(folder.resolve("dir").resolve(UNIVERSE), "{}");
            zip(folder.resolve("zipped.zip"), "pack.mcmeta", UNIVERSE);
            zip(folder.resolve("Jarred.JAR"), "pack.mcmeta", UNIVERSE, TOML);
            zip(folder.resolve("nested.zip"), "nested/pack.mcmeta", "nested/" + UNIVERSE);
            Files.createDirectories(folder.resolve("not_a_pack"));
            Files.writeString(folder.resolve("notes.txt"), "hello");
            Files.writeString(folder.resolve("broken.zip"), "not a zip");
            for (PackType type : PackType.values()) {
                Map<String, Pack> found = find(folder, false, type);
                helper.assertTrue(found.keySet().equals(Set.of("universes/dir", "universes/zipped.zip", "universes/Jarred.JAR")), type + ": " + found.keySet());
                helper.assertTrue(found.values().stream().allMatch(Pack::isRequired), "not always on");
            }
            for (Pack pack : find(folder, false, PackType.SERVER_DATA).values()) {
                try (PackResources resources = pack.open()) {
                    helper.assertTrue(resources.getResource(PackType.SERVER_DATA, ResourceLocation.parse("a:btm/universe/u.json")) != null, pack.getId() + " can't be read");
                }
            }
        } finally {
            FileUtils.deleteQuietly(folder.toFile());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void modsTakesOnlyBtmPacksThatAreNotMods(GameTestHelper helper) throws IOException {
        Path folder = Files.createTempDirectory("btm_mods");
        try {
            zip(folder.resolve("pack.jar"), "pack.mcmeta", UNIVERSE);
            zip(folder.resolve("pack.zip"), "pack.mcmeta", UNIVERSE);
            zip(folder.resolve("real_mod.jar"), "pack.mcmeta", UNIVERSE, TOML);
            zip(folder.resolve("other.jar"), "pack.mcmeta", "data/a/recipe/r.json");
            Map<String, Pack> found = find(folder, true, PackType.SERVER_DATA);
            helper.assertTrue(found.keySet().equals(Set.of("mods/pack.jar", "mods/pack.zip")), "found " + found.keySet());
        } finally {
            FileUtils.deleteQuietly(folder.toFile());
        }
        helper.succeed();
    }

    private static Map<String, Pack> find(Path folder, boolean mods, PackType type) {
        Map<String, Pack> found = new TreeMap<>();
        UniversePacks.find(folder, mods, type, pack -> found.put(pack.getId(), pack));
        return found;
    }

    private static void zip(Path file, String... entries) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            for (String entry : entries) {
                out.putNextEntry(new ZipEntry(entry));
                out.write((entry.endsWith("pack.mcmeta") ? META : "{}").getBytes());
                out.closeEntry();
            }
        }
    }
}
