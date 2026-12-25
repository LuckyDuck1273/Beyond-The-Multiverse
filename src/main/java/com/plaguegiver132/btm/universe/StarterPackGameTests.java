package com.plaguegiver132.btm.universe;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.Power;
import com.plaguegiver132.btm.power.Quest;
import com.plaguegiver132.btm.power.Quests;
import com.plaguegiver132.btm.power.SkillTree;
import com.plaguegiver132.btm.power.SkillTrees;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** examples/starter_pack, which build.gradle copies into the GameTest world's datapacks folder. */
@GameTestHolder(BeyondTheMultiverse.MODID)
@PrefixGameTestTemplate(false)
public class StarterPackGameTests {
    private static final ResourceLocation MY_UNIVERSE = ResourceLocation.fromNamespaceAndPath("mypack", "my_universe");
    private static final ResourceLocation MY_PLANET = ResourceLocation.fromNamespaceAndPath("mypack", "my_planet");
    private static final ResourceLocation MY_POWER = ResourceLocation.fromNamespaceAndPath("mypack", "my_power");

    @GameTest(template = "empty")
    public static void starterPackLoads(GameTestHelper helper) throws IOException {
        MinecraftServer server = helper.getLevel().getServer();
        Universe universe = server.registryAccess().registryOrThrow(BtmRegistries.UNIVERSE).get(MY_UNIVERSE);
        helper.assertTrue(universe != null && universe.dimensions().equals(List.of(ResourceKey.create(Registries.DIMENSION, MY_PLANET)))
                && universe.powers().equals(List.of(MY_POWER)), "universe: " + universe);
        Planet planet = server.registryAccess().registryOrThrow(BtmRegistries.PLANET).get(MY_PLANET);
        helper.assertTrue(planet != null && planet.breathable(), "planet: " + planet);
        Power power = server.registryAccess().registryOrThrow(BtmRegistries.POWER).get(MY_POWER);
        helper.assertTrue(power != null && power.unlock().isEmpty() && power.allAbilities().size() == 3, "power: " + power);
        // Both are keyed by the power they belong to.
        SkillTree tree = SkillTrees.get(MY_POWER).orElse(null);
        helper.assertTrue(tree != null && tree.mastery().isPresent(), "skill tree: " + tree);
        Quest quest = Quests.get(MY_POWER).orElse(null);
        helper.assertTrue(quest != null && quest.steps().size() == 2, "quest: " + quest);

        List<String> keys = new ArrayList<>(List.of(universe.name(), power.name()));
        planet.name().ifPresent(keys::add);
        planet.description().ifPresent(keys::add);
        power.description().ifPresent(keys::add);
        power.hint().ifPresent(keys::add);
        quest.steps().forEach(step -> keys.add(step.text()));
        tree.nodes().forEach(node -> {
            node.name().ifPresent(keys::add);
            node.description().ifPresent(keys::add);
        });
        JsonObject lang;
        try (Reader reader = Files.newBufferedReader(server.getWorldPath(LevelResource.DATAPACK_DIR)
                .resolve("starter_pack/assets/mypack/lang/en_us.json"))) {
            lang = GsonHelper.parse(reader);
        }
        keys.removeIf(lang::has);
        helper.assertTrue(keys.isEmpty(), "missing from en_us.json: " + keys);
        helper.succeed();
    }
}
