package com.bjs.rolepack.item;

import com.bjs.rolepack.RolePackMod;
import com.bjs.rolepack.network.ForestFriendOpenScreenS2CPacket;
import com.bjs.rolepack.role.ForestFriendState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 德鲁伊商店道具：【森林之友】（150 金币）。
 * <p>
 * - 右键其他玩家：为该玩家选择变身动物（猪/狗/猫/鸡），持续 90 秒。
 * - 不指向其他玩家时右键：为自己选择变身动物，持续 90 秒。
 */
public final class ForestFriendItem extends Item {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "forest_friend");

    public static Item FOREST_FRIEND;

    public ForestFriendItem(Properties properties) {
        super(properties);
    }

    public static void register() {
        if (FOREST_FRIEND == null) {
            FOREST_FRIEND = Registry.register(
                    BuiltInRegistries.ITEM,
                    ID,
                    new ForestFriendItem(new Item.Properties().stacksTo(1))
            );
        }
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
        if (entity instanceof Player targetPlayer) {
            if (!user.level().isClientSide() && user instanceof ServerPlayer serverUser) {
                if (ForestFriendState.hasEffect(targetPlayer.getUUID())) {
                    serverUser.displayClientMessage(
                            Component.translatable("message.b_js.forest_friend.already_has")
                                    .withStyle(ChatFormatting.YELLOW),
                            true);
                    return InteractionResult.FAIL;
                }
                ForestFriendOpenScreenS2CPacket.sendTo(serverUser, targetPlayer.getUUID());
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer serverUser) {
            if (ForestFriendState.hasEffect(serverUser.getUUID())) {
                serverUser.displayClientMessage(
                        Component.translatable("message.b_js.forest_friend.already_has")
                                .withStyle(ChatFormatting.YELLOW),
                        true);
                return InteractionResultHolder.fail(stack);
            }
            ForestFriendOpenScreenS2CPacket.sendTo(serverUser, serverUser.getUUID());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("item.b_js.forest_friend.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("item.b_js.forest_friend.usage")
                .withStyle(ChatFormatting.DARK_GREEN));
    }
}
