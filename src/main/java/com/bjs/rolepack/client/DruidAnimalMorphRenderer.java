package com.bjs.rolepack.client;

import com.bjs.rolepack.role.DruidAnimalForm;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

import java.util.EnumMap;
import java.util.Map;

/**
 * 德鲁伊「祭生」/【森林之友】动物形态的客户端渲染（无 Mixin）。
 * <p>
 * 通过 SRE 公开的 {@code OnRenderRoleName.RENDER_MODEL} 事件替换玩家模型：
 * 回调返回 {@code true} 时 SRE 会取消原版 PlayerRenderer 的渲染。
 * <p>
 * 原版 PlayerRenderer 整体被取消后 ItemInHandLayer 也不会运行，所以【森林之友】形态要在画完动物后补画手持物
 * （祭生不画 3D 手持物）；可见性/替换规则沿用 SRE 的 {@code TMMItems.INVISIBLE_ITEMS}、
 * {@code AllowItemShowInHand} 与 {@code PlayerPoseRenderRegistry.HIDE_HELD_ITEMS}。
 */
@Environment(EnvType.CLIENT)
public final class DruidAnimalMorphRenderer {

    /** 各动物手持物锚点：实体本地坐标（右 +X、上 +Y、前 -Z），scale 为物品缩放。 */
    private record HeldItemAnchor(float side, float height, float forward, float scale) {
    }

    private static final Map<DruidAnimalForm, HeldItemAnchor> HELD_ITEM_ANCHORS =
            new EnumMap<>(DruidAnimalForm.class);

    static {
        HELD_ITEM_ANCHORS.put(DruidAnimalForm.DOG, new HeldItemAnchor(0.30F, 0.50F, 0.38F, 0.55F));
        HELD_ITEM_ANCHORS.put(DruidAnimalForm.CAT, new HeldItemAnchor(0.28F, 0.40F, 0.35F, 0.45F));
        HELD_ITEM_ANCHORS.put(DruidAnimalForm.CHICKEN, new HeldItemAnchor(0.24F, 0.38F, 0.28F, 0.45F));
        HELD_ITEM_ANCHORS.put(DruidAnimalForm.PIG, new HeldItemAnchor(0.44F, 0.52F, 0.42F, 0.55F));
        HELD_ITEM_ANCHORS.put(DruidAnimalForm.COW, new HeldItemAnchor(0.46F, 0.80F, 0.55F, 0.65F));
        HELD_ITEM_ANCHORS.put(DruidAnimalForm.SHEEP, new HeldItemAnchor(0.45F, 0.74F, 0.48F, 0.65F));
    }

