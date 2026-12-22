package com.bjs.rolepack.network;

import com.bjs.rolepack.RolePackMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * S2C：通知客户端打开【森林之友】4 选 1 动物选择界面。
 */
public record ForestFriendOpenScreenS2CPacket(UUID targetUuid) implements CustomPacketPayload {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "forest_friend_open");

    public static final Type<ForestFriendOpenScreenS2CPacket> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, ForestFriendOpenScreenS2CPacket> CODEC =
            StreamCodec.of(
                    (buf, packet) -> buf.writeUUID(packet.targetUuid),
                    buf -> new ForestFriendOpenScreenS2CPacket(buf.readUUID())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void registerPayload() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
    }

    public static void sendTo(ServerPlayer player, UUID targetUuid) {
        if (player == null || targetUuid == null) {
            return;
        }
        ServerPlayNetworking.send(player, new ForestFriendOpenScreenS2CPacket(targetUuid));
    }
}
