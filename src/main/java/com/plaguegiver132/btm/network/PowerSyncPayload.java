package com.plaguegiver132.btm.network;

import java.util.List;
import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/**
 * Server to client: the player's equipped power slots, the selected slot, each slot's selected set, unlocked powers'
 * display data (effective abilities, mastery, skill tree), every power for the codex, and per-universe power counts.
 */
public record PowerSyncPayload(List<Optional<ResourceLocation>> equipped, int selected, List<Integer> sets, List<PowerView> unlocked,
                               List<CodexView> codex, List<UniverseView> universes) implements CustomPacketPayload {
    public static final Type<PowerSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "power_sync"));

    /**
     * One ability as the HUD and Powers screen show it; {@code icon} may be missing on the client (then the power's icon is
     * used). {@code locked}: an unbought unlock node still locks it.
     */
    public record AbilityView(Component description, ResourceLocation icon, boolean active, boolean locked) {
        public static final StreamCodec<RegistryFriendlyByteBuf, AbilityView> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC, AbilityView::description,
                ResourceLocation.STREAM_CODEC, AbilityView::icon,
                ByteBufCodecs.BOOL, AbilityView::active,
                ByteBufCodecs.BOOL, AbilityView::locked,
                AbilityView::new);
    }

    public record SetView(Optional<Component> name, List<AbilityView> abilities) {
        public static final StreamCodec<RegistryFriendlyByteBuf, SetView> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC, SetView::name,
                AbilityView.STREAM_CODEC.apply(ByteBufCodecs.list()), SetView::abilities,
                SetView::new);
    }

    /** One skill tree node; {@code condition} is the advancement's title, {@code conditionMet} is true without one. */
    public record NodeView(String id, Component name, Component effect, ResourceLocation icon, int x, int y, List<String> requires,
                           int cost, int mastery, Optional<Component> condition, boolean conditionMet, boolean owned) {
        public static final StreamCodec<RegistryFriendlyByteBuf, NodeView> STREAM_CODEC = StreamCodec.of((buf, n) -> {
            ByteBufCodecs.STRING_UTF8.encode(buf, n.id);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, n.name);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, n.effect);
            ResourceLocation.STREAM_CODEC.encode(buf, n.icon);
            ByteBufCodecs.VAR_INT.encode(buf, n.x);
            ByteBufCodecs.VAR_INT.encode(buf, n.y);
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, n.requires);
            ByteBufCodecs.VAR_INT.encode(buf, n.cost);
            ByteBufCodecs.VAR_INT.encode(buf, n.mastery);
            ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(buf, n.condition);
            ByteBufCodecs.BOOL.encode(buf, n.conditionMet);
            ByteBufCodecs.BOOL.encode(buf, n.owned);
        }, buf -> new NodeView(ByteBufCodecs.STRING_UTF8.decode(buf), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf),
                ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), ResourceLocation.STREAM_CODEC.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(buf),
                ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.BOOL.decode(buf)));
    }

    /** {@code xp} into the current level; {@code next} is the XP the next level needs, 0 at max level. */
    public record MasteryView(int level, int maxLevel, long xp, long next) {
        public static final StreamCodec<RegistryFriendlyByteBuf, MasteryView> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, MasteryView::level,
                ByteBufCodecs.VAR_INT, MasteryView::maxLevel,
                ByteBufCodecs.VAR_LONG, MasteryView::xp,
                ByteBufCodecs.VAR_LONG, MasteryView::next,
                MasteryView::new);
    }

    /** {@code points}: available skill points (0 in an XP levels tree). */
    public record TreeView(boolean xpLevels, int points, List<NodeView> nodes) {
        public static final StreamCodec<RegistryFriendlyByteBuf, TreeView> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, TreeView::xpLevels,
                ByteBufCodecs.VAR_INT, TreeView::points,
                NodeView.STREAM_CODEC.apply(ByteBufCodecs.list()), TreeView::nodes,
                TreeView::new);
    }

    /** One unlocked power as the Powers screen shows it; Components are built on the server. */
    public record PowerView(ResourceLocation id, Component name, Optional<Component> description, ResourceLocation icon, List<SetView> sets,
                            Optional<MasteryView> mastery, Optional<TreeView> tree) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PowerView> STREAM_CODEC = NeoForgeStreamCodecs.composite(
                ResourceLocation.STREAM_CODEC, PowerView::id,
                ComponentSerialization.TRUSTED_STREAM_CODEC, PowerView::name,
                ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC, PowerView::description,
                ResourceLocation.STREAM_CODEC, PowerView::icon,
                SetView.STREAM_CODEC.apply(ByteBufCodecs.list()), PowerView::sets,
                MasteryView.STREAM_CODEC.apply(ByteBufCodecs::optional), PowerView::mastery,
                TreeView.STREAM_CODEC.apply(ByteBufCodecs::optional), PowerView::tree,
                PowerView::new);
    }

    /** A locked power's quest: the finished {@code steps} and, last, the current one with its count, out of {@code total} steps. */
    public record QuestView(List<Component> steps, int total, int count, int needed) {
        public static final StreamCodec<RegistryFriendlyByteBuf, QuestView> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list()), QuestView::steps,
                ByteBufCodecs.VAR_INT, QuestView::total,
                ByteBufCodecs.VAR_INT, QuestView::count,
                ByteBufCodecs.VAR_INT, QuestView::needed,
                QuestView::new);
    }

    /** Every power, unlocked or not; {@code hint} says how to unlock it, {@code abilities} how many every set has together (the lines the unlocked view lists). */
    public record CodexView(ResourceLocation id, Component name, ResourceLocation icon, Component hint, int abilities, boolean unlocked,
                            Optional<QuestView> quest) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CodexView> STREAM_CODEC = NeoForgeStreamCodecs.composite(
                ResourceLocation.STREAM_CODEC, CodexView::id,
                ComponentSerialization.TRUSTED_STREAM_CODEC, CodexView::name,
                ResourceLocation.STREAM_CODEC, CodexView::icon,
                ComponentSerialization.TRUSTED_STREAM_CODEC, CodexView::hint,
                ByteBufCodecs.VAR_INT, CodexView::abilities,
                ByteBufCodecs.BOOL, CodexView::unlocked,
                QuestView.STREAM_CODEC.apply(ByteBufCodecs::optional), CodexView::quest,
                CodexView::new);
    }

    /** A universe listing at least one existing power. */
    public record UniverseView(Component name, int found, int total) {
        public static final StreamCodec<RegistryFriendlyByteBuf, UniverseView> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC, UniverseView::name,
                ByteBufCodecs.VAR_INT, UniverseView::found,
                ByteBufCodecs.VAR_INT, UniverseView::total,
                UniverseView::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, PowerSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs::optional).apply(ByteBufCodecs.list()), PowerSyncPayload::equipped,
            ByteBufCodecs.VAR_INT, PowerSyncPayload::selected,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), PowerSyncPayload::sets,
            PowerView.STREAM_CODEC.apply(ByteBufCodecs.list()), PowerSyncPayload::unlocked,
            CodexView.STREAM_CODEC.apply(ByteBufCodecs.list()), PowerSyncPayload::codex,
            UniverseView.STREAM_CODEC.apply(ByteBufCodecs.list()), PowerSyncPayload::universes,
            PowerSyncPayload::new);

    /** Powers unlocked, out of {@link #total}. */
    public int found() {
        return (int) codex.stream().filter(CodexView::unlocked).count();
    }

    /** All powers. */
    public int total() {
        return codex.size();
    }

    /** Power slots the player has. */
    public int slots() {
        return equipped.size();
    }

    @Override
    public Type<PowerSyncPayload> type() {
        return TYPE;
    }
}
