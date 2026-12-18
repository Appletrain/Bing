package com.bjs.rolepack.role;

import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import com.bjs.rolepack.RolePackMod;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModEffects;

import java.util.ArrayList;
import java.util.List;

/**
 * 「伊吹萃香」的<b>完全独立实现</b>（不继承 SRE 的 {@code THSuikaRole}）。
 * <p>
 * 已独立复刻：
 * <ul>
 *   <li><b>商店</b>：伊吹瓢 100 / 还原胶囊 50 / 西瓜 25 / 默认刀</li>
 *   <li><b>体型</b>：{@code Attributes.SCALE} + 独立 AttributeModifier（大 +1.0、小 -0.33）</li>
 *   <li><b>技能</b>：变大 / 变小（各 60s CD）</li>
 *   <li><b>喝酒</b>：鸡尾酒 → 反胃 5s；小体型额外速度 II 10s</li>
 *   <li><b>变大撞人</b>（{@link #serverTick}）：
 *     疾跑撞到玩家 → 击退；撞到被控制玩家 → 直接击杀（最多 3 人）；
 *     击退冷却 2s（命令方块）、击杀冷却 30s（循环命令方块）</li>
 *   <li><b>变大状态</b>：无碰撞体积 + 缓慢 + 自动破手铐</li>
 * </ul>
 */
public class BingSuikaRole extends NormalRole {

    private static final String NS = "b_js";

    public static final ResourceLocation BIG_SCALE_ID =
            ResourceLocation.fromNamespaceAndPath(NS, "suika_big");
    public static final ResourceLocation SMALL_SCALE_ID =
            ResourceLocation.fromNamespaceAndPath(NS, "suika_small");

    public static final AttributeModifier BIG_SCALE =
            new AttributeModifier(BIG_SCALE_ID, 1.0D, AttributeModifier.Operation.ADD_VALUE);
    public static final AttributeModifier SMALL_SCALE =
            new AttributeModifier(SMALL_SCALE_ID, -0.33D, AttributeModifier.Operation.ADD_VALUE);

    /** 击退冷却（2 秒 = 40 ticks） */
    private static final int PUSH_COOLDOWN_TICKS = 40;
    /** 击杀冷却（30 秒 = 600 ticks） */
    private static final int KILL_COOLDOWN_TICKS = 600;
    /** 每个 30 秒击杀窗口最多击杀人数 */
    private static final int MAX_KILLS_PER_BURST = 3;

    /** 变小形态附带的速度效果时长（10 秒 = 200 ticks，与原版一致） */
    private static final int SMALL_EFFECT_TICKS = 200;

