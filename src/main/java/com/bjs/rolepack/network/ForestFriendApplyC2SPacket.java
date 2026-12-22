package com.bjs.rolepack.network;

import com.bjs.rolepack.RolePackMod;
import com.bjs.rolepack.item.ForestFriendItem;
import com.bjs.rolepack.role.DruidAnimalForm;
import com.bjs.rolepack.role.ForestFriendState;
import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * C2S：客户端在【森林之友】4 选 1 界面中选定动物后提交给服务端。
 */
public record ForestFriendApplyC2SPacket(UUID targetUuid, String animalId) implements CustomPacketPayload {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "forest_friend_apply");

    public static final Type<ForestFriendApplyC2SPacket> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, ForestFriendApplyC2SPacket> CODEC =
            StreamCodec.of(
                    (buf, packet) -> {
                        buf.writeUUID(packet.targetUuid);
                        buf.writeUtf(packet.animalId, 32);
                    },
                    buf -> new ForestFriendApplyC2SPacket(buf.readUUID(), buf.readUtf(32))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void registerPayload() {
        PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
    }

    public static void registerServerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> {
            ServerPlayer sender = context.player();
            context.server().execute(() -> handle(sender, payload.targetUuid(), payload.animalId()));
        });
    }

    private static void handle(ServerPlayer sender, UUID targetUuid, String animalId) {
        if (sender == null || targetUuid == null || !PlayerParticipation.isActive(sender)) {
            return;
        }
        DruidAnimalForm animal = DruidAnimalForm.byId(animalId);
        if (animal == null || !animal.isFriendChoice()) {
            return;
        }

        int slot = findItemSlot(sender.getInventory());
        if (slot < 0) {
            sender.displayClientMessage(
                    Component.translatable("message.b_js.forest_friend.none")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        ServerPlayer target = sender.server.getPlayerList().getPlayer(targetUuid);
        if (target == null || !PlayerParticipation.isActive(target)) {
            sender.displayClientMessage(
                    Component.translatable("message.b_js.forest_friend.invalid_target")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        // 已有效果时不消耗物品，由 ForestFriendState 发送「该玩家已经拥有此效果」提示
        if (!ForestFriendState.tryApply(sender, target, animal)) {
            return;
        }

        sender.getInventory().getItem(slot).shrink(1);
    }

    private static int findItemSlot(Inventory inventory) {
        if (ForestFriendItem.FOREST_FRIEND == null) {
            return -1;
        }
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.is(ForestFriendItem.FOREST_FRIEND)) {
                return i;
            }
        }
        return -1;
    }
}
