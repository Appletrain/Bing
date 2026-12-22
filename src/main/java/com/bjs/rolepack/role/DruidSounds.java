package com.bjs.rolepack.role;

import com.bjs.rolepack.RolePackMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/**
 * Bing 自定义音效注册。
 */
public final class DruidSounds {

    public static final ResourceLocation CAT_LAOWU_ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "cat_laowu");

    public static SoundEvent CAT_LAOWU;

    private DruidSounds() {}

    public static void register() {
        if (CAT_LAOWU == null) {
            CAT_LAOWU = Registry.register(
                    BuiltInRegistries.SOUND_EVENT,
                    CAT_LAOWU_ID,
                    SoundEvent.createVariableRangeEvent(CAT_LAOWU_ID)
            );
        }
    }
}
