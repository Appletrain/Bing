package com.bjs.rolepack.network;

import com.bjs.rolepack.RolePackMod;
import com.bjs.rolepack.role.DruidAnimalForm;
import com.bjs.rolepack.role.DruidMorphSource;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.Objects;

/**
 * S2C：同步玩家当前的动物模型形态（空字符串表示恢复玩家本体模型），
 * 并明确标记来源是「祭生」技能还是【森林之友】道具效果。
 */
public record DruidMorphSyncS2CPacket(UUID playerUuid, String animalId, DruidMorphSource source)
        implements CustomPacketPayload {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "druid_morph_sync");

    public static final Type<DruidMorphSyncS2CPacket> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, DruidMorphSyncS2CPacket> CODEC =
            StreamCodec.of(
                    (buf, packet) -> {
                        buf.writeUUID(packet.playerUuid);
                        buf.writeUtf(packet.animalId == null ? "" : packet.animalId, 32);
                        buf.writeEnum(packet.source);
                    },
                    buf -> new DruidMorphSyncS2CPacket(buf.readUUID(), buf.readUtf(32),
                            buf.readEnum(DruidMorphSource.class))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void registerPayload() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
    }

    public static void sendTo(ServerPlayer receiver, UUID targetUuid, @Nullable DruidAnimalForm form,
                              DruidMorphSource source) {
        if (receiver == null || targetUuid == null) {
            return;
        }
        String id = form == null ? "" : form.id();
        ServerPlayNetworking.send(receiver,
                new DruidMorphSyncS2CPacket(targetUuid, id, Objects.requireNonNull(source, "source")));
    }

    public static void broadcast(MinecraftServer server, UUID targetUuid, @Nullable DruidAnimalForm form,
                                 DruidMorphSource source) {
        if (server == null || targetUuid == null) {
            return;
        }
        String id = form == null ? "" : form.id();
        DruidMorphSyncS2CPacket packet =
                new DruidMorphSyncS2CPacket(targetUuid, id, Objects.requireNonNull(source, "source"));
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }
}
