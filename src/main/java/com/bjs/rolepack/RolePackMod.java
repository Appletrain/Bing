package com.bjs.rolepack;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bing 角色包主入口。
 * <p>
 * 角色通过 SRE 原生 API 注册：
 * <ul>
 *   <li>「伊吹萃香」→ {@link com.bjs.rolepack.role.SuikaRoleProvider}</li>
 * </ul>
 */
public final class RolePackMod implements ModInitializer {

    /** 模组 ID（与 gradle.properties 的 mod_id 一致） */
    public static final String MOD_ID = "b_js";
    /** 显示名称 */
    public static final String MOD_NAME = "Bing";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        // 伊吹萃香（独立实现，SRE 原生注册）
        com.bjs.rolepack.role.SuikaRoleProvider.register();
        // 萃香相关事件：体型修饰符排除 / 换局清理
        com.bjs.rolepack.role.BingSuikaRole.registerRoleEvents();

        LOGGER.info("[{}] 角色包已加载", MOD_NAME);
    }
}
