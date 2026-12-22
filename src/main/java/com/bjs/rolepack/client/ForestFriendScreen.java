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
 * 【森林之友】6 选 1 动物选择界面（猪 / 狗 / 猫 / 鸡 / 牛 / 羊）。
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
        int columns = 2;
        int buttonWidth = 120;
        int buttonHeight = 20;
        int gapX = 10;
        int rowGap = 26;
        DruidAnimalForm[] pool = DruidAnimalForm.FRIEND_POOL;
        int rows = (pool.length + columns - 1) / columns;
        int gridWidth = columns * buttonWidth + (columns - 1) * gapX;
        int startX = (this.width - gridWidth) / 2;
        int startY = this.height / 2 - (rows * rowGap) / 2;

        for (int i = 0; i < pool.length; i++) {
            DruidAnimalForm form = pool[i];
            Component label = Component.translatable("screen.b_js.forest_friend.choice." + form.id());
            this.addRenderableWidget(Button.builder(label, button -> {
                ClientPlayNetworking.send(new ForestFriendApplyC2SPacket(targetUuid, form.id()));
                this.onClose();
            }).bounds(startX + (i % columns) * (buttonWidth + gapX),
                    startY + (i / columns) * rowGap,
                    buttonWidth, buttonHeight).build());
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
