package com.bjs.rolepack.role;

import com.bjs.rolepack.RolePackMod;
import com.habitrain.core.api.role.v3.RoleBehaviorBootstrap;
import com.habitrain.core.api.role.v3.RoleBindings;
import com.habitrain.core.api.role.v3.behavior.RoleHookContext;
import com.habitrain.core.api.role.v3.behavior.RoleHooks;
import com.habitrain.core.api.role.v3.behavior.RoleLifecycleHooks;
import com.habitrain.core.api.role.v3.definition.RoleDefinition;
import com.habitrain.core.api.role.v3.skill.RoleSkillSpec;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.Color;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 德鲁伊 v3 角色注册入口（{@code b_js:druid}）。
 */
public final class DruidRoleProvider implements RoleBehaviorBootstrap {

    public static final ResourceLocation DRUID_ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "druid");

    public static BingDruidRole DRUID_ROLE;

    @Override
    public boolean requiresClient() {
        return true;
    }

    @Override
    public void register(RoleBindings registrar) {
        BingDruidRole role = new BingDruidRole(
                DRUID_ID,
                new Color(76, 175, 80).getRGB(),
                true,
                false,
                SRERole.MoodType.REAL,
                TMMRoles.CIVILIAN_MAX_SPRINT_TICKS,
                false
        );

        role.setDefaultMax(1);
        role.setDefaultEnableNeededPlayerCount(12);
        role.setDefaultEnableChance(5000);

        // toggleable：技能期间再次按 G 也能回调 handler（再由 handler 主动结束祭生）
        var jishengSkill = RoleSkill.skill(
                        BingDruidRole.JISHENG_SKILL_ID,
                        "skill.b_js.druid.jisheng",
                        ctx -> BingDruidRole.handleSkillJisheng(ctx))
                .announceToSelf(false)
                .showOnHud(true)
                .shifted(false)
                .cooldownSeconds(BingDruidRole.JISHENG_COOLDOWN_TICKS)
                .toggleable(true)
                .build();

        var definition = RoleDefinition.builderFromRole(role)
                .skill(RoleSkillSpec.of(jishengSkill))
                .build();

        registrar.bind(definition);
        registrar.state(DruidState.SPEC);
        registrar.hooks(definition.key(), RoleHooks.builder().lifecycle(new RoleLifecycleHooks() {
            @Override
            public void onLost(ServerPlayer player, RoleHookContext context) {
                BingDruidRole.exit(player);
            }
        }).build());
    }

    @Override
    public void onCommitted() {
        DRUID_ROLE = (BingDruidRole) TMMRoles.getRole(DRUID_ID);
        BingDruidRole.registerRoleEvents();
        RolePackMod.LOGGER.info("[Bing] 已注册德鲁伊 {}（主动技能: 祭生 45s/90s，商店: 森林之友 150 金币）", DRUID_ID);
    }
}
