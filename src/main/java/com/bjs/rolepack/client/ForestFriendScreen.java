package com.bjs.rolepack.client;

import com.bjs.rolepack.network.ForestFriendApplyC2SPacket;
import com.bjs.rolepack.role.DruidAnimalForm;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * 【森林之友】4 选 1 动物选择界面（猪 / 狗 / 猫 / 鸡）。
 */
@Environment(EnvType.CLIENT)
public final class ForestFriendScreen extends Screen {

    private final UUID targetUuid;

    public ForestFriendScreen(UUID targetUuid) {
        super(Component.translatable("screen.b_js.forest_friend.title"));
        this.targetUuid = targetUuid;
    }

    @Override
    protected void init() {
        int buttonWidth = 120;
        int buttonHeight = 20;
        int spacing = 26;
        int centerX = this.width / 2 - buttonWidth / 2;
        int startY = this.height / 2 - (DruidAnimalForm.FRIEND_POOL.length * spacing) / 2;

        for (int i = 0; i < DruidAnimalForm.FRIEND_POOL.length; i++) {
            DruidAnimalForm form = DruidAnimalForm.FRIEND_POOL[i];
            Component label = Component.translatable("screen.b_js.forest_friend.choice." + form.id());
            this.addRenderableWidget(Button.builder(label, button -> {
                ClientPlayNetworking.send(new ForestFriendApplyC2SPacket(targetUuid, form.id()));
                this.onClose();
            }).bounds(centerX, startY + i * spacing, buttonWidth, buttonHeight).build());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        this.renderBackground(graphics, mouseX, mouseY, delta);
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 74, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
