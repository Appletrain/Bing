package com.bjs.rolepack.role;

import com.habitrain.core.api.role.v2.RoleExtensionEntrypoint;
import com.habitrain.core.api.role.v2.RoleExtensionRegistrar;
import com.habitrain.core.api.role.v2.definition.RoleDefinition;
import com.bjs.rolepack.RolePackMod;
import com.habitrain.core.api.role.v2.skill.RoleSkillSpec;
import com.habitrain.core.api.role.v2.behavior.RoleHooks;
import com.habitrain.core.api.role.v2.behavior.RoleHookContext;
import com.habitrain.core.api.role.v2.behavior.RoleLifecycleHooks;
import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.Color;
import net.minecraft.resources.ResourceLocation;

/** 两个自施放技能由 Core 随角色发布，G 和左 Shift + G 在 HUD 分别显示冷却。 */
public final class SuikaRoleProvider implements RoleExtensionEntrypoint {

    public static final ResourceLocation SUIKA_ID =
            ResourceLocation.fromNamespaceAndPath("b_js", "suika");

    /** 注册后的角色实例 */
    public static BingSuikaRole SUIKA_ROLE;

    @Override public boolean requiresClient() { return true; }

    @Override
    public void register(RoleExtensionRegistrar registrar) {
        BingSuikaRole role = new BingSuikaRole(
                SUIKA_ID,
                new Color(149, 76, 24).getRGB(),
                false,
                true,
                SRERole.MoodType.FAKE,
                // ★ 体力 = 普通平民的 100 倍
                TMMRoles.CIVILIAN_MAX_SPRINT_TICKS * 100,
                true);

        // 与原版一致：最多 1 个 / 需要 18 人 / 启用概率 5000
        role.setDefaultMax(1);
        role.setDefaultEnableNeededPlayerCount(18);
        role.setDefaultEnableChance(5000);
        var definition = RoleDefinition.builderFromRole(role)
                .skill(RoleSkillSpec.self(BingSuikaRole.BIG_SCALE_ID, "skill.noellesroles.suika.big",
                        60, false, BingSuikaRole::handleSkillBig))
                .skill(RoleSkillSpec.self(BingSuikaRole.SMALL_SCALE_ID, "skill.noellesroles.suika.small",
                        60, true, BingSuikaRole::handleSkillSmall))
                .build();
        registrar.declare(definition);
        registrar.state(SuikaState.SPEC);
        registrar.hooks(definition.key(), RoleHooks.builder().lifecycle(new RoleLifecycleHooks() {
            @Override public void onLost(ServerPlayer player, RoleHookContext context) {
                BingSuikaRole.exit(player);
            }
        }).build());
    }

    @Override
    public void onCommitted() {
        SUIKA_ROLE = (BingSuikaRole) TMMRoles.getRole(SUIKA_ID);
        BingSuikaRole.registerRoleEvents();
        RolePackMod.LOGGER.info("[Bing] 已注册 {}（变大=G，变小=左Shift+G）", SUIKA_ID);
    }
}
