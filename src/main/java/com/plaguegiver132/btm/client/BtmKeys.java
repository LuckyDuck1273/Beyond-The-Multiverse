package com.plaguegiver132.btm.client;

import org.lwjgl.glfw.GLFW;

import com.plaguegiver132.btm.client.power.ClientPowers;
import com.plaguegiver132.btm.client.power.PowersScreen;
import com.plaguegiver132.btm.device.DeviceAccess;
import com.plaguegiver132.btm.network.OpenDeviceRequestPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.SwitchPowerPayload;
import com.plaguegiver132.btm.network.UsePowerPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class BtmKeys {
    private static final String CATEGORY = "key.categories.btm";
    /** Opens a worn (Curios Wrist slot) or held Portal Device. */
    public static final KeyMapping OPEN_DEVICE = new KeyMapping("key.btm.open_device", GLFW.GLFW_KEY_V, CATEGORY);
    /** Use ability slot i of the selected power's set. Defaults R, B, Z, N, M (not G: Curios opens its inventory with G). */
    public static final KeyMapping[] USE_ABILITY = new KeyMapping[5];
    public static final KeyMapping SWITCH_POWER = new KeyMapping("key.btm.switch_power", GLFW.GLFW_KEY_Y, CATEGORY);
    public static final KeyMapping SWITCH_SET = new KeyMapping("key.btm.switch_ability_set", GLFW.GLFW_KEY_H, CATEGORY);
    public static final KeyMapping OPEN_POWERS = new KeyMapping("key.btm.open_powers", GLFW.GLFW_KEY_K, CATEGORY);

    static {
        int[] defaults = {GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_M};
        for (int i = 0; i < USE_ABILITY.length; i++) USE_ABILITY[i] = new KeyMapping("key.btm.use_ability_" + (i + 1), defaults[i], CATEGORY);
    }

    /** USE_ABILITY, then SWITCH_POWER and SWITCH_SET: the keys that act once per press. */
    private static final KeyMapping[] PRESS_KEYS = {USE_ABILITY[0], USE_ABILITY[1], USE_ABILITY[2], USE_ABILITY[3], USE_ABILITY[4], SWITCH_POWER, SWITCH_SET};
    private static final boolean[] wasDown = new boolean[PRESS_KEYS.length];

    private BtmKeys() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_DEVICE);
        for (KeyMapping key : USE_ABILITY) event.register(key);
        event.register(SWITCH_POWER);
        event.register(SWITCH_SET);
        event.register(OPEN_POWERS);
    }

    /** Client tick. The server checks everything again; these checks only save pointless requests. */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        boolean free = minecraft.screen == null && minecraft.player != null;
        while (OPEN_DEVICE.consumeClick()) {
            if (free && DeviceAccess.find(minecraft.player).isPresent()) {
                PacketDistributor.sendToServer(new OpenDeviceRequestPayload());
            }
        }
        for (int i = 0; i < PRESS_KEYS.length; i++) {
            boolean clicked = false;
            while (PRESS_KEYS[i].consumeClick()) clicked = true;
            // Rising edge only: holding the key makes OS key-repeat clicks, which must not fire again.
            if (clicked && !wasDown[i] && free) press(i);
            wasDown[i] = PRESS_KEYS[i].isDown();
        }
        while (OPEN_POWERS.consumeClick()) {
            if (free) minecraft.setScreen(new PowersScreen());
        }
    }

    private static void press(int key) {
        if (key == USE_ABILITY.length) {
            if (ClientPowers.selected().isPresent()) PacketDistributor.sendToServer(new SwitchPowerPayload(false));
        } else if (key == USE_ABILITY.length + 1) {
            if (ClientPowers.selected().map(p -> p.sets().size() > 1).orElse(false)) PacketDistributor.sendToServer(new SwitchPowerPayload(true));
        } else if (ClientPowers.ability(key).map(AbilityView::active).orElse(false)) {
            PacketDistributor.sendToServer(new UsePowerPayload(key));
        }
    }
}
