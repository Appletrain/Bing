package com.bjs.rolepack.client;

import com.bjs.rolepack.role.DruidAnimalForm;
import com.bjs.rolepack.role.DruidMorphSource;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端动物变形外观缓存。
 * <p>
 * 每个玩家保存「当前生效的动物形态 + 来源（祭生 / 森林之友）」：
 * 外观渲染两种来源都画动物；只有祭生参与碰撞箱/眼高（DIMENSIONS）；只有森林之友显示 3D 手持物品。
 */
@Environment(EnvType.CLIENT)
public final class DruidAnimalRenderState {

    private record MorphState(DruidAnimalForm form, DruidMorphSource source) {
    }

    private static final Map<UUID, MorphState> STATES = new ConcurrentHashMap<>();
    private static final Map<DruidAnimalForm, Mob> DUMMY_MOBS = new EnumMap<>(DruidAnimalForm.class);
    private static Object lastLevel;

    private DruidAnimalRenderState() {}

    public static void set(UUID playerUuid, @Nullable DruidAnimalForm form, DruidMorphSource source) {
        if (playerUuid == null) {
            return;
        }
        if (form == null) {
            STATES.remove(playerUuid);
        } else {
            STATES.put(playerUuid, new MorphState(form, Objects.requireNonNull(source, "source")));
        }
    }

    @Nullable
    public static DruidAnimalForm get(UUID playerUuid) {
        MorphState state = playerUuid == null ? null : STATES.get(playerUuid);
        return state == null ? null : state.form();
    }

    @Nullable
    public static DruidMorphSource getSource(UUID playerUuid) {
        MorphState state = playerUuid == null ? null : STATES.get(playerUuid);
        return state == null ? null : state.source();
    }

    /** 当前形态是否来自「祭生」（仅祭生形态用于碰撞箱/眼高并禁用道具）。 */
    public static boolean isJisheng(UUID playerUuid) {
        return getSource(playerUuid) == DruidMorphSource.JISHENG;
    }

    /** 当前形态是否来自【森林之友】（仅森林之友显示 3D 手持物品）。 */
    public static boolean isForestFriend(UUID playerUuid) {
        return getSource(playerUuid) == DruidMorphSource.FOREST_FRIEND;
    }

    /** 仅当来源是祭生时返回形态（供 DIMENSIONS / 碰撞箱使用）。 */
    @Nullable
    public static DruidAnimalForm getJishengForm(UUID playerUuid) {
        return isJisheng(playerUuid) ? get(playerUuid) : null;
    }

    /** 仅当来源是森林之友时返回形态（供手持物品渲染使用）。 */
    @Nullable
    public static DruidAnimalForm getForestFriendForm(UUID playerUuid) {
        return isForestFriend(playerUuid) ? get(playerUuid) : null;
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
        STATES.clear();
        DUMMY_MOBS.clear();
        lastLevel = null;
    }
}
