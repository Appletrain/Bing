package com.bjs.rolepack.client;

import com.bjs.rolepack.role.DruidAnimalForm;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端动物变形外观缓存。
 */
@Environment(EnvType.CLIENT)
public final class DruidAnimalRenderState {

    private static final Map<UUID, DruidAnimalForm> PLAYER_FORMS = new ConcurrentHashMap<>();
    private static final Map<DruidAnimalForm, Mob> DUMMY_MOBS = new EnumMap<>(DruidAnimalForm.class);
    private static Object lastLevel;

    private DruidAnimalRenderState() {}

    public static void set(UUID playerUuid, @Nullable DruidAnimalForm form) {
        if (playerUuid == null) {
            return;
        }
        if (form == null) {
            PLAYER_FORMS.remove(playerUuid);
        } else {
            PLAYER_FORMS.put(playerUuid, form);
        }
    }

    @Nullable
    public static DruidAnimalForm get(UUID playerUuid) {
        return playerUuid == null ? null : PLAYER_FORMS.get(playerUuid);
    }

    @Nullable
    public static Mob getOrCreateDummyMob(DruidAnimalForm form) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || form == null) {
            return null;
        }
        if (lastLevel != mc.level) {
            DUMMY_MOBS.clear();
            lastLevel = mc.level;
        }
        return DUMMY_MOBS.computeIfAbsent(form, key -> key.entityType().create(mc.level));
    }

    public static void clear() {
        PLAYER_FORMS.clear();
        DUMMY_MOBS.clear();
        lastLevel = null;
    }
}
