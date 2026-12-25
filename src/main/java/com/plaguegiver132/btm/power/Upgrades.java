package com.plaguegiver132.btm.power;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.common.primitives.Ints;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

/** Skill-tree upgrade math on an ability's encoded JSON settings. */
final class Upgrades {
    private Upgrades() {}

    /**
     * Each upgraded setting becomes (value + every add) × every multiply; a setting that was an int stays an int, rounded
     * to nearest. Works on a copy: {@code ability} is never changed.
     */
    static DataResult<JsonObject> apply(JsonObject ability, List<SkillTree.Upgrade> upgrades) {
        Map<String, double[]> changes = new LinkedHashMap<>(); // setting -> {sum of adds, product of multiplies}
        for (SkillTree.Upgrade u : upgrades) {
            double[] c = changes.computeIfAbsent(u.setting(), s -> new double[] {0, 1});
            c[0] += u.add().orElse(0.0);
            c[1] *= u.multiply().orElse(1.0);
        }
        JsonObject out = ability.deepCopy();
        for (Map.Entry<String, double[]> e : changes.entrySet()) {
            String name = e.getKey();
            JsonElement old = out.get(name);
            if (old == null) return DataResult.error(() -> "setting \"" + name + "\" is missing");
            if (!old.isJsonPrimitive() || !old.getAsJsonPrimitive().isNumber())
                return DataResult.error(() -> "setting \"" + name + "\" is not a number: " + old);
            Number n = old.getAsNumber();
            double value = (n.doubleValue() + e.getValue()[0]) * e.getValue()[1];
            if (n instanceof Integer || n instanceof Long) out.addProperty(name, Ints.saturatedCast(Math.round(value)));
            else out.addProperty(name, value);
        }
        return DataResult.success(out);
    }
}
