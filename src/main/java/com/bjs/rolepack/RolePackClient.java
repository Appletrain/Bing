package com.bjs.rolepack;

import com.bjs.rolepack.client.DruidAnimalRenderState;
import com.bjs.rolepack.client.DruidAnimalMorphRenderer;
import com.bjs.rolepack.client.ForestFriendScreen;
import com.bjs.rolepack.network.DruidMorphSyncS2CPacket;
import com.bjs.rolepack.network.ForestFriendOpenScreenS2CPacket;
import com.bjs.rolepack.role.DruidAnimalForm;
import io.wifi.starrailexpress.api.registry.RoleClientBootstrap;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Bing 客户端入口。
 * <p>
 * - 伊吹萃香：变大 / 变小技能使用 SRE 原生 RoleSkill（G = 变大，左 Shift + G = 变小）。
 * - 德鲁伊：注册动物形态同步与【森林之友】6 选 1 界面接收器。
 */
public final class RolePackClient implements RoleClientBootstrap.Initializer {

    @Override
    public void onInitializeClient() {
        // 动物形态渲染：SRE 的公开玩家渲染事件（返回 true 即取消原版 PlayerRenderer）
        OnRenderRoleName.RENDER_MODEL.register(DruidAnimalMorphRenderer::draw);

        ClientPlayNetworking.registerGlobalReceiver(DruidMorphSyncS2CPacket.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    DruidAnimalForm form = DruidAnimalForm.byId(payload.animalId());
                    DruidAnimalRenderState.set(payload.playerUuid(), form, payload.jisheng());
                    if (context.client().level != null) {
                        var target = context.client().level.getPlayerByUUID(payload.playerUuid());
                        if (target != null) target.refreshDimensions();
                    }
                }));

        ClientPlayNetworking.registerGlobalReceiver(ForestFriendOpenScreenS2CPacket.TYPE, (payload, context) ->
                context.client().execute(() ->
                        context.client().setScreen(new ForestFriendScreen(payload.targetUuid()))));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                DruidAnimalRenderState.clear());

        RolePackMod.LOGGER.info("[{}] 客户端入口已加载（已注册德鲁伊动物形态同步与森林之友界面）", RolePackMod.MOD_NAME);
    }
}
