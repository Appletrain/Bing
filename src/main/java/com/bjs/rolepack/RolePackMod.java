package com.bjs.rolepack;

import com.bjs.rolepack.item.ForestFriendItem;
import com.bjs.rolepack.network.DruidMorphSyncS2CPacket;
import com.bjs.rolepack.network.ForestFriendApplyC2SPacket;
import com.bjs.rolepack.network.ForestFriendOpenScreenS2CPacket;
import com.bjs.rolepack.role.DruidSounds;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bing 角色包主入口。
 * <p>
 * 角色通过 v3 {@code sre:role_bootstrap} 入口注册：
 * <ul>
 *   <li>「伊吹萃香」→ {@link com.bjs.rolepack.role.SuikaRoleProvider}</li>
 *   <li>「德鲁伊」→ {@link com.bjs.rolepack.role.DruidRoleProvider}</li>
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
        DruidSounds.register();
        ForestFriendItem.register();

        DruidMorphSyncS2CPacket.registerPayload();
        ForestFriendOpenScreenS2CPacket.registerPayload();
        ForestFriendApplyC2SPacket.registerPayload();
        ForestFriendApplyC2SPacket.registerServerReceiver();

        LOGGER.info("[{}] 角色包已加载", MOD_NAME);
    }
}
