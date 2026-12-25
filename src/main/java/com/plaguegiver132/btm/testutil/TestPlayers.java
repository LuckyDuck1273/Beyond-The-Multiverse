package com.plaguegiver132.btm.testutil;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Mock players for the GameTests. Public only because the tests live in several packages. */
public final class TestPlayers {
    private TestPlayers() {}

    /** The mock player of {@link GameTestHelper#makeMockServerPlayerInLevel}, recording the messages it is shown. */
    public static class MockPlayer extends ServerPlayer {
        public final List<Component> messages = new ArrayList<>();
        /** Holds every packet the server sent this player, unencoded. */
        public EmbeddedChannel channel;
        public boolean spectator;
        /** Off for a player other players and summons may hit. */
        public boolean creative = true;
        /** Its team: teams go by name, and every mock player has the same one. */
        public PlayerTeam team;

        MockPlayer(GameTestHelper helper, CommonListenerCookie cookie) {
            super(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        }

        @Override
        public boolean isSpectator() {
            return spectator;
        }

        @Override
        public PlayerTeam getTeam() {
            return team;
        }

        @Override
        public boolean isCreative() {
            return creative;
        }

        @Override
        public void displayClientMessage(Component message, boolean actionBar) {
            messages.add(message);
            super.displayClientMessage(message, actionBar);
        }
    }

    /**
     * {@link GameTestHelper#makeMockServerPlayerInLevel} plus NeoForge's mock channel setup, which it skips: without it,
     * any mod payload sent on join (Curios syncs its slots) throws.
     */
    public static MockPlayer mockPlayer(GameTestHelper helper) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-mock-player"), false);
        MockPlayer player = new MockPlayer(helper, cookie);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        player.channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }
}
