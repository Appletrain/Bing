package com.bjs.rolepack.mixin.client;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 暴露原版 WalkAnimationState 的私有字段（speedOld / position），
 * 供动物替身逐帧完整拷贝玩家的步态动画状态。
 */
@Mixin(WalkAnimationState.class)
public interface WalkAnimationStateAccessor {

    @Accessor("speedOld")
    float bjs$getSpeedOld();

    @Accessor("speedOld")
    void bjs$setSpeedOld(float value);

    @Accessor("position")
    float bjs$getPosition();

    @Accessor("position")
    void bjs$setPosition(float value);
}
