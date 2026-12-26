package com.plaguegiver132.btm.power;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class PowerAttachments {
    public static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BeyondTheMultiverse.MODID);

    public static final Supplier<AttachmentType<PlayerPowers>> POWERS = TYPES.register("powers",
            () -> AttachmentType.builder(() -> PlayerPowers.EMPTY).serialize(PlayerPowers.CODEC).copyOnDeath().build());

    /** Power id → skill tree progress; kept even when the power or its tree is gone. */
    public static final Supplier<AttachmentType<Map<ResourceLocation, SkillProgress>>> SKILLS = TYPES.register("skills",
            () -> AttachmentType.<Map<ResourceLocation, SkillProgress>>builder(() -> Map.of())
                    .serialize(Codec.unboundedMap(ResourceLocation.CODEC, SkillProgress.CODEC)).copyOnDeath().build());

    /** Power id → progress in its quest; dropped when the power is unlocked, kept when the power or its quest is gone. */
    public static final Supplier<AttachmentType<Map<ResourceLocation, QuestProgress>>> QUESTS = TYPES.register("quests",
            () -> AttachmentType.<Map<ResourceLocation, QuestProgress>>builder(() -> Map.of())
                    .serialize(Codec.unboundedMap(ResourceLocation.CODEC, QuestProgress.CODEC)).copyOnDeath().build());

    /** {@code "<power id>#<ability index>"} → server game tick when ready again. Not saved. */
    public static final Supplier<AttachmentType<Map<String, Long>>> COOLDOWNS = TYPES.register("power_cooldowns",
            () -> AttachmentType.<Map<String, Long>>builder(() -> new HashMap<>()).build());

    /** Power id → {@link SkillService#effective} cache; cleared by {@link SkillService#invalidate}. Not saved. */
    public static final Supplier<AttachmentType<Map<ResourceLocation, EffectivePower>>> EFFECTIVE = TYPES.register("effective_powers",
            () -> AttachmentType.<Map<ResourceLocation, EffectivePower>>builder(() -> new HashMap<>()).build());

    /** Modifier id → ability whose passive was last applied, so {@code PassiveAbilities.refresh} can remove it. Not saved. */
    public static final Supplier<AttachmentType<Map<ResourceLocation, Ability>>> APPLIED_PASSIVES = TYPES.register("applied_passives",
            () -> AttachmentType.<Map<ResourceLocation, Ability>>builder(() -> new LinkedHashMap<>()).build());

    /** On any living entity: the power ability that last hit it, for kill credit. Not saved; no default, so read it with {@code getExistingDataOrNull}. */
    public static final Supplier<AttachmentType<PowerCredit.LastCredit>> LAST_CREDIT = TYPES.register("last_credit",
            () -> AttachmentType.<PowerCredit.LastCredit>builder(() -> null).build());

    /** On a summoned mob and what it shoots. Saved only as a mark, without its caster, so that it is refused when it loads again; read it like LAST_CREDIT. */
    public static final Supplier<AttachmentType<Summons.Summon>> SUMMON = TYPES.register("summon",
            () -> AttachmentType.<Summons.Summon>builder(() -> null).serialize(Codec.BOOL.xmap(b -> Summons.STALE, s -> true)).build());

    /** Power id → seconds equipped towards the next minute of time XP. Not saved: a partial minute is lost on relog. */
    public static final Supplier<AttachmentType<Map<ResourceLocation, Integer>>> EQUIPPED_SECONDS = TYPES.register("equipped_seconds",
            () -> AttachmentType.<Map<ResourceLocation, Integer>>builder(() -> new HashMap<>()).build());

    /** True when mastery XP changed without a level up, or a quest count without finishing the step: the player's next once-a-second tick sends one sync. Not saved. */
    public static final Supplier<AttachmentType<Boolean>> SYNC_DUE = TYPES.register("sync_due",
            () -> AttachmentType.builder(() -> false).build());

    /** True while the player holds the Portal Device up, for players who come into view later. Not saved. */
    public static final Supplier<AttachmentType<Boolean>> DEVICE_RAISED = TYPES.register("device_raised",
            () -> AttachmentType.builder(() -> false).build());

    private PowerAttachments() {}
}
