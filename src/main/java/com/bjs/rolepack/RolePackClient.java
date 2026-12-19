package com.bjs.rolepack;

import io.wifi.starrailexpress.api.registry.RoleClientBootstrap;

/**
 * Bing 客户端入口。
 * <p>
 * 伊吹萃香的变大 / 变小技能使用 SRE 原生 RoleSkill
 * （G = 变大，左 Shift + G = 变小），由 SRE 的按键与 HUD 系统处理，
 * 本模组没有额外的客户端逻辑。
 */
public final class RolePackClient implements RoleClientBootstrap.Initializer {

    @Override
    public void onInitializeClient() {
        RolePackMod.LOGGER.info("[{}] 客户端入口已加载（无自定义按键）", RolePackMod.MOD_NAME);
    }
}
