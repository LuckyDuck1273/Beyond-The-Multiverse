package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import com.plaguegiver132.btm.Config;
import com.plaguegiver132.btm.network.PowerSyncPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.PowerSyncPayload.CodexView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;
import com.plaguegiver132.btm.network.PowerSyncPayload.SetView;
import com.plaguegiver132.btm.network.PowerSyncPayload.UniverseView;
import com.plaguegiver132.btm.travel.TravelService;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.universe.Universe;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Server-side player power data: unlocking, revoking, equipping, switching the selected power and set. */
public final class PowerService {
    private PowerService() {}

    static Registry<Power> powers(ServerPlayer player) {
        return player.server.registryAccess().registryOrThrow(BtmRegistries.POWER);
    }

    /**
     * The stored data with slots resized to {@code powerSlots}, slots holding a locked or missing power emptied, each
     * slot's set clamped to its power's sets, and the selection moved to a filled slot if it is not on one.
     */
    public static PlayerPowers get(ServerPlayer player) {
        return normalise(player.getData(PowerAttachments.POWERS), powers(player));
    }

    private static PlayerPowers normalise(PlayerPowers stored, Registry<Power> registry) {
        List<Optional<ResourceLocation>> slots = new ArrayList<>();
        List<Integer> sets = new ArrayList<>();
        for (int i = 0; i < Config.POWER_SLOTS.get(); i++) {
            Optional<ResourceLocation> slot = (i < stored.slots().size() ? stored.slots().get(i) : Optional.<ResourceLocation>empty())
                    .filter(id -> stored.unlocked().contains(id) && registry.containsKey(id));
            slots.add(slot);
            int set = i < stored.sets().size() ? stored.sets().get(i) : 0;
            int count = slot.map(id -> registry.get(id).sets().size()).orElse(1);
            sets.add(set >= 0 && set < count ? set : 0);
        }
        int selected = stored.selected();
        if (selected < 0 || selected >= slots.size() || slots.get(selected).isEmpty()) {
            int first = 0;
            while (first < slots.size() && slots.get(first).isEmpty()) first++;
            selected = first < slots.size() ? first : 0;
        }
        return new PlayerPowers(stored.unlocked(), slots, selected, sets);
    }

    public static boolean unlock(ServerPlayer player, ResourceKey<Power> key) {
        Power power = powers(player).get(key);
        PlayerPowers current = get(player);
        if (power == null || current.unlocked().contains(key.location())) return false;
        Set<ResourceLocation> unlocked = new HashSet<>(current.unlocked());
        unlocked.add(key.location());
        List<Optional<ResourceLocation>> slots = new ArrayList<>(current.slots());
        List<Integer> sets = new ArrayList<>(current.sets());
        int empty = slots.indexOf(Optional.empty());
        if (empty >= 0) {
            slots.set(empty, Optional.of(key.location()));
            sets.set(empty, 0);
        }
        // Normalising moves the selection onto it if no slot was filled before.
        player.setData(PowerAttachments.POWERS, new PlayerPowers(unlocked, slots, current.selected(), sets));
        player.displayClientMessage(Component.translatable("message.btm.power_unlocked", power.displayName(), Component.keybind("key.btm.open_powers")), false);
        changed(player);
        return true;
    }

    /** Unequips and removes the power, and revokes its unlock advancement so it can be earned again. */
    public static boolean revoke(ServerPlayer player, ResourceKey<Power> key) {
        PlayerPowers current = get(player);
        if (!current.unlocked().contains(key.location())) return false;
        Set<ResourceLocation> unlocked = new HashSet<>(current.unlocked());
        unlocked.remove(key.location());
        List<Optional<ResourceLocation>> slots = current.slots().stream()
                .map(slot -> slot.filter(id -> !id.equals(key.location()))).toList();
        player.setData(PowerAttachments.POWERS, new PlayerPowers(unlocked, slots, current.selected(), current.sets()));
        Power power = powers(player).get(key);
        // An advancement that is also a planet lock stays earned; the power then comes back at next login (onLogin reconciles).
        AdvancementHolder advancement = Optional.ofNullable(power).flatMap(Power::unlock)
                .filter(id -> player.server.registryAccess().registryOrThrow(BtmRegistries.PLANET).stream()
                        .noneMatch(planet -> planet.lock().equals(Optional.of(id))))
                .map(player.server.getAdvancements()::get).orElse(null);
        if (advancement != null) {
            for (String criterion : player.getAdvancements().getOrStartProgress(advancement).getCompletedCriteria()) {
                player.getAdvancements().revoke(advancement, criterion);
            }
        }
        changed(player);
        return true;
    }

