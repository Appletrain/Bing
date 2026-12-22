package com.bjs.rolepack.mixin.client;

import com.bjs.rolepack.client.DruidAnimalRenderState;
import com.bjs.rolepack.role.DruidAnimalForm;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 本模组唯一的 Mixin（仅客户端）：
 * 当玩家处于德鲁伊「祭生」或【森林之友】动物形态时，
 * 将玩家模型替换为对应的原版动物模型，零拖影且隐藏手持物与护甲。
 */
@Environment(EnvType.CLIENT)
@Mixin(PlayerRenderer.class)
public abstract class PlayerAnimalMorphMixin {

    @Inject(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void b_js$renderAnimalMorph(AbstractClientPlayer player,
                                        float entityYaw,
                                        float partialTick,
                                        PoseStack poseStack,
                                        MultiBufferSource buffer,
                                        int packedLight,
                                        CallbackInfo ci) {
        DruidAnimalForm form = DruidAnimalRenderState.get(player.getUUID());
        if (form == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // 隐身 / 旁观者不可见 → 变动物时也不可见（只对动物形态生效，不影响其他职业）
        if (player.isInvisible() || (mc.player != null && player.isInvisibleTo(mc.player))) {
            ci.cancel();
            return;
        }
        Mob dummy = DruidAnimalRenderState.getOrCreateDummyMob(form);
        if (dummy == null) {
            return;
        }

        // 同步位置、朝向与步态动画到渲染替身生物
        dummy.setPos(player.getX(), player.getY(), player.getZ());
        dummy.xo = player.xo;
        dummy.yo = player.yo;
        dummy.zo = player.zo;
        dummy.setYRot(player.getYRot());
        dummy.yRotO = player.yRotO;
        dummy.setXRot(player.getXRot());
        dummy.xRotO = player.xRotO;
        dummy.yBodyRot = player.yBodyRot;
        dummy.yBodyRotO = player.yBodyRotO;
        dummy.yHeadRot = player.yHeadRot;
        dummy.yHeadRotO = player.yHeadRotO;
        dummy.tickCount = player.tickCount;
        // 步态动画的 speedOld/speed/position 要整份拷贝，只 setSpeed 会让 speed(partialTick) 每 tick 回弹 → 移动时抽搐
        WalkAnimationState srcAnim = player.walkAnimation;
        WalkAnimationState dstAnim = dummy.walkAnimation;
        WalkAnimationStateAccessor srcAcc = (WalkAnimationStateAccessor) (Object) srcAnim;
        WalkAnimationStateAccessor dstAcc = (WalkAnimationStateAccessor) (Object) dstAnim;
        dstAnim.setSpeed(srcAnim.speed());
        dstAcc.bjs$setSpeedOld(srcAcc.bjs$getSpeedOld());
        dstAcc.bjs$setPosition(srcAcc.bjs$getPosition());

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        dispatcher.render(dummy, 0.0D, 0.0D, 0.0D, entityYaw, partialTick, poseStack, buffer, packedLight);
        ci.cancel();
    }
}
