package com.bjs.rolepack.role;

import com.bjs.rolepack.network.DruidMorphSyncS2CPacket;
import com.habitrain.core.api.EffectOwnershipApi;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 【森林之友】全局效果管理器（任意玩家均可被施加，持续 90 秒）。
 * <ul>
 *   <li>猪：标记为提高吃喝任务刷新概率（可通过 {@link #isPigForm(UUID)} 查询）</li>
 *   <li>狗：速度 I</li>
 *   <li>猫：跳跃提升 I</li>
 *   <li>鸡：时不时发出原版鸡叫声</li>
 * </ul>
 */
public final class ForestFriendState {

    /** 持续时间：90 秒 = 1800 ticks */
    public static final int DURATION_TICKS = 90 * 20;

    private static final String SOURCE = "b_js:forest_friend";

    private static final class Entry {
        final DruidAnimalForm animal;
        long endGameTime;
        long nextCluckGameTime;
        MobEffectInstance applied;
        long appliedUntil;

        Entry(DruidAnimalForm animal, long endGameTime, long nextCluckGameTime) {
            this.animal = animal;
            this.endGameTime = endGameTime;
            this.nextCluckGameTime = nextCluckGameTime;
        }
    }

    private static final Map<UUID, Entry> ACTIVE = new ConcurrentHashMap<>();

    private ForestFriendState() {}

    public static boolean hasEffect(UUID playerUuid) {
        return playerUuid != null && ACTIVE.containsKey(playerUuid);
    }

    public static DruidAnimalForm getAnimal(UUID playerUuid) {
        Entry entry = ACTIVE.get(playerUuid);
        return entry == null ? null : entry.animal;
    }

    public static boolean isPigForm(UUID playerUuid) {
        return getAnimal(playerUuid) == DruidAnimalForm.PIG;
    }

    /**
     * 尝试对目标施加【森林之友】效果。
     * @return true 表示成功施加；false 表示目标已有效果或参数非法（不消耗道具）
     */
    public static boolean tryApply(ServerPlayer source, ServerPlayer target, DruidAnimalForm animal) {
        if (source == null || target == null || animal == null || !animal.isFriendChoice()) {
            return false;
        }
        if (ACTIVE.containsKey(target.getUUID())) {
            source.displayClientMessage(
                    Component.translatable("message.b_js.forest_friend.already_has")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return false;
        }

        long now = target.level().getGameTime();
        long end = now + DURATION_TICKS;
        long firstCluck = now + 80 + target.getRandom().nextInt(80);
        Entry entry = new Entry(animal, end, firstCluck);
        ACTIVE.put(target.getUUID(), entry);

        maintainEffect(target, entry, now);
        // 目标可能正在祭生：按有效形态同步（祭生中保持祭生来源，森林之友待祭生结束后生效）
        syncEffectiveMorph(target.server, target);

        Component animalName = Component.translatable(animal.translationKey());
        target.displayClientMessage(
                Component.translatable("message.b_js.forest_friend.applied_target", animalName)
                        .withStyle(ChatFormatting.GREEN),
                true);
        if (source != target) {
            source.displayClientMessage(
                    Component.translatable("message.b_js.forest_friend.applied_source", target.getName(), animalName)
                            .withStyle(ChatFormatting.GREEN),
                    true);
        }
        return true;
    }

    public static void tickServer(MinecraftServer server) {
        if (ACTIVE.isEmpty() || server == null) {
            return;
        }
        Iterator<Map.Entry<UUID, Entry>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Entry> mapEntry = it.next();
            UUID uuid = mapEntry.getKey();
            Entry entry = mapEntry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                if (entry.applied != null) {
                    EffectOwnershipApi.release(uuid, entry.applied.getEffect(), SOURCE);
                }
                it.remove();
                continue;
            }
            // 死亡 / 离场即清除（避免死后仍保持动物模型）
            if (!PlayerParticipation.isActive(player)) {
                it.remove();
                clearPlayerEffects(player, entry);
                syncEffectiveMorph(server, player);
                continue;
            }
            long now = player.level().getGameTime();
            if (now >= entry.endGameTime) {
                it.remove();
                clearPlayerEffects(player, entry);
                syncEffectiveMorph(server, player);
                continue;
            }

            // 持续维护动物效果
            switch (entry.animal) {
                case DOG, CAT -> maintainEffect(player, entry, now);
                case CHICKEN -> {
                    if (now >= entry.nextCluckGameTime) {
                        player.level().playSound(
                                null,
                                player.getX(), player.getY(), player.getZ(),
                                SoundEvents.CHICKEN_AMBIENT,
                                SoundSource.PLAYERS,
                                1.0f,
                                0.9f + player.getRandom().nextFloat() * 0.25f
                        );
                        entry.nextCluckGameTime = now + 80 + player.getRandom().nextInt(120);
                    }
                }
                default -> {}
            }
        }
    }

    public static void clearForPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Entry removed = ACTIVE.remove(player.getUUID());
        if (removed != null) {
            clearPlayerEffects(player, removed);
            syncEffectiveMorph(player.server, player);
        }
    }

    public static void clearAll(MinecraftServer server) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        // 先清空 ACTIVE 再逐个同步：否则 syncEffectiveMorph 里的 getAnimal 仍返回旧形态，
        // 会再次广播动物形态而不是"恢复原形"，客户端模型就会一直留在动物上。
        List<Map.Entry<UUID, Entry>> snapshot = new ArrayList<>(ACTIVE.entrySet());
        ACTIVE.clear();
        for (Map.Entry<UUID, Entry> entry : snapshot) {
            ServerPlayer player = server != null ? server.getPlayerList().getPlayer(entry.getKey()) : null;
            if (player != null) {
                clearPlayerEffects(player, entry.getValue());
                syncEffectiveMorph(server, player);
            } else if (entry.getValue().applied != null) {
                EffectOwnershipApi.release(entry.getKey(), entry.getValue().applied.getEffect(), SOURCE);
            }
        }
    }

    public static void syncAllToPlayer(ServerPlayer receiver) {
        if (receiver == null) {
            return;
        }
        for (Map.Entry<UUID, Entry> entry : ACTIVE.entrySet()) {
            ServerPlayer target = receiver.server == null ? null
                    : receiver.server.getPlayerList().getPlayer(entry.getKey());
            DruidState state = target == null ? null : DruidState.peek(target);
            if (state != null && state.active && state.animal != null) {
                DruidMorphSyncS2CPacket.sendTo(receiver, entry.getKey(), state.animal, DruidMorphSource.JISHENG);
            } else {
                DruidMorphSyncS2CPacket.sendTo(receiver, entry.getKey(), entry.getValue().animal,
                        DruidMorphSource.FOREST_FRIEND);
            }
        }
    }

    private static void maintainEffect(ServerPlayer player, Entry entry, long now) {
        Holder<MobEffect> type = switch (entry.animal) {
            case DOG -> MobEffects.MOVEMENT_SPEED;
            case CAT -> MobEffects.JUMP;
            default -> null;
        };
        if (type == null) return;
        MobEffectInstance current = player.getEffect(type);
        if (entry.applied != null && !owns(entry, current, now)) {
            EffectOwnershipApi.release(player.getUUID(), type, SOURCE);
            entry.applied = null;
        }
        // 等外部效果自然结束，避免刷新时合并进他人的实例。
        if (current != null && (entry.applied == null || current.getDuration() > 40)) return;
        int duration = (int) Math.min(100L, entry.endGameTime - now);
        if (current != null && current.getDuration() >= duration) return;
        if (player.addEffect(new MobEffectInstance(type, duration, 0, true, false, true))) {
            entry.applied = player.getEffect(type);
            entry.appliedUntil = now + duration;
            EffectOwnershipApi.claim(player, type, SOURCE);
        }
    }

    private static boolean owns(Entry entry, MobEffectInstance current, long now) {
        // 原版可原地更新同级效果，须同时检查实例、强度、标志与到期时间。
        return current != null && current == entry.applied && current.getAmplifier() == 0
                && current.isAmbient() && !current.isVisible() && current.showIcon()
                && !current.isInfiniteDuration() && now + current.getDuration() <= entry.appliedUntil + 1;
    }

    private static void clearPlayerEffects(ServerPlayer player, Entry entry) {
        if (entry.applied == null) return;
        Holder<MobEffect> type = entry.applied.getEffect();
        if (EffectOwnershipApi.releaseIfClaimed(player.getUUID(), type, SOURCE)
                && owns(entry, player.getEffect(type), player.level().getGameTime())) {
            player.removeEffect(type);
        }
    }

    static void syncEffectiveMorph(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null) {
            return;
        }
        DruidState state = DruidState.peek(player);
        if (state != null && state.active && state.animal != null) {
            DruidMorphSyncS2CPacket.broadcast(server, player.getUUID(), state.animal, DruidMorphSource.JISHENG);
        } else {
            DruidAnimalForm friendForm = getAnimal(player.getUUID());
            DruidMorphSyncS2CPacket.broadcast(server, player.getUUID(), friendForm, DruidMorphSource.FOREST_FRIEND);
        }
        // Entity 缓存了 EntityDimensions（bounding box 用缓存），形态变化后必须重算碰撞箱/眼高
        player.refreshDimensions();
    }
}
