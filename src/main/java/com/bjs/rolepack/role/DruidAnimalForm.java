package com.bjs.rolepack.role;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 德鲁伊「祭生」与【森林之友】共用的动物形态定义。
 */
public enum DruidAnimalForm {
    DOG("dog", EntityType.WOLF, 0.72D, true),
    CAT("cat", EntityType.CAT, 0.55D, true),
    CHICKEN("chicken", EntityType.CHICKEN, 0.52D, true),
    PIG("pig", EntityType.PIG, 0.72D, true),
    COW("cow", EntityType.COW, 0.92D, true),
    SHEEP("sheep", EntityType.SHEEP, 0.85D, true);

    /** 「祭生」随机池：狗 / 猫 / 鸡 / 猪（牛、羊只在森林之友里出现）。 */
    public static final DruidAnimalForm[] JISHENG_POOL = {DOG, CAT, CHICKEN, PIG};
    /** 【森林之友】六选一：猪 / 狗 / 猫 / 鸡 / 牛 / 羊。 */
    public static final DruidAnimalForm[] FRIEND_POOL = {PIG, DOG, CAT, CHICKEN, COW, SHEEP};

    private final String id;
    private final EntityType<? extends Mob> entityType;
    private final double eyeScale;
    private final boolean friendChoice;

    DruidAnimalForm(String id, EntityType<? extends Mob> entityType, double eyeScale, boolean friendChoice) {
        this.id = id;
        this.entityType = entityType;
        this.eyeScale = eyeScale;
        this.friendChoice = friendChoice;
    }

    public String id() {
        return id;
    }

    public EntityType<? extends Mob> entityType() {
        return entityType;
    }

    public double eyeScale() {
        return eyeScale;
    }

    public boolean isFriendChoice() {
        return friendChoice;
    }

    public String translationKey() {
        return "animal.b_js." + id;
    }

    @Nullable
    public static DruidAnimalForm byId(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        for (DruidAnimalForm form : values()) {
            if (form.id.equals(normalized)) {
                return form;
            }
        }
        return null;
    }
}
