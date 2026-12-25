package com.plaguegiver132.btm.power;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** How far a player is in one power's quest: the current step's index and how often its criterion was met. */
public record QuestProgress(int step, int count) {
    public static final QuestProgress EMPTY = new QuestProgress(0, 0);

    public static final Codec<QuestProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.lenientOptionalFieldOf("step", 0).forGetter(QuestProgress::step),
            Codec.INT.lenientOptionalFieldOf("count", 0).forGetter(QuestProgress::count)
    ).apply(i, QuestProgress::new));

    public QuestProgress {
        step = Math.max(0, step);
        count = Math.max(0, count);
    }
}