    /**
     * 与 SRE 默认的 {@code GameConstants.MID_MOOD_THRESHOLD} 一致（API classifier 未导出该常量）。
     * 低心情观察者看到的他人手持物是 SRE 客户端随机生成的幻觉物品；动物形态保守不画真实手持物，避免泄露。
     */
    private static final float LOW_MOOD_HALLUCINATION_THRESHOLD = 0.55F;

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
        // 仅【森林之友】形态补画手持物；祭生不画 3D 手持物品模型
        if (DruidAnimalRenderState.isForestFriend(player.getUUID())) {
            renderHeldItems(player, form, tickDelta, poses, buffers, light);
        }
        return true;
    }

    /**
     * 补画森林之友动物形态玩家的主手/副手物品（原版 ItemInHandLayer 跟随 PlayerRenderer 一起被取消）。
     */
    private static void renderHeldItems(AbstractClientPlayer player, DruidAnimalForm form, float tickDelta,
                                        PoseStack poses, MultiBufferSource buffers, int light) {
        HeldItemAnchor anchor = HELD_ITEM_ANCHORS.get(form);
        if (anchor == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (PlayerPoseRenderRegistry.HIDE_HELD_ITEMS.invoker().hide(player)) {
            return;
        }
        if (mc.player != null) {
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.getNullable(mc.player);
            if (mood != null && mood.getMood() < LOW_MOOD_HALLUCINATION_THRESHOLD) {
                return;
            }
        }

        boolean mainHandRight = player.getMainArm() == HumanoidArm.RIGHT;
        float bodyYaw = Mth.rotLerp(tickDelta, player.yBodyRotO, player.yBodyRot);
        renderHandItem(mc, player, anchor, player.getMainHandItem(), true, !mainHandRight,
                bodyYaw, tickDelta, poses, buffers, light);
        renderHandItem(mc, player, anchor, player.getOffhandItem(), false, mainHandRight,
                bodyYaw, tickDelta, poses, buffers, light);
    }

    private static void renderHandItem(Minecraft mc, AbstractClientPlayer player, HeldItemAnchor anchor,
                                       ItemStack original, boolean mainHand, boolean leftArm, float bodyYaw,
                                       float tickDelta,
                                       PoseStack poses, MultiBufferSource buffers, int light) {
        ItemStack stack = resolveShownStack(player, original, mainHand);
        if (stack.isEmpty()) {
            return;
        }
        ItemDisplayContext displayContext = leftArm
                ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        float side = leftArm ? -anchor.side() : anchor.side();

        poses.pushPose();
        // 进入实体本地坐标（前 = -Z、右 = +X、上 = +Y）：位置完全由该动物的锚点控制
        poses.translate(0.0F, anchor.height(), 0.0F);
        poses.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        poses.translate(side, 0.0F, -anchor.forward());
        // ① 走路轻微起伏（仅水平移动时显现）
        float walkSpeed = Mth.clamp(player.walkAnimation.speed(tickDelta), 0.0F, 1.0F);
        float walkPos = player.walkAnimation.position(tickDelta);
        float bobY = Mth.sin(walkPos * 0.6662F * 2.0F) * 0.025F * walkSpeed;
        float swayX = Mth.cos(walkPos * 0.6662F) * 0.015F * walkSpeed * (leftArm ? -1.0F : 1.0F);
        poses.translate(swayX, bobY, 0.0F);
        // ② 持续使用动作（吃/喝/蓄力/格挡）
        InteractionHand thisHand = mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        boolean usingThisHand = player.isUsingItem() && player.getUsedItemHand() == thisHand;
        if (usingThisHand) {
            float useTicks = player.getTicksUsingItem() + tickDelta;
            UseAnim anim = stack.getUseAnimation();
            switch (anim) {
                case EAT, DRINK -> {
                    float wiggle = Mth.sin(useTicks * 1.6F) * 0.03F;
                    poses.translate(leftArm ? 0.14F : -0.14F, 0.04F + wiggle, -0.06F);
                    poses.mulPose(Axis.XP.rotationDegrees(-15.0F + Mth.sin(useTicks * 1.6F) * 10.0F));
                }
                case BOW, CROSSBOW, SPEAR, BLOCK -> {
                    poses.translate(leftArm ? 0.08F : -0.08F, 0.03F, -0.08F);
                    poses.mulPose(Axis.XP.rotationDegrees(10.0F));
                }
                default -> {
                    poses.translate(0.0F, 0.0F, -0.06F);
                    poses.mulPose(Axis.XP.rotationDegrees(-10.0F));
                }
            }
        }
        // ③ 挥砍 / 左键攻击 / 右键触发动作（swing，仅正在挥动的手）
        float swing = (player.swinging && player.swingingArm == thisHand)
                ? player.getAttackAnim(tickDelta) : 0.0F;
        if (swing > 0.0F) {
            float s = Mth.sin(swing * Mth.PI);
            poses.translate(leftArm ? 0.06F * s : -0.06F * s, 0.02F * s, -0.16F * s);
            poses.mulPose(Axis.XP.rotationDegrees(-45.0F * s));
            poses.mulPose(Axis.YP.rotationDegrees((leftArm ? -1.0F : 1.0F) * 15.0F * s));
        }
        // 按体型缩放物品，避免大物品挡视野（均匀缩放不改变锚点位置）
        poses.scale(anchor.scale(), anchor.scale(), anchor.scale());
        // 原版图层在 scale(-1,-1,1) 镜像坐标系里先 XP(-90°) 再 YP(180°)；换算到未镜像的本 PoseStack
        // 等价于只做 XP(-90°)（S·XP(-90°)·YP(180°) = XP(-90°)）。同时写两者会枪口朝上，只留 YP(180°) 会前后反。
        poses.mulPose(Axis.XP.rotationDegrees(-90.0F));
        mc.gameRenderer.itemInHandRenderer.renderItem(player, stack, displayContext, leftArm,
                poses, buffers, light);
        poses.popPose();
    }

    /** 与 SRE 的 ItemInHandLayer 同样的顺序：永久隐藏物品 → AllowItemShowInHand 返回的可见栈。 */
    private static ItemStack resolveShownStack(AbstractClientPlayer player, ItemStack original, boolean mainHand) {
        if (original.isEmpty()) {
            return ItemStack.EMPTY;
        }
        for (Item invisible : TMMItems.INVISIBLE_ITEMS) {
            if (original.is(invisible)) {
                return ItemStack.EMPTY;
            }
        }
        ItemStack eventResult = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, original, mainHand);
        return eventResult != null ? eventResult : original;
    }
}
