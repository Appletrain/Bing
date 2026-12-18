package com.bjs.rolepack.role;

import com.habitrain.core.api.role.v2.RoleExtensionEntrypoint;
import com.habitrain.core.api.role.v2.RoleExtensionRegistrar;
import com.habitrain.core.api.role.v2.definition.RoleDefinition;
import com.bjs.rolepack.RolePackMod;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.Color;
import net.minecraft.resources.ResourceLocation;

/**
 * 「伊吹萃香」的独立注册（使用 {@link BingSuikaRole}）。
 * <p>
 * 技能：
 * <ul>
 *   <li><b>变大</b>：正常技能（HUD 显示，60s CD）</li>
 *   <li><b>变小</b>：<b>Shift + V</b> 快捷键触发（不在 HUD 显示，独立 60s CD）</li>
 * </ul>
 */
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
        registrar.add(RoleDefinition.fromRole(role));
        SUIKA_ROLE = role;
    }

    @Override
    public void onCommitted() {
        BingSuikaRole role = SUIKA_ROLE;

        // 与 SRE 原版一致：两个技能都显示在 HUD
        //   变大 = 普通技能（G 键）
        //   变小 = shifted 技能（Shift + G 键）—— shifted(true) 会让 HUD 自动显示「左Shift+G」
        RoleSkill.register(role,
                RoleSkill.skill(
                                ResourceLocation.fromNamespaceAndPath("b_js", "suika_big"),
                                "skill.noellesroles.suika.big",
                                ctx -> BingSuikaRole.handleSkillBig(ctx))
                        .announceToSelf()
                        .showOnHud(true)
                        .cooldownSeconds(60)
                        .build(),
                RoleSkill.skill(
                                ResourceLocation.fromNamespaceAndPath("b_js", "suika_small"),
                                "skill.noellesroles.suika.small",
                                ctx -> BingSuikaRole.handleSkillSmall(ctx))
                        .announceToSelf()
                        .showOnHud(true)
                        .shifted(true) // ★ Shift + G
                        .cooldownSeconds(60)
                        .build());

        RolePackMod.LOGGER.info("[Bing] 伊吹萃香（独立实现）已注册: {}（变大=G，变小=左Shift+G）", SUIKA_ID);
    }
}
