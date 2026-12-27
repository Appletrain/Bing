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
    public static final ResourceLocation CAT_LAOWU_NEIGE_ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "cat_laowu_neige");

    public static SoundEvent CAT_LAOWU;
    public static SoundEvent CAT_LAOWU_NEIGE;

    private DruidSounds() {}

    public static void register() {
        if (CAT_LAOWU == null) {
            CAT_LAOWU = Registry.register(
                    BuiltInRegistries.SOUND_EVENT,
                    CAT_LAOWU_ID,
                    SoundEvent.createVariableRangeEvent(CAT_LAOWU_ID)
            );
        }
        if (CAT_LAOWU_NEIGE == null) {
            CAT_LAOWU_NEIGE = Registry.register(
                    BuiltInRegistries.SOUND_EVENT,
                    CAT_LAOWU_NEIGE_ID,
                    SoundEvent.createVariableRangeEvent(CAT_LAOWU_NEIGE_ID)
            );
        }
    }
}
