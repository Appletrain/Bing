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
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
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
            if (player instanceof ServerPlayer server && isSmallScale(player)) {
                var state = SuikaState.peek(server);
                if (state != null) speed(server, state, 1);
            }
        }
    }

    // ---------------------------------------------------------------- 每 tick（撞人 + 状态维持）

    @Override
    public void serverTick(ServerPlayer player) {
        var state = SuikaState.peek(player);
        if (state == null || state.form == SuikaState.Form.NORMAL) return;
        if (!PlayerParticipation.isActive(player)
                || (state.form == SuikaState.Form.BIG && !isBigScale(player))
                || (state.form == SuikaState.Form.SMALL && !isSmallScale(player))) {
            restore(player);
            return;
        }
        ServerLevel level = player.serverLevel();
        if (state.form == SuikaState.Form.BIG) {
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
                        if (hadStun && killReady && state.burst < MAX_KILLS_PER_BURST
                                && !state.damaged.contains(other.getUUID())) {
                            GameUtils.killPlayer(other, true, player,
                                    GameConstants.DeathReasons.SUIKA_RUSH);
                            // ★ 「撞到盾也算一次击杀」：无论是否真正死亡，都消耗本窗口的击杀名额（计入 3 人上限）。
                            //   但只有真正死亡才记入 本次变大的命中集合（每个目标本次变大只死一次）；
                            //   被护盾/无敌拦截时目标不记入去重，之后再有控、且名额未满时可再次触发击杀。
                            boolean killed = !PlayerParticipation.isActive(other);
                            if (killed) {
                                state.damaged.add(other.getUUID());
                            }
                            if (++state.burst >= MAX_KILLS_PER_BURST) {
                                // 用满 3 个名额 → 30 秒击杀冷却，本 tick 不再继续击杀；
                                // 计数归零，冷却到期后可重新获得 3 个名额（空跑不会重复写冷却）
                                state.indicate(player, Items.REPEATING_COMMAND_BLOCK,
                                        KILL_COOLDOWN_TICKS);
                                state.burst = 0;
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
                        state.indicate(player, Items.COMMAND_BLOCK, PUSH_COOLDOWN_TICKS);
                    }
                }
            }

            // 3) 变大状态维持：无碰撞体积 + 缓慢
            if (!player.hasEffect(ModEffects.NO_COLLIDE)
                    || player.getEffect(ModEffects.NO_COLLIDE).getDuration() <= 40) {
                state.apply(player, ModEffects.NO_COLLIDE, 0, 200, true);
            }
            if (!player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                    || player.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration() <= 40) {
                state.apply(player, MobEffects.MOVEMENT_SLOWDOWN, 0, 200, true);
            }

        } else if (!player.hasEffect(MobEffects.MOVEMENT_SPEED) || level.getGameTime() >= state.smallUntil) {
            restore(player);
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

    /** 切换形态、胶囊和超时保留冷却。离开职业时再释放冷却和玩家槽。 */
    private static void cleanup(ServerPlayer player, boolean leaving) {
        var state = SuikaState.peek(player);
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.removeModifier(BIG_SCALE_ID);
            scale.removeModifier(SMALL_SCALE_ID);
        }
        if (state != null) {
            state.restoreForm(player);
            if (leaving) state.release(player);
        }
    }

    public static void restore(Player player) {
        if (player instanceof ServerPlayer server) cleanup(server, false);
    }

    static void exit(Player player) {
        if (player instanceof ServerPlayer server) cleanup(server, true);
    }

    public static boolean isBigScale(Player player) {
        var scale = player.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(BIG_SCALE_ID);
    }

    public static boolean isSmallScale(Player player) {
        var scale = player.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(SMALL_SCALE_ID);
    }

    private static boolean changeForm(ServerPlayer player, SuikaState.Form form) {
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale == null) return false;
        var state = SuikaState.start(player);
        if (state == null) return false;
        restore(player);
        state.form = form;
        scale.addTransientModifier(form == SuikaState.Form.BIG ? BIG_SCALE : SMALL_SCALE);
        if (form == SuikaState.Form.SMALL) speed(player, state, 0);
        return true;
    }

    private static void speed(ServerPlayer player, SuikaState state, int amplifier) {
        state.smallUntil = player.level().getGameTime() + SMALL_EFFECT_TICKS;
        state.apply(player, MobEffects.MOVEMENT_SPEED, amplifier, SMALL_EFFECT_TICKS, false);
    }

    public static void addBigScale(Player player) {
        if (player instanceof ServerPlayer server) changeForm(server, SuikaState.Form.BIG);
    }

    public static void addSmallScale(Player player) {
        if (player instanceof ServerPlayer server) changeForm(server, SuikaState.Form.SMALL);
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

        PlayerRuleEvents.HANDLE_SUIKA_PILL.register(player -> {
            if (!isSuikaRoleId(SREGameWorldComponent.getInstance(player).getRole(player))) return false;
            restore(player);
            return true;
        });
        ResetPlayerEvent.EVENT.register(BingSuikaRole::exit);

        // Core 在默认阶段释放效果归属表与服务端状态。先处理仍在线的实体。
        var phase = ResourceLocation.fromNamespaceAndPath(NS, "restore_form");
        OnGameEnd.EVENT.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        OnGameEnd.EVENT.register(phase, (level, game) -> level.players().forEach(BingSuikaRole::exit));
        ServerPlayConnectionEvents.DISCONNECT.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ServerPlayConnectionEvents.DISCONNECT.register(phase, (handler, server) -> exit(handler.player));
        ServerLifecycleEvents.SERVER_STOPPING.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ServerLifecycleEvents.SERVER_STOPPING.register(phase, server ->
                server.getPlayerList().getPlayers().forEach(BingSuikaRole::exit));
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

    static boolean handleSkillBig(ServerPlayer player) {
        return player != null && !isBigScale(player) && changeForm(player, SuikaState.Form.BIG);
    }

    static boolean handleSkillSmall(ServerPlayer player) {
        return player != null && !isSmallScale(player) && changeForm(player, SuikaState.Form.SMALL);
    }
}