    /** Null on success, otherwise the refusal to show. Equipping a power held by another slot empties that slot. */
    public static Component equip(ServerPlayer player, int slot, Optional<ResourceKey<Power>> key) {
        PlayerPowers current = get(player);
        if (slot < 0 || slot >= current.slots().size()
                || key.isPresent() && (!current.unlocked().contains(key.get().location()) || !powers(player).containsKey(key.get()))) {
            return Component.translatable("message.btm.power_unavailable");
        }
        if (TravelService.inCombat(player)) return Component.translatable("message.btm.power_in_combat");
        Optional<ResourceLocation> id = key.map(ResourceKey::location);
        List<Optional<ResourceLocation>> slots = new ArrayList<>(current.slots().stream()
                .map(s -> id.isPresent() && s.equals(id) ? Optional.<ResourceLocation>empty() : s).toList());
        slots.set(slot, id);
        List<Integer> sets = new ArrayList<>(current.sets());
        // A power moved from another slot keeps its set, and the selection follows it if it was the selected one.
        int from = id.isPresent() ? current.slots().indexOf(id) : -1;
        int selected = current.selected();
        if (from >= 0 && from != slot) {
            sets.set(slot, current.sets().get(from));
            if (from == selected) selected = slot;
        } else if (from < 0) {
            sets.set(slot, 0);
        }
        player.setData(PowerAttachments.POWERS, new PlayerPowers(current.unlocked(), slots, selected, sets));
        changed(player);
        return null;
    }

    /** Selects the next filled power slot (wrapping), keeping each power's set; allowed in combat. False if nothing is equipped. */
    public static boolean switchPower(ServerPlayer player) {
        PlayerPowers current = get(player);
        int n = current.slots().size();
        for (int step = 1; step <= n; step++) {
            int slot = (current.selected() + step) % n;
            if (current.slots().get(slot).isEmpty()) continue;
            select(player, new PlayerPowers(current.unlocked(), current.slots(), slot, current.sets()));
            return true;
        }
        return false;
    }

    /** Selects the selected power's next ability set (wrapping); allowed in combat. False for no power or a one-set power. */
    public static boolean switchSet(ServerPlayer player) {
        PlayerPowers current = get(player);
        Power power = current.selectedPower().map(powers(player)::get).orElse(null);
        if (power == null || power.sets().size() < 2) return false;
        List<Integer> sets = new ArrayList<>(current.sets());
        sets.set(current.selected(), (current.selectedSet() + 1) % power.sets().size());
        select(player, new PlayerPowers(current.unlocked(), current.slots(), current.selected(), sets));
        return true;
    }

    /** Stores a new selection, syncs it and names it on the action bar ("Power — Set", or just the power for an unnamed set). */
    private static void select(ServerPlayer player, PlayerPowers data) {
        player.setData(PowerAttachments.POWERS, data);
        sync(player); // passives cover every set of every equipped power, so they need no refresh
        Power power = powers(player).get(data.selectedPower().orElseThrow());
        Component name = power.sets().get(data.selectedSet()).displayName()
                .<Component>map(set -> Component.translatable("message.btm.power_selected", power.displayName(), set))
                .orElse(power.displayName());
        player.displayClientMessage(name, true);
    }