    /**
     * 本次「变大」期间已经对哪些目标造成过伤害。
     * 结构：玩家 UUID → 已被撞死的目标 UUID 集合。
     * 每次释放变大技能时重置 —— 实现「每个目标玩家在一次变大期间只有一次伤害判定」，
     * 不同目标各自独立（一次变大可以撞死多个不同的人，但同一人只能一次）。
     */
    private static final java.util.Map<java.util.UUID, java.util.Set<java.util.UUID>> DAMAGED_THIS_BIG =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 当前 30 秒击杀窗口内已击杀人数（玩家 UUID → 本窗口击杀数）。
     * <p>
     * 与 {@link #DAMAGED_THIS_BIG} 解耦：后者只负责「每个目标在一次变大里只判定一次」，
     * 本表负责「每杀满 3 人进入 30 秒击杀冷却、冷却到期后重新计数」。
     * 每次释放变大 / 换局时重置。
     */
    private static final java.util.Map<java.util.UUID, Integer> BURST_KILLS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 上一 tick 是否处于变大 / 小体型。
     * <p>
     * 用于检测「体型修饰符被外部移除」的情况（最典型：吃还原胶囊）。
     * 上游 {@code SuikaPillItem} 只认原版角色 ID，不会帮我们调 {@code restore()}，
     * 所以这里检测到上一 tick 是大/小体型、本 tick 已不是时，立即清掉对应形态维持的效果，
     * 让吃胶囊恢复体型的表现与原版一致（不会残留缓慢 / 无碰撞 / 加速）。
     */
    private static final java.util.Set<java.util.UUID> LAST_BIG =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<java.util.UUID> LAST_SMALL =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    public BingSuikaRole(ResourceLocation id,
                         int color,
                         boolean innocent,
                         boolean neutral,
                         SRERole.MoodType moodType,
                         int maxSprintTime,
                         boolean canSeeTime) {
        super(id, color, innocent, neutral, moodType, maxSprintTime, canSeeTime);
        // 与原版 TouhouRole 一致：添加 "touhou" flag
        addFlag("touhou");
    }

    /**
     * 与原版 TouhouRole 一致：东方角色是否可被随机取决于东方角色开关。
     */
    @Override
    public boolean canBeRandomed() {
        try {
            return org.agmas.noellesroles.init.InitModRolesMax.isTouhouEnabled && super.canBeRandomed();
        } catch (Throwable t) {
            return super.canBeRandomed();
        }
    }

    // ---------------------------------------------------------------- 商店

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(new ItemStack(FunnyItems.SUIKA_GOURD), 100,
                dev.doctor4t.wathe.util.ShopEntry.Type.TOOL));
        entries.add(new ShopEntry(new ItemStack(FunnyItems.SUIKA_PILL), 50,
                dev.doctor4t.wathe.util.ShopEntry.Type.TOOL));
        entries.add(new ShopEntry(new ItemStack(Items.MELON_SLICE), 25,
                dev.doctor4t.wathe.util.ShopEntry.Type.TOOL));

        // ---- 两个「冷却提示」假商品（0 元，买不了，只用来显示冷却）----
        ItemStack pushCd = new ItemStack(Items.COMMAND_BLOCK);
        pushCd.set(net.minecraft.core.component.DataComponents.ITEM_NAME,
                net.minecraft.network.chat.Component.translatable("itemstack.suika.cooldown.push"));
        entries.add(new ShopEntry(pushCd, 0, dev.doctor4t.wathe.util.ShopEntry.Type.TOOL) {
            @Override
            public boolean onBuy(Player player) {
                return false;
            }

            /**
             * 让 SRE 商店把原版物品冷却（COMMAND_BLOCK 上的击退冷却）纳入显示。
             * 2026-12-14 起 SRE 移除了全局商店冷却回退，未声明此项的条目不再显示冷却时间。
             */
            @Override
            public boolean usesItemCooldownAsShopCooldown() {
                return true;
            }
        });

        ItemStack killCd = new ItemStack(Items.REPEATING_COMMAND_BLOCK);
        killCd.set(net.minecraft.core.component.DataComponents.ITEM_NAME,
                net.minecraft.network.chat.Component.translatable("itemstack.suika.cooldown.kill"));
        entries.add(new ShopEntry(killCd, 0, dev.doctor4t.wathe.util.ShopEntry.Type.TOOL) {
            @Override
            public boolean onBuy(Player player) {
                return false;
            }

            /**
             * 让 SRE 商店把原版物品冷却（REPEATING_COMMAND_BLOCK 上的击杀冷却）纳入显示。
             * 2026-12-14 起 SRE 移除了全局商店冷却回退，未声明此项的条目不再显示冷却时间。
             */
            @Override
            public boolean usesItemCooldownAsShopCooldown() {
                return true;
            }
        });

