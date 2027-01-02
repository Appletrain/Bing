package com.bjs.rolepack.role;

/**
 * 动物形态来源：区分德鲁伊【祭生】技能与【森林之友】道具效果。
 * 客户端用它决定：外观两者都画动物；碰撞箱/眼高只认祭生；3D 手持物品只对森林之友显示。
 */
public enum DruidMorphSource {
    JISHENG,
    FOREST_FRIEND
}
