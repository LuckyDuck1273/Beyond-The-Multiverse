package com.plaguegiver132.btm.power;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.ability.Settings;

import net.minecraft.advancements.Criterion;
import net.minecraft.network.chat.Component;

/** A quest from data/&lt;ns&gt;/btm/quest/&lt;path&gt;.json: steps done in order, the last of which unlocks the power with the file's id. */
public record Quest(List<Step> steps) {
    public static final Codec<Quest> CODEC = RecordCodecBuilder.create(i -> i.group(
            Step.CODEC.listOf().validate(steps -> steps.isEmpty() || steps.size() > 32
                    ? DataResult.error(() -> "a quest needs 1 to 32 steps, got " + steps.size())
                    : DataResult.success(steps)).fieldOf("steps").forGetter(Quest::steps)
    ).apply(i, Quest::new));

    public Quest {
        steps = List.copyOf(steps);
    }

    /** {@code text} is a translation key; {@code criterion}, an advancement criterion, has to be met {@code count} times. */
    public record Step(String text, int count, Criterion<?> criterion) {
        public static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("text").forGetter(Step::text),
                Settings.intSetting("count", 1, 10_000, 1).forGetter(Step::count),
                Criterion.CODEC.fieldOf("criterion").forGetter(Step::criterion)
        ).apply(i, Step::new));

        public Component displayText() {
            return Component.translatable(text);
        }
    }
}
