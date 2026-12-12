package org.xcore.plugin.service.network;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.protocol.generated.messages.chat.ChatMessages.ChatDiscordIngressCommandV1;
import org.xcore.protocol.generated.messages.chat.ChatMessages.ChatMessageV1;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerCustomNicknameChangedCommandV1;
import org.xcore.protocol.generated.messages.security.SecurityMessages.SecurityStaffResetPasswordRequestV1;
import org.xcore.protocol.generated.messages.security.SecurityMessages.SecurityStaffResetPasswordResponseV1;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerHeartbeatV1;
import org.xcore.protocol.generated.messages.discord.DiscordMessages.DiscordLinkConfirmCommandV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsListRequestV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsListResponseV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsLoadCommandV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationBanCreatedV1;
import org.xcore.protocol.generated.shared.DiscordIdentityRefV1;
import org.xcore.protocol.generated.shared.MapFileSourceV1;
import org.xcore.protocol.generated.shared.PlayerRefV1;
import org.xcore.protocol.generated.routes.ProtocolRoutes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RedisProtocolRouteAdapterTest {

    private final RedisProtocolRouteAdapter routeAdapter = new RedisProtocolRouteAdapter();

    @Test
    @DisplayName("chat message resolves to chat stream descriptor")
    void testChatMessageRoutesToChatStream() {
        var descriptor = routeAdapter.routeDescriptorFor(ChatMessageV1.class);

        assertThat(descriptor).isNotNull();
        assertThat(descriptor.streamPattern()).isEqualTo("xcore:evt:chat:message");
        assertThat(descriptor.isReadOnly()).isTrue();
        assertThat(descriptor.isMutating()).isFalse();
    }

    @Test
    @DisplayName("server heartbeat resolves to chat stream descriptor")
    void testServerHeartbeatRoutesToChatStream() {
        var descriptor = routeAdapter.routeDescriptorFor(ServerHeartbeatV1.class);

        assertThat(descriptor).isNotNull();
        assertThat(descriptor.streamPattern()).isEqualTo("xcore:evt:server:heartbeat");
        assertThat(descriptor.isReadOnly()).isTrue();
        assertThat(descriptor.isMutating()).isFalse();
    }

    @Test
    @DisplayName("moderation ban resolves to moderation stream descriptor")
    void testModerationBanRoutesToModerationStream() {
        var descriptor = routeAdapter.routeDescriptorFor(ModerationBanCreatedV1.class);

        assertThat(descriptor).isNotNull();
        assertThat(descriptor.streamPattern()).isEqualTo("xcore:evt:moderation:ban");
        assertThat(descriptor.isReadOnly()).isTrue();
        assertThat(descriptor.isMutating()).isFalse();
    }

    @Test
    @DisplayName("discord link confirm resolves to discord stream descriptor")
    void testDiscordLinkConfirmRoutesToDiscordStream() {
        var payload = new DiscordLinkConfirmCommandV1(
                "code",
                new PlayerRefV1("uuid", 1, "Player", null),
                new DiscordIdentityRefV1("discord", "user"),
                "survival",
                "2026-04-28T00:00:00Z"
        );
        var descriptor = routeAdapter.routeDescriptorFor(payload);

        assertThat(descriptor).isNotNull();
        assertThat(descriptor.streamPattern()).isEqualTo("xcore:cmd:discord-link-confirm:{server}");
        assertThat(routeAdapter.resolveStreamKey(descriptor, payload, "mini-pvp"))
                .isEqualTo("xcore:cmd:discord-link-confirm:survival");
    }

    @Test
    @DisplayName("maps load command resolves to maps stream descriptor")
    void testMapsLoadCommandRoutesToMapsStream() {
        var payload = new MapsLoadCommandV1(
                "survival",
                java.util.List.of(new MapFileSourceV1("https://example/maps/a.msav", "a.msav", null, null, null))
        );
        var descriptor = routeAdapter.routeDescriptorFor(payload);

        assertThat(descriptor).isNotNull();
        assertThat(descriptor.streamPattern()).isEqualTo("xcore:cmd:maps-load:{server}");
        assertThat(routeAdapter.resolveStreamKey(descriptor, payload, "mini-pvp"))
                .isEqualTo("xcore:cmd:maps-load:survival");
    }

    @Test
    @DisplayName("unsupported payloads throw when routing")
    void testUnregisteredPayloadThrows() {
        assertThat(routeAdapter.routeDescriptorFor(new Object())).isNull();
        assertThatThrownBy(() -> routeAdapter.route(new Object(), "mini-pvp"))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining(Object.class.getName());
    }

    @Test
    @DisplayName("typed payload server routing remains registered")
    void typedPayloadServerRoutingRemainsRegistered() {
        var descriptor = routeAdapter.routeDescriptorFor(ChatDiscordIngressCommandV1.class);

        assertThat(descriptor).isNotNull();
        assertThat(routeAdapter.resolveStreamKey(descriptor, new ChatDiscordIngressCommandV1("bot", "hello", "survival"), "mini-pvp"))
                .isEqualTo("xcore:cmd:discord-message:survival");
        assertThat(descriptor.isMutating()).isTrue();
        assertThat(descriptor.shouldClaimIdempotency()).isTrue();
    }

    @Test
    @DisplayName("rpc routes expose protocol response bindings and resolve reply stream")
    void rpcRoutesExposeResponseBindings() {
        var payload = new MapsListRequestV1("survival");
        var descriptor = routeAdapter.routeDescriptorFor(payload);

        assertThat(descriptor).isNotNull();
        assertThat(descriptor.streamBindings()).containsEntry("server", "payload.server");
        assertThat(descriptor.responseStreamPattern()).isEqualTo("xcore:rpc:resp:{requester}");
        assertThat(descriptor.responseStreamBindings()).containsEntry("requester", "rpc.requester");
        assertThat(routeAdapter.responseStreamKeyForRequest(payload, "mini-pvp", "discord-bot"))
                .isEqualTo("xcore:rpc:resp:discord-bot");
    }

    @Test
    @DisplayName("registry derives representative routes from ProtocolRoutes generated catalog")
    void registryDerivesFromProtocolRoutes() {
        // Broadcast event
        var chatRoute = routeAdapter.routeDescriptorFor(ChatMessageV1.class);
        assertThat(chatRoute).isNotNull();
        assertThat(chatRoute.streamPattern()).isEqualTo("xcore:evt:chat:message");
        assertThat(chatRoute.messageType()).isEqualTo("chat.message");
        assertThat(chatRoute.isReadOnly()).isTrue();
        assertThat(chatRoute.shouldClaimIdempotency()).isFalse();

        // Targeted command
        var mapsRoute = routeAdapter.routeDescriptorFor(MapsLoadCommandV1.class);
        assertThat(mapsRoute).isNotNull();
        assertThat(mapsRoute.streamPattern()).isEqualTo("xcore:cmd:maps-load:{server}");
        assertThat(mapsRoute.messageType()).isEqualTo("maps.load.command");
        assertThat(mapsRoute.isMutating()).isTrue();
        assertThat(mapsRoute.shouldClaimIdempotency()).isTrue();

        // RPC request with response type
        var rpcRoute = routeAdapter.routeDescriptorFor(MapsListRequestV1.class);
        assertThat(rpcRoute).isNotNull();
        assertThat(rpcRoute.streamPattern()).isEqualTo("xcore:rpc:req:{server}");
        assertThat(rpcRoute.messageType()).isEqualTo("maps.list.request");
        assertThat(rpcRoute.isRpcRequest()).isTrue();
        assertThat(rpcRoute.shouldClaimIdempotency()).isFalse();
        assertThat(rpcRoute.responseType()).isEqualTo(MapsListResponseV1.class);
        assertThat(rpcRoute.streamBindings()).containsEntry("server", "payload.server");
        assertThat(rpcRoute.responseStreamPattern()).isEqualTo("xcore:rpc:resp:{requester}");
    }

    @Test
    @DisplayName("routes resolve commands and rpc requests to their server streams")
    void routesResolveCommandsAndRpcRequestsToTheirServerStreams() {
        var nickname = routeAdapter.route(new PlayerCustomNicknameChangedCommandV1("uuid-7", "Commander", "survival"), "mini-pvp");
        assertThat(nickname.streamKey()).isEqualTo("xcore:cmd:player-custom-nickname:survival");
        assertThat(nickname.messageType()).isEqualTo("player.custom-nickname.changed.command");
        assertThat(routeAdapter.isMutatingType(PlayerCustomNicknameChangedCommandV1.class)).isTrue();

        var reset = routeAdapter.route(new SecurityStaffResetPasswordRequestV1("survival", "reset-7", "uuid-7"), "mini-pvp");
        assertThat(reset.streamKey()).isEqualTo("xcore:rpc:req:survival");
        assertThat(reset.messageType()).isEqualTo("security.staff.reset-password.request");
        assertThat(routeAdapter.isRpcRequestType(SecurityStaffResetPasswordRequestV1.class)).isTrue();
        assertThat(routeAdapter.isMutatingType(SecurityStaffResetPasswordRequestV1.class)).isFalse();
        assertThat(routeAdapter.responseTypeForRequest(SecurityStaffResetPasswordRequestV1.class))
                .isEqualTo(SecurityStaffResetPasswordResponseV1.class);

        assertThat(routeAdapter.subscribeStreamsFor(MapsListRequestV1.class, "mini-pvp")).containsExactly("xcore:rpc:req:mini-pvp");
        assertThat(routeAdapter.rpcTypeForRequestClass(MapsListRequestV1.class)).isEqualTo("maps.list.request");
        assertThat(routeAdapter.responseStreamKeyForRequest(new MapsListRequestV1("survival"), "mini-pvp", "discord-bot"))
                .isEqualTo("xcore:rpc:resp:discord-bot");
        assertThat(routeAdapter.responseTypeForRequest(ChatMessageV1.class)).isNull();
    }

    @Test
    @DisplayName("redis route adapter mirrors generated protocol routes")
    void redisRouteAdapterMirrorsGeneratedProtocolRoutes() {
        for (ProtocolRoutes.RouteDescriptor protocolRoute : ProtocolRoutes.ROUTES_BY_PAYLOAD_TYPE.values()) {
            RedisRouteDescriptor redisRoute = routeAdapter.routeDescriptorFor(protocolRoute.payloadType());

            assertThat(redisRoute)
                    .as("redis route for %s", protocolRoute.messageType())
                    .isNotNull();
            assertThat(redisRoute.streamPattern()).isEqualTo(protocolRoute.stream());
            assertThat(redisRoute.streamBindings()).isEqualTo(protocolRoute.bindings());
            assertThat(redisRoute.messageType()).isEqualTo(protocolRoute.messageType());
            assertThat(redisRoute.ttlMillis()).isEqualTo(protocolRoute.ttlMs());
            assertThat(redisRoute.shouldClaimIdempotency())
                    .isEqualTo(protocolRoute.idempotentConsumerRecommended());

            if (protocolRoute.response() == null) {
                assertThat(redisRoute.responseType()).isNull();
                assertThat(redisRoute.responseStreamPattern()).isNull();
            } else {
                assertThat(redisRoute.responseType()).isEqualTo(protocolRoute.response().payloadType());
                assertThat(redisRoute.responseStreamPattern()).isEqualTo(protocolRoute.response().stream());
                assertThat(redisRoute.responseStreamBindings()).isEqualTo(protocolRoute.response().bindings());
            }
        }
    }
}