    /** Called after every change to a player's powers: renews quests, reconciles skill trees, drops the effective powers cache, stores the normalised data, refreshes passives, syncs the client. */
    public static void changed(ServerPlayer player) {
        if (QuestService.renew(player)) return; // it unlocked a power, which ran all of this
        SkillService.reconcile(player);
        SkillService.invalidate(player);
        player.setData(PowerAttachments.POWERS, get(player));
        PassiveAbilities.refresh(player);
        sync(player);
    }

    /**
     * Sends the player their slots, unlocked powers' display data (effective abilities, locks, mastery, skill tree),
     * every power for the codex, and the power counts of universes that list any.
     */
    public static void sync(ServerPlayer player) {
        Registry<Power> registry = powers(player);
        PlayerPowers data = get(player);
        List<PowerView> unlocked = data.unlocked().stream().sorted().filter(registry::containsKey).map(id -> {
            EffectivePower effective = SkillService.effective(player, id);
            Power power = effective.power();
            return new PowerView(id, power.displayName(), power.displayDescription(), power.icon(), IntStream.range(0, power.sets().size()).mapToObj(s -> {
                AbilitySet set = power.sets().get(s);
                return new SetView(set.displayName(), IntStream.range(0, set.abilities().size()).mapToObj(i -> {
                    Ability ability = set.abilities().get(i);
                    return new AbilityView(ability.describe(), set.icon(i), ability.active(), effective.locked(s, i));
                }).toList());
            }).toList(), SkillService.masteryView(player, id), SkillService.treeView(player, id));
        }).toList();
        List<CodexView> codex = registry.keySet().stream().sorted().map(id -> {
            Power power = registry.get(id);
            Component hint = power.hint().<Component>map(Component::translatable)
                    .or(() -> power.unlock().map(player.server.getAdvancements()::get).flatMap(a -> a.value().display()).map(DisplayInfo::getDescription))
                    .orElse(Component.translatable("screen.btm.codex.hidden"));
            return new CodexView(id, power.displayName(), power.icon(), hint, power.sets().stream().mapToInt(set -> set.abilities().size()).sum(),
                    data.unlocked().contains(id), QuestService.view(player, id));
        }).toList();
        Registry<Universe> universeRegistry = player.server.registryAccess().registryOrThrow(BtmRegistries.UNIVERSE);
        List<UniverseView> universes = UniverseIndexHolder.get().universes().stream().map(key -> {
            Universe universe = universeRegistry.getOrThrow(key);
            int[] count = universeCount(player, universe);
            return new UniverseView(Component.translatable(universe.name()), count[0], count[1]);
        }).filter(u -> u.total() > 0).toList();
        PacketDistributor.sendToPlayer(player, new PowerSyncPayload(data.slots(), data.selected(), data.sets(), unlocked, codex, universes));
    }

    // Progress, not AdvancementEarnEvent: NeoForge fires that one only for advancements with a display block.
    public static void onAdvancementProgress(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getProgressType() != AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                || !event.getAdvancementProgress().isDone()) return;
        ResourceLocation earned = event.getAdvancement().id();
        for (Map.Entry<ResourceKey<Power>, Power> e : powers(player).entrySet()) {
            if (e.getValue().unlock().equals(Optional.of(earned))) unlock(player, e.getKey());
        }
    }

    /** Unlocks every power whose advancement is already done (packs added after it was earned). */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (Map.Entry<ResourceKey<Power>, Power> e : powers(player).entrySet()) {
            AdvancementHolder advancement = e.getValue().unlock().map(player.server.getAdvancements()::get).orElse(null);
            if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) unlock(player, e.getKey());
        }
        changed(player);
        PassiveAbilities.clearOrphanedFlight(player);
    }

    /** {@code {found, total}} over the universe's listed powers that exist. */
    public static int[] universeCount(ServerPlayer player, Universe universe) {
        Registry<Power> registry = powers(player);
        Set<ResourceLocation> unlocked = get(player).unlocked();
        int found = 0, total = 0;
        for (ResourceLocation id : universe.powers()) {
            if (!registry.containsKey(id)) continue;
            total++;
            if (unlocked.contains(id)) found++;
        }
        return new int[] {found, total};
    }
}
