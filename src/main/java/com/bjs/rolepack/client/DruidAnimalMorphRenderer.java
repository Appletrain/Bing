package com.bjs.rolepack.client;

import com.bjs.rolepack.role.DruidAnimalForm;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.WalkAnimationState;

/**
 * 德鲁伊「祭生」/【森林之友】动物形态的客户端渲染（无 Mixin）。
 * <p>
 * 通过 SRE 公开的 {@code OnRenderRoleName.RENDER_MODEL} 事件替换玩家模型：
 * 回调返回 {@code true} 时 SRE 会取消原版 PlayerRenderer 的渲染。
 */
@Environment(EnvType.CLIENT)
public final class DruidAnimalMorphRenderer {

    private DruidAnimalMorphRenderer() {}

    /** RENDER_MODEL 回调；{@code yaw} 即原版 PlayerRenderer.render 的 entityYaw。 */
    public static boolean draw(AbstractClientPlayer player, float yaw, float tickDelta,
                               PoseStack poses, MultiBufferSource buffers, int light) {
        DruidAnimalForm form = DruidAnimalRenderState.get(player.getUUID());
        if (form == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        // 隐身 / 旁观者不可见 → 变动物时也不可见（只对动物形态生效，不影响其他职业）
        if (player.isInvisible() || (mc.player != null && player.isInvisibleTo(mc.player))) {
            return true;
        }
        Mob dummy = DruidAnimalRenderState.getOrCreateDummyMob(form);
        if (dummy == null) {
            return false;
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
        // 步态动画的 speedOld/speed/position 要整份拷贝（access widener 开放了前两个私有字段），
        // 只 setSpeed 会让 speed(partialTick) 每 tick 回弹 → 移动时抽搐
        WalkAnimationState srcAnim = player.walkAnimation;
        WalkAnimationState dstAnim = dummy.walkAnimation;
        dstAnim.speedOld = srcAnim.speedOld;
        dstAnim.position = srcAnim.position;
        dstAnim.setSpeed(srcAnim.speed());

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        dispatcher.render(dummy, 0.0D, 0.0D, 0.0D, yaw, tickDelta, poses, buffers, light);
        return true;
    }
}
