package com.plaguegiver132.btm.power;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.network.PowerSyncPayload.QuestView;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

/**
 * Server-side quest progress. The current step of each quest is an advancement holder that is in no advancement manager;
 * only its criterion is listened to, and each time it is met the progress event counts it and revokes it again.
 */
public final class QuestService {
    private static final String CRITERION = "step";
    /** No file can have an empty folder name, so these ids never match a real advancement's. */
    private static final String ID_PREFIX = "quest//";
    /** The steps listened to, per power. Keyed like the triggers' own listeners, which outlive a respawn's new player. */
    private static final Map<PlayerAdvancements, Map<ResourceLocation, AdvancementHolder>> LISTENING = new WeakHashMap<>();

    private QuestService() {}

    public static QuestProgress progress(ServerPlayer player, ResourceLocation power) {
        return player.getData(PowerAttachments.QUESTS).getOrDefault(power, QuestProgress.EMPTY);
    }

    /** Null drops the progress. */
    static void set(ServerPlayer player, ResourceLocation power, QuestProgress progress) {
        Map<ResourceLocation, QuestProgress> all = new HashMap<>(player.getData(PowerAttachments.QUESTS));
        if (progress == null) all.remove(power);
        else all.put(power, progress);
        player.setData(PowerAttachments.QUESTS, Map.copyOf(all));
    }

    /**
     * Drops the progress of unlocked powers, fits saved progress to edited quests and listens to exactly the current step
     * of every quest whose power is locked. True if that finished a quest: its unlock has then run {@link PowerService#changed}.
     */
    static boolean renew(ServerPlayer player) {
        Set<ResourceLocation> unlocked = PowerService.get(player).unlocked();
        for (ResourceLocation power : player.getData(PowerAttachments.QUESTS).keySet()) {
            if (unlocked.contains(power)) set(player, power, null);
        }
        Map<ResourceLocation, AdvancementHolder> current = new HashMap<>();
        for (Map.Entry<ResourceLocation, Quest> e : Quests.all().entrySet()) {
            ResourceLocation power = e.getKey();
            if (unlocked.contains(power)) continue;
            List<Quest.Step> steps = e.getValue().steps();
            QuestProgress p = progress(player, power);
            if (p.step() < steps.size() && p.count() >= steps.get(p.step()).count()) {
                p = new QuestProgress(p.step() + 1, 0);
                set(player, power, p);
            }
            if (p.step() < steps.size()) current.put(power, holder(power, p.step(), steps.get(p.step()).criterion()));
            else if (PowerService.unlock(player, ResourceKey.create(BtmRegistries.POWER, power))) return true;
        }
        PlayerAdvancements advancements = player.getAdvancements();
        Map<ResourceLocation, AdvancementHolder> old = LISTENING.put(advancements, current);
        if (old != null) old.values().forEach(holder -> stop(advancements, holder));
        current.values().forEach(holder -> listen(advancements, holder, holder.value().criteria().get(CRITERION)));
        return false;
    }

    private static AdvancementHolder holder(ResourceLocation power, int step, Criterion<?> criterion) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID,
                ID_PREFIX + power.getNamespace() + "/" + power.getPath() + "/" + step);
        return new AdvancementHolder(id, new Advancement(Optional.empty(), Optional.empty(), AdvancementRewards.EMPTY,
                Map.of(CRITERION, criterion), AdvancementRequirements.allOf(List.of(CRITERION)), false));
    }

    private static <T extends CriterionTriggerInstance> void listen(PlayerAdvancements advancements, AdvancementHolder holder, Criterion<T> criterion) {
        criterion.trigger().addPlayerListener(advancements, new CriterionTrigger.Listener<>(criterion.triggerInstance(), holder, CRITERION));
    }

    private static void stop(PlayerAdvancements advancements, AdvancementHolder holder) {
        stop(advancements, holder, holder.value().criteria().get(CRITERION));
    }

    private static <T extends CriterionTriggerInstance> void stop(PlayerAdvancements advancements, AdvancementHolder holder, Criterion<T> criterion) {
        criterion.trigger().removePlayerListener(advancements, new CriterionTrigger.Listener<>(criterion.triggerInstance(), holder, CRITERION));
    }

    public static void onAdvancementProgress(AdvancementEvent.AdvancementProgressEvent event) {
        AdvancementHolder holder = event.getAdvancement();
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getProgressType() != AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                || !holder.id().getNamespace().equals(BeyondTheMultiverse.MODID) || !holder.id().getPath().startsWith(ID_PREFIX)) return;
        // Revoking listens again at once, so several in one tick all count.
        player.getAdvancements().revoke(holder, CRITERION);
        Optional<ResourceLocation> power = LISTENING.getOrDefault(player.getAdvancements(), Map.of()).entrySet().stream()
                .filter(e -> e.getValue().equals(holder)).map(Map.Entry::getKey).findFirst();
        // A trigger collects its listeners before running them: an earlier one may just have ended this step.
        if (power.isEmpty()) stop(player.getAdvancements(), holder);
        else count(player, power.get(), 1);
    }

    /** Adds to the current step's count, finishing the step (and with the last one the quest) at its needed count. False without a running quest. */
    private static boolean count(ServerPlayer player, ResourceLocation power, int amount) {
        Quest quest = Quests.get(power).orElse(null);
        QuestProgress p = progress(player, power);
        if (quest == null || p.step() >= quest.steps().size() || PowerService.get(player).unlocked().contains(power)) return false;
        Quest.Step step = quest.steps().get(p.step());
        int count = Math.min(step.count(), p.count() + amount);
        Component name = PowerService.powers(player).get(power).displayName();
        player.displayClientMessage(Component.translatable("message.btm.quest.progress", name, step.displayText(), count, step.count()), true);
        if (count < step.count()) {
            set(player, power, new QuestProgress(p.step(), count));
            player.setData(PowerAttachments.SYNC_DUE, true);
            return true;
        }
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.8f);
        int next = p.step() + 1;
        if (next == quest.steps().size()) return PowerService.unlock(player, ResourceKey.create(BtmRegistries.POWER, power));
        set(player, power, new QuestProgress(next, 0));
        player.displayClientMessage(Component.translatable("message.btm.quest.next", name, quest.steps().get(next).displayText()), false);
        PowerService.changed(player);
        return true;
    }

    /** Finishes the current step. False without a running quest. */
    public static boolean skip(ServerPlayer player, ResourceKey<Power> power) {
        return count(player, power.location(), 10_000);
    }

    /** Back to the first step. False if there is no progress. */
    public static boolean reset(ServerPlayer player, ResourceKey<Power> power) {
        if (!player.getData(PowerAttachments.QUESTS).containsKey(power.location())) return false;
        set(player, power.location(), null);
        PowerService.changed(player);
        return true;
    }

    /** A locked power's quest for the codex: the steps up to the current one. */
    static Optional<QuestView> view(ServerPlayer player, ResourceLocation power) {
        QuestProgress p = progress(player, power);
        return Quests.get(power).filter(quest -> p.step() < quest.steps().size() && !PowerService.get(player).unlocked().contains(power))
                .map(quest -> new QuestView(quest.steps().subList(0, p.step() + 1).stream().map(Quest.Step::displayText).toList(),
                        quest.steps().size(), p.count(), quest.steps().get(p.step()).count()));
    }
}