        entries.addAll(ShopContent.getDefaultKnifeEntries());
        return entries;
    }

    // ---------------------------------------------------------------- 喝酒

    @Override
    public void onDrink(Player player, ItemStack stack) {
        if (stack.getItem() instanceof CocktailItem) {
            player.addEffect(ModEffects.of(MobEffects.CONFUSION, 100, 1, false, false, true));
            if (isSmallScale(player)) {
                player.addEffect(ModEffects.of(MobEffects.MOVEMENT_SPEED, SMALL_EFFECT_TICKS, 1, false, false, true));
            }
        }
    }

    // ---------------------------------------------------------------- 每 tick（撞人 + 状态维持）

    @Override
    public void serverTick(ServerPlayer player) {
        java.util.UUID uuid = player.getUUID();
        if (!PlayerParticipation.isActive(player)) {
            LAST_BIG.remove(uuid);
            LAST_SMALL.remove(uuid);
            return;
        }
        ServerLevel level = player.serverLevel();

        // ★ 检测外部移除体型修饰符（如还原胶囊）：上一 tick 是大 / 小体型、本 tick 已不是
        //   → 立即清掉对应形态维持的效果，表现与原版 restore() 一致
        boolean big = isBigScale(player);
        boolean small = isSmallScale(player);
        if (LAST_BIG.remove(uuid) && !big) {
            player.removeEffect(ModEffects.NO_COLLIDE);
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        if (LAST_SMALL.remove(uuid) && !small) {
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
        }
        if (big) {
            LAST_BIG.add(uuid);
        }
        if (small) {
            LAST_SMALL.add(uuid);
        }

        if (isBigScale(player)) {
            // 1) 变大自动破手铐（与原版一致：只破手铐，
            //    不再清除 MOVE_BANED / TURN_BANED，避免破坏躲猫猫冻结、
            //    阿蒙/操纵师接管、死亡惩罚等全服通用控制机制）
            if (HandCuffsItem.hasHandCuff(player)) {
                HandCuffsItem.breakHandCuff(player);
            }

            // 2) 疾跑冲撞
            if (player.isSprinting()) {
                // 用物品冷却作为冷却指示器（与原版一致）
                boolean killReady = !player.getCooldowns().isOnCooldown(Items.REPEATING_COMMAND_BLOCK);
                boolean pushReady = !player.getCooldowns().isOnCooldown(Items.COMMAND_BLOCK);

                if (killReady || pushReady) {
                    AABB box = player.getBoundingBox();
                    // 本次变大期间已撞死的目标（跨 tick 累计，每次释放变大清零）
                    java.util.Set<java.util.UUID> damaged = DAMAGED_THIS_BIG
                            .computeIfAbsent(player.getUUID(),
                                    k -> java.util.concurrent.ConcurrentHashMap.newKeySet());
                    // 当前 30 秒击杀窗口中已击杀人数（与去重集合分开计数）
                    int burst = BURST_KILLS.getOrDefault(player.getUUID(), 0);
                    boolean pushed = false;

                    for (ServerPlayer other : level.players()) {
                        if (other == player) {
                            continue;
                        }
                        if (!PlayerParticipation.isActive(other)) {
                            continue;
                        }
                        if (!box.intersects(other.getBoundingBox())) {
                            continue;
                        }

                        // ★ 击杀判定：目标身上有定身 + 击杀冷却好了 + 本窗口未满 3 人 + 该目标本次变大未被击杀过
                        boolean hadStun = hasStunDebuff(other);
                        if (hadStun && killReady && burst < MAX_KILLS_PER_BURST
                                && !damaged.contains(other.getUUID())) {
                            GameUtils.killPlayer(other, true, player,
                                    GameConstants.DeathReasons.SUIKA_RUSH);
                            // ★ 「撞到盾也算一次击杀」：无论是否真正死亡，都消耗本窗口的击杀名额（计入 3 人上限）。
                            //   但只有真正死亡才记入 DAMAGED_THIS_BIG（每个目标本次变大只死一次）；
                            //   被护盾/无敌拦截时目标不记入去重，之后再有控、且名额未满时可再次触发击杀。
                            boolean killed = !PlayerParticipation.isActive(other);
                            if (killed) {
                                damaged.add(other.getUUID());
                            }
                            burst++;
                            BURST_KILLS.put(player.getUUID(), burst);
                            if (burst >= MAX_KILLS_PER_BURST) {
                                // 用满 3 个名额 → 30 秒击杀冷却，本 tick 不再继续击杀；
                                // 计数归零，冷却到期后可重新获得 3 个名额（空跑不会重复写冷却）
                                player.getCooldowns().addCooldown(Items.REPEATING_COMMAND_BLOCK,
                                        KILL_COOLDOWN_TICKS);
                                BURST_KILLS.put(player.getUUID(), 0);
                                killReady = false;
                            }
                            if (killed) {
                                continue;
                            }
                            // 未死（撞到盾/无敌）：继续走下面的击退分支
                        }

                        // ★ 击退（原版伊吹效果：击退 + 爆炸粒子，不施加 debuff）
                        if (pushReady) {
                            Vec3 dir = other.position().subtract(player.position())
                                    .multiply(1.0, 0.0, 1.0).normalize().scale(0.5);
                            other.push(dir.x, 0.0, dir.z);
                            other.hurtMarked = true;
                            // 原版爆炸粒子（EXPLOSION_EMITTER）
                            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                                    other.getX(), other.getY() + 1.0, other.getZ(),
                                    1, 0.0, 0.0, 0.0, 0.0);
                            pushed = true;
                        }
                    }

                    if (pushed) {
                        // 击退冷却 2 秒
                        player.getCooldowns().addCooldown(Items.COMMAND_BLOCK, PUSH_COOLDOWN_TICKS);
                    }
                }
            }

            // 3) 变大状态维持：无碰撞体积 + 缓慢
            if (!player.hasEffect(ModEffects.NO_COLLIDE)
                    || player.getEffect(ModEffects.NO_COLLIDE).getDuration() <= 40) {
                player.addEffect(ModEffects.of(ModEffects.NO_COLLIDE, 200, 0, true, false, true));
            }
            if (!player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                    || player.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration() <= 40) {
                player.addEffect(ModEffects.of(MobEffects.MOVEMENT_SLOWDOWN, 200, 0, true, false, true));
            }

        } else if (isSmallScale(player)) {
            // 4) 小体型：速度效果消失则恢复原形（原版判定）
            if (!player.hasEffect(MobEffects.MOVEMENT_SPEED)) {
                restore(player);
            }
        }
    }

    /**
     * 判断玩家身上是否有「定身一类」的 debuff。
     * <p>包括：禁止移动（MOVE_BANED）、禁止转向（TURN_BANED）、手铐。
     */
    private static boolean hasStunDebuff(Player player) {
        return player.hasEffect(ModEffects.MOVE_BANED)
                || player.hasEffect(ModEffects.TURN_BANED)
                || HandCuffsItem.hasHandCuff(player);
    }

    // ---------------------------------------------------------------- 体型

    public static void restore(Player player) {
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.removeModifiers();
        }
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        player.removeEffect(ModEffects.NO_COLLIDE);
    }

    public static boolean isBigScale(Player player) {
        var scale = player.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(BIG_SCALE_ID);
    }

    public static boolean isSmallScale(Player player) {
        var scale = player.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(SMALL_SCALE_ID);
    }

    public static void addBigScale(Player player) {
        restore(player);
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.addTransientModifier(BIG_SCALE);
        }
        // ★ 重置本次变大的「已造成伤害」记录与击杀窗口计数
        DAMAGED_THIS_BIG.put(player.getUUID(), java.util.concurrent.ConcurrentHashMap.newKeySet());
        BURST_KILLS.put(player.getUUID(), 0);
    }

    public static void addSmallScale(Player player) {
        restore(player);
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.addTransientModifier(SMALL_SCALE);
        }
        player.addEffect(ModEffects.of(MobEffects.MOVEMENT_SPEED, SMALL_EFFECT_TICKS, 0, false, false, true));
    }

    // ---------------------------------------------------------------- 角色事件（体型修饰符 / 换局清理）

    /**
     * 注册角色相关全局事件（在角色注册完成后调用一次）。
     * <p>
     * 体型修饰符：与原版一致，只把萃香加入「矮小 / 高大 / 侏儒」的随机分配排除名单
     * （{@code cannotBeAppliedTo}），系统/随机分配不会发给她；
     * 但管理员指令（{@code /forceModifier}、{@code /changeModifier}）走的是强制路径，
     * 不检查该名单，因此仍可以手动发放——这里不再做任何自动撤销。
     */
    public static void registerRoleEvents() {
        // 1) 与原版一致：系统随机分配不会给萃香「矮小 / 高大 / 侏儒」
        applySizeModifierExclusions();
        // 服务端启动时再补一次，确保 SRE 的修饰符已全部注册
        ServerLifecycleEvents.SERVER_STARTING.register(server -> applySizeModifierExclusions());

        // 2) 角色被移除（换职业 / 重开一局）时恢复体型
        ModdedRoleRemoved.EVENT.register((ModdedRoleRemoved) (player, role) -> {
            if (isSuikaRoleId(role)) {
                restore(player);
                DAMAGED_THIS_BIG.remove(player.getUUID());
                BURST_KILLS.remove(player.getUUID());
                LAST_BIG.remove(player.getUUID());
                LAST_SMALL.remove(player.getUUID());
            }
        });

        // 4) 每局重置玩家时：清掉上一局残留的萃香体型 / 冷却
        ResetPlayerEvent.EVENT.register((ResetPlayerEvent) player -> {
            if (isBigScale(player) || isSmallScale(player)) {
                restore(player);
            }
            DAMAGED_THIS_BIG.remove(player.getUUID());
            BURST_KILLS.remove(player.getUUID());
            LAST_BIG.remove(player.getUUID());
            LAST_SMALL.remove(player.getUUID());
        });

        // 5) 对局结束时立即恢复体型（避免结算画面里还是大 / 小体型）
        OnGameEnd.EVENT.register((OnGameEnd) (level, game) -> {
            for (ServerPlayer player : level.players()) {
                if (isBigScale(player) || isSmallScale(player)) {
                    restore(player);
                }
            }
            DAMAGED_THIS_BIG.clear();
            BURST_KILLS.clear();
            LAST_BIG.clear();
            LAST_SMALL.clear();
        });
    }

    /** 把萃香加入「矮小 / 高大 / 侏儒」修饰符的排除名单（与原版 SRE 一致） */
    private static void applySizeModifierExclusions() {
        try {
            SRERole role = SuikaRoleProvider.SUIKA_ROLE;
            if (role == null) {
                return;
            }
            int added = 0;
            for (Object raw : HMLModifiers.MODIFIERS) {
                if (!(raw instanceof SREModifier modifier) || !isSizeModifier(modifier)) {
                    continue;
                }
                if (modifier.cannotBeAppliedTo() == null) {
                    modifier.setCannotBeAppliedTo(new java.util.HashSet<>());
                }
                if (modifier.cannotBeAppliedTo().add(role)) {
                    added++;
                }
            }
            if (added > 0) {
                RolePackMod.LOGGER.info("[Bing] 已将萃香排除在矮小/高大/侏儒体型修饰符之外（{} 个）", added);
            }
        } catch (Throwable t) {
            RolePackMod.LOGGER.warn("[Bing] 注册体型修饰符排除失败: {}", t.toString());
        }
    }

    /** 是否是「矮小 / 高大 / 侏儒」类的体型修饰符 */
    private static boolean isSizeModifier(SREModifier modifier) {
        if (modifier == null || modifier.identifier() == null) {
            return false;
        }
        ResourceLocation id = modifier.identifier();
        String ns = id.getNamespace();
        String path = id.getPath();
        if ("noellesroles".equals(ns) && "dwarf".equals(path)) {
            return true;
        }
        return "stupid_express".equals(ns) && ("tiny".equals(path) || "tall".equals(path));
    }

    /** 角色是否是萃香 */
    private static boolean isSuikaRoleId(SRERole role) {
        return role != null && SuikaRoleProvider.SUIKA_ID.equals(role.identifier());
    }

    // ---------------------------------------------------------------- 技能

    public static boolean handleSkillBig(io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext ctx) {
        var player = ctx.player();
        if (player == null) {
            return false;
        }
        if (isBigScale(player)) {
            // 与原版一致：已经变大时再按 G 无反应（不能取消变大）。
            // 恢复正常体型只能使用还原胶囊（或换职业 / 对局结束）。
            return false;
        }
        addBigScale(player);
        return true;
    }

    public static boolean handleSkillSmall(io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext ctx) {
        var player = ctx.player();
        if (player == null || isSmallScale(player)) {
            return false;
        }
        addSmallScale(player);
        return true;
    }
}
