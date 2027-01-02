package com.bjs.rolepack.role;

import com.bjs.rolepack.RolePackMod;
import com.bjs.rolepack.item.ForestFriendItem;
import com.bjs.rolepack.network.DruidMorphSyncS2CPacket;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.contract.client.PlayerDimensionsAndRenderApi;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import io.wifi.starrailexpress.event.EarlyKillPlayer;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 德鲁伊（{@code b_js:druid}）—— 平民阵营。
 * <ul>
 *   <li><b>主动技能「祭生」</b>（持续 45 秒 / 冷却 90 秒 / 半径 30 格）：
 *       原地留下玩家假身，化身为随机动物（狗/猫/鸡/猪/牛/羊）；
 *       假身受击或动物受伤均直接结束技能。化身期间不能捡物品、不能使用道具，可以开关门。</li>
 *   <li><b>商店【森林之友】</b>（150 金币）：右键玩家（空放选自己）弹出 4 选 1 界面。</li>
 * </ul>
 */
public class BingDruidRole extends NormalRole {

    public static final ResourceLocation JISHENG_SKILL_ID =
            ResourceLocation.fromNamespaceAndPath(RolePackMod.MOD_ID, "druid_jisheng");

    private static final ResourceLocation VANILLA_OVERRIDE_PICKUP_BLOCK_ID =
            ResourceLocation.fromNamespaceAndPath("vanilla_override", "pickup_block");

    // SRE 的武器口径（TMMItemTags 在 api/role-api classifier 里被裁剪，这里直接按同名 tag 取）
    private static final TagKey<Item> SRE_WEAPON_GUNS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("starrailexpress", "guns"));
    private static final TagKey<Item> SRE_WEAPON_KNIVES =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("starrailexpress", "knives"));
    private static final TagKey<Item> SRE_WEAPON_BOWS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("starrailexpress", "bows"));

    private static final String DECOY_TAG_PREFIX = "b_js_druid_decoy:";

    /** 「祭生」持续时间：45 秒 = 900 ticks */
    public static final int JISHENG_DURATION_TICKS = 45 * 20;
    /** 「祭生」冷却时间：90 秒 = 1800 ticks */
    public static final int JISHENG_COOLDOWN_TICKS = 90;
    /** 「祭生」活动半径：30 格 */
    public static final double JISHENG_MAX_RADIUS = 30.0D;
    /** 狗左键缓慢 I 时长：3 秒 = 60 ticks */
    private static final int DOG_SLOW_TICKS = 3 * 20;
    /** 狗左键攻击冷却：15 秒 = 300 ticks */
    private static final int DOG_ATTACK_COOLDOWN_TICKS = 15 * 20;
    /** 猫左键抓击冷却：2 秒 = 40 ticks */
    private static final int CAT_ATTACK_COOLDOWN_TICKS = 40;
    /** 猫左键抓击距离：2 格 */
    private static final double CAT_ATTACK_RANGE = 2.0D;
    /** 猫左键击退强度（原版疾跑击退约 0.4） */
    private static final double CAT_KNOCKBACK_STRENGTH = 0.8D;
    /** 【森林之友】售价 */
    public static final int FOREST_FRIEND_PRICE = 150;

    /** 假身实体 UUID → 所属德鲁伊玩家 UUID */
    private static final Map<UUID, UUID> DECOY_OWNERS = new ConcurrentHashMap<>();
    /** 森林之友猫形态：空手左键老吴音效的冷却到期时间（gameTime）。 */
    private static final Map<UUID, Long> FOREST_CAT_SOUND_UNTIL = new ConcurrentHashMap<>();
    /** 森林之友猫形态：空手左键老吴音效的节流冷却（0.8 秒 = 16 ticks；该形态没有击退） */
    private static final int FOREST_CAT_SOUND_COOLDOWN_TICKS = 16;
    /** 「老吴内个」音效的专属冷却：播过之后 5 秒内不再随机到它（改播老吴）。 */
    private static final long CAT_NEIGE_COOLDOWN_TICKS = 5 * 20;
    private static final Map<UUID, Long> CAT_NEIGE_READY_AT = new ConcurrentHashMap<>();
    /** 猫击退致死的归因窗口：120 ticks（6 秒） */
    private static final int CAT_KNOCKBACK_CREDIT_TICKS = 120;
    /** 受害者 UUID → 最近一次被祭生猫击退的德鲁伊与到期 gameTime（供 SRE 小脑归因） */
    private static final Map<UUID, CatKnockbackCredit> CAT_KNOCKBACK_CREDITS = new ConcurrentHashMap<>();
    private record CatKnockbackCredit(UUID attacker, long expiresAtGameTime) {
    }
    private static boolean eventsRegistered;

    public BingDruidRole(ResourceLocation id,
                         int color,
                         boolean innocent,
                         boolean neutral,
                         SRERole.MoodType moodType,
                         int maxSprintTime,
                         boolean canSeeTime) {
        super(id, color, innocent, neutral, moodType, maxSprintTime, canSeeTime);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        if (ForestFriendItem.FOREST_FRIEND != null) {
            entries.add(new ShopEntry(
                    new ItemStack(ForestFriendItem.FOREST_FRIEND),
                    FOREST_FRIEND_PRICE,
                    dev.doctor4t.wathe.util.ShopEntry.Type.TOOL
            ));
        }
        return entries;
    }

    /** 主动技能「祭生」触发入口（toggleable：技能期间再按一次 G 可主动结束）。 */
    public static boolean handleSkillJisheng(RoleSkill.RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || !PlayerParticipation.isActive(player)) {
            return false;
        }
        DruidState state = DruidState.start(player);
        if (state == null) {
            return false;
        }
        // 已在祭生状态中：再按一次 G 视为提前结束技能（toggleable 下冷却中也会走到这里）
        if (state.active) {
            endJisheng(player, state);
            return true;
        }
        // 技能已结束但还在冷却中：再按 G 不能重新开启
        // （RoleSkillContext 的 skillReady() 在 api classifier 里被裁掉了，直接读 SkillState）
        var skillState = context.abilityCCA().getSkillState(JISHENG_SKILL_ID);
        if (skillState != null && (skillState.cooldown > 0
                || (skillState.charges != -1 && skillState.charges <= 0))) {
            return false;
        }

        DruidAnimalForm chosen = DruidAnimalForm.JISHENG_POOL[
                player.getRandom().nextInt(DruidAnimalForm.JISHENG_POOL.length)];
        startJisheng(player, state, chosen);
        return true;
    }

    private static void startJisheng(ServerPlayer player, DruidState state, DruidAnimalForm animal) {
        ServerLevel level = player.serverLevel();
        Vec3 origin = player.position();

        // 在释放技能原地放置玩家样式的假身（玩家皮肤模型）
        PuppeteerBodyEntity decoy = spawnDecoy(level, player, origin);
        UUID decoyUuid = decoy != null ? decoy.getUUID() : null;
        if (decoyUuid != null) {
            DECOY_OWNERS.put(decoyUuid, player.getUUID());
        }

        state.active = true;
        state.animal = animal;
        state.endTick = level.getGameTime() + JISHENG_DURATION_TICKS;
        state.originDim = level.dimension();
        state.originPos = origin;
        state.originYRot = player.getYRot();
        state.originXRot = player.getXRot();
        state.decoyUuid = decoyUuid;

        // 碰撞箱与第一人称眼高改由 PlayerDimensionsAndRenderApi.DIMENSIONS 提供（见 activeAnimalForm）

        // 复用 vanilla_override:pickup_block（拾取障碍）禁止捡物品（软依赖，无则 serverTick 兜底）
        Optional<Holder.Reference<MobEffect>> pickupBlock =
                BuiltInRegistries.MOB_EFFECT.getHolder(VANILLA_OVERRIDE_PICKUP_BLOCK_ID);
        pickupBlock.ifPresent(holder -> state.applyEffect(player, holder, 0, JISHENG_DURATION_TICKS + 20, true));

        // 动物专属被动
        switch (animal) {
            case CAT -> state.applyEffect(player, MobEffects.JUMP, 0, JISHENG_DURATION_TICKS + 20, true);
            case CHICKEN -> state.applyEffect(player, MobEffects.MOVEMENT_SPEED, 0, JISHENG_DURATION_TICKS + 20, true);
            default -> {}
        }

        // 同步模型到全部客户端
        DruidMorphSyncS2CPacket.broadcast(player.server, player.getUUID(), animal, DruidMorphSource.JISHENG);
        player.refreshDimensions();
    }

    private static PuppeteerBodyEntity spawnDecoy(ServerLevel level, ServerPlayer player, Vec3 pos) {
        // ModEntities.PUPPETEER_BODY 不在 API classifier 里，按注册名取实体类型
        EntityType<?> rawType = BuiltInRegistries.ENTITY_TYPE.get(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "puppeteer_body"));
        if (rawType == null) {
            return null;
        }
        @SuppressWarnings("unchecked")
        EntityType<? extends LivingEntity> type = (EntityType<? extends LivingEntity>) rawType;
        PuppeteerBodyEntity body = new PuppeteerBodyEntity(type, level);
        body.setPos(pos.x, pos.y, pos.z);
        body.setYRot(player.getYRot());
        body.setXRot(player.getXRot());
        body.setOwner(player); // 玩家皮肤档案 + 名字
        body.addTag(DECOY_TAG_PREFIX + player.getUUID());
        level.addFreshEntity(body);
        return body;
    }

    @Override
    public void serverTick(ServerPlayer player) {
        DruidState state = DruidState.peek(player);
        if (state == null || !state.active) {
            return;
        }
        if (!PlayerParticipation.isActive(player)) {
            endJisheng(player, state);
            return;
        }

        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        // 假身被击杀/移除（爆炸等致死伤害）→ 祭生中断
        if (state.decoyUuid != null) {
            Entity decoy = level.getEntity(state.decoyUuid);
            if (decoy == null || decoy.isRemoved()) {
                endJisheng(player, state);
                return;
            }
        }
        if (now >= state.endTick) {
            endJisheng(player, state);
            return;
        }

        // 距离限制：不得超过本体假身半径 30 格
        if (state.originPos != null && state.originDim != null && level.dimension().equals(state.originDim)) {
            double distSq = player.position().distanceToSqr(state.originPos);
            if (distSq > JISHENG_MAX_RADIUS * JISHENG_MAX_RADIUS) {
                Vec3 dir = player.position().subtract(state.originPos).normalize().scale(JISHENG_MAX_RADIUS - 0.5D);
                Vec3 clamped = state.originPos.add(dir);
                player.teleportTo(level, clamped.x, clamped.y, clamped.z,
                        Set.of(), player.getYRot(), player.getXRot());
            }
        }

        // 兜底：若当前环境未安装 vanilla_override（无 pickup_block 效果），延后附近掉落物拾取
        boolean hasPickupBlock = BuiltInRegistries.MOB_EFFECT.containsKey(VANILLA_OVERRIDE_PICKUP_BLOCK_ID);
        if (!hasPickupBlock) {
            AABB near = player.getBoundingBox().inflate(2.2D);
            for (ItemEntity itemEntity : level.getEntitiesOfClass(ItemEntity.class, near)) {
                itemEntity.setPickUpDelay(10);
            }
        }
    }

    public static void endJisheng(ServerPlayer player, DruidState state) {
        if (player == null || state == null || !state.active) {
            return;
        }
        Vec3 origin = state.originPos;
        ResourceKey<Level> originDim = state.originDim;
        float yRot = state.originYRot;
        float xRot = state.originXRot;
        UUID decoyUuid = state.decoyUuid;

        state.clearEffects(player);
        state.clearTransformData();
        removeDecoy(player.server, decoyUuid);

        // 将玩家传送回假身原地（死亡/离场时不传送）
        if (origin != null && originDim != null && player.server != null
                && player.isAlive() && PlayerParticipation.isActive(player)) {
            ServerLevel targetLevel = player.server.getLevel(originDim);
            if (targetLevel != null) {
                player.teleportTo(targetLevel, origin.x, origin.y, origin.z, Set.of(), yRot, xRot);
            }
        }

        // 若身上同时带有【森林之友】，结束祭生后切回森林之友模型；否则恢复玩家模型
        ForestFriendState.syncEffectiveMorph(player.server, player);
    }

    public static void exit(ServerPlayer player) {
        if (player == null) {
            return;
        }
        clearCatKnockbackCredits(player.getUUID());
        DruidState state = DruidState.peek(player);
        if (state != null) {
            if (state.active) {
                endJisheng(player, state);
            }
            state.release(player);
        }
    }

    private static void clearCatKnockbackCredits(UUID playerId) {
        CAT_KNOCKBACK_CREDITS.entrySet().removeIf(entry ->
                entry.getKey().equals(playerId) || entry.getValue().attacker().equals(playerId));
    }

    private static void removeDecoy(MinecraftServer server, UUID decoyUuid) {
        if (decoyUuid == null) {
            return;
        }
        DECOY_OWNERS.remove(decoyUuid);
        if (server == null) {
            return;
        }
        for (ServerLevel lvl : server.getAllLevels()) {
            Entity entity = lvl.getEntity(decoyUuid);
            if (entity != null) {
                entity.discard();
                return;
            }
        }
    }

    /**
     * 「祭生」动物形态：服务端读 DruidState，客户端只认同步来源为祭生的形态（getJishengForm）。
     * DIMENSIONS 中祭生使用动物碰撞箱与动物眼高；森林之友另由 activeForestFriendForm() 只调整眼高。
     */
    public static DruidAnimalForm activeAnimalForm(Player player) {
        if (player == null) {
            return null;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            DruidState state = DruidState.peek(serverPlayer);
            return state != null && state.active ? state.animal : null;
        }
        return com.bjs.rolepack.client.DruidAnimalRenderState.getJishengForm(player.getUUID());
    }

    /** 当前玩家的【森林之友】形态（仅用于降低眼高，不改碰撞箱宽高）。 */
    public static DruidAnimalForm activeForestFriendForm(Player player) {
        if (player == null) {
            return null;
        }
        if (player instanceof ServerPlayer) {
            return ForestFriendState.getAnimal(player.getUUID());
        }
        return com.bjs.rolepack.client.DruidAnimalRenderState.getForestFriendForm(player.getUUID());
    }

    /** 动物形态统一眼高计算（祭生与森林之友共用）：1.62 × eyeScale，牛/羊额外抬高 0.15。 */
    private static float animalEyeHeight(net.minecraft.world.entity.EntityDimensions current, DruidAnimalForm form) {
        float eye = current.eyeHeight() * (float) form.eyeScale();
        if (form == DruidAnimalForm.COW || form == DruidAnimalForm.SHEEP) {
            eye += 0.15F;
        }
        return eye;
    }

    private static final ResourceLocation FAKE_KNIFE_ID = ResourceLocation.fromNamespaceAndPath("noellesroles", "fake_knife");

    /** SRE 的武器口径：枪 / 刀 / 弓（以及 TrainWeapon 标记物品，排除假刀道具）。 */
    private static boolean isWeaponAttack(Player attacker) {
        if (attacker == null) {
            return false;
        }
        ItemStack mainHand = attacker.getMainHandItem();
        if (FAKE_KNIFE_ID.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mainHand.getItem()))) {
            return false;
        }
        return mainHand.is(SRE_WEAPON_GUNS)
                || mainHand.is(SRE_WEAPON_KNIVES)
                || mainHand.is(SRE_WEAPON_BOWS)
                || mainHand.getItem() instanceof SREItemProperties.TrainWeapon;
    }

    /**
     * 猫音效：每次有效攻击必出声。若「老吴内个」不在 5 秒专属冷却内 → 50% 播它并开始 5 秒冷却；
     * 否则（骰子没中 / 还在冷却）播老的「老吴」。
     */
    private static void playCatSound(Level level, ServerPlayer attacker, double x, double y, double z) {
        if (DruidSounds.CAT_LAOWU == null) {
            return;
        }
        long now = level.getGameTime();
        boolean neigeReady = now >= CAT_NEIGE_READY_AT.getOrDefault(attacker.getUUID(), 0L);
        if (neigeReady && DruidSounds.CAT_LAOWU_NEIGE != null && level.getRandom().nextBoolean()) {
            CAT_NEIGE_READY_AT.put(attacker.getUUID(), now + CAT_NEIGE_COOLDOWN_TICKS);
            level.playSound(null, x, y, z, DruidSounds.CAT_LAOWU_NEIGE, SoundSource.PLAYERS, 1.0f, 1.0f);
        } else {
            level.playSound(null, x, y, z, DruidSounds.CAT_LAOWU, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
    }

    public static boolean isInJisheng(Player player) {
        if (player == null) {
            return false;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            DruidState state = DruidState.peek(serverPlayer);
            return state != null && state.active;
        }
        // 客户端：靠 morph 同步包里的 jisheng 标记判断（森林之友形态不算）
        return com.bjs.rolepack.client.DruidAnimalRenderState.isJisheng(player.getUUID());
    }

    /** SRE 枪械（onUseGun）在祭生动物形态下禁用；森林之友形态不禁用。 */
    @Override
    public boolean onUseGun(Player player) {
        return !isInJisheng(player);
    }

    public static boolean isDruid(ServerPlayer player) {
        if (player == null || player.level() == null) {
            return false;
        }
        SREGameWorldComponent world = SREGameWorldComponent.KEY.getNullable(player.level());
        return world != null && DruidRoleProvider.DRUID_ROLE != null
                && world.isRole(player, DruidRoleProvider.DRUID_ROLE);
    }

    public static void registerRoleEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;

        // 0) 动物形态：
        // - 祭生：碰撞箱 = 动物尺寸，眼高 = 1.62×eyeScale（牛/羊 +0.15）
        // - 森林之友：碰撞箱保持原版人形（current 的宽高不变），只把眼高改为与祭生一致
        PlayerDimensionsAndRenderApi.DIMENSIONS.register((player, pose, current) -> {
            DruidAnimalForm jishengForm = activeAnimalForm(player);
            if (jishengForm != null) {
                return jishengForm.entityType().getDimensions().withEyeHeight(animalEyeHeight(current, jishengForm));
            }
            DruidAnimalForm friendForm = activeForestFriendForm(player);
            if (friendForm != null) {
                return current.withEyeHeight(animalEyeHeight(current, friendForm));
            }
            return current;
        });

        // 1) 每 tick 驱动【森林之友】效果
        ServerTickEvents.END_SERVER_TICK.register(ForestFriendState::tickServer);

        // 2) 玩家加入时同步当前已激活的变形外观
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ForestFriendState.syncAllToPlayer(handler.player));

        // 3) 玩家断线清理
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            exit(handler.player);
            ForestFriendState.clearForPlayer(handler.player);
        });

        // 4) 攻击拦截：猫/狗动物攻击能力 + 攻击假身直接结束技能
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() || !(player instanceof ServerPlayer attacker)) {
                return InteractionResult.PASS;
            }

            // 攻击了某个德鲁伊的原地假身 → 仅武器攻击才结束该德鲁伊的祭生技能（拳头无效）
            UUID ownerUuid = DECOY_OWNERS.get(entity.getUUID());
            if (ownerUuid != null) {
                if (isWeaponAttack(attacker)) {
                    ServerPlayer owner = attacker.server.getPlayerList().getPlayer(ownerUuid);
                    if (owner != null) {
                        DruidState ownerState = DruidState.peek(owner);
                        if (ownerState != null && ownerState.active) {
                            endJisheng(owner, ownerState);
                        }
                    } else {
                        removeDecoy(attacker.server, entity.getUUID());
                    }
                }
                return InteractionResult.FAIL;
            }

            // 德鲁伊祭生形态下的左键攻击玩家行为
            DruidState state = DruidState.peek(attacker);
            if (state != null && state.active && state.animal != null && entity instanceof ServerPlayer target) {
                long now = world.getGameTime();
                if (state.animal == DruidAnimalForm.DOG) {
                    if (now >= state.dogAttackCooldownUntil) {
                        state.dogAttackCooldownUntil = now + DOG_ATTACK_COOLDOWN_TICKS;
                        target.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN, DOG_SLOW_TICKS, 0, false, true, true));
                    }
                    // 无伤害、无击退
                    return InteractionResult.FAIL;
                }
                if (state.animal == DruidAnimalForm.CAT) {
                    // 距离 2 格内才能抓击
                    if (attacker.distanceToSqr(target) > CAT_ATTACK_RANGE * CAT_ATTACK_RANGE) {
                        return InteractionResult.FAIL;
                    }
                    if (now >= state.catAttackCooldownUntil) {
                        state.catAttackCooldownUntil = now + CAT_ATTACK_COOLDOWN_TICKS;
                        // knockback 内部是减去传入向量，所以要传「目标→攻击者」方向（attacker - target）才把目标推离
                        target.knockback(CAT_KNOCKBACK_STRENGTH,
                                attacker.getX() - target.getX(),
                                attacker.getZ() - target.getZ());
                        target.hurtMarked = true;
                        // 记录猫击退归因：受害者因掉虚空/出界/掉出火车死亡时算到德鲁伊头上（SRE 小脑判定）
                        CAT_KNOCKBACK_CREDITS.put(target.getUUID(),
                                new CatKnockbackCredit(attacker.getUUID(), now + CAT_KNOCKBACK_CREDIT_TICKS));
                        playCatSound(world, attacker, target.getX(), target.getY(), target.getZ());
                    }
                    return InteractionResult.FAIL;
                }
            }
            // 祭生动物形态（除上面狗/猫的特殊左键外）不能攻击
            if (state != null && state.active) {
                return InteractionResult.FAIL;
            }

            // 森林之友的猫形态：空手左键只触发老吴音效（无击退、无伤害）
            if (attacker.getMainHandItem().isEmpty()
                    && ForestFriendState.getAnimal(attacker.getUUID()) == DruidAnimalForm.CAT) {
                long now = world.getGameTime();
                Long until = FOREST_CAT_SOUND_UNTIL.get(attacker.getUUID());
                if (until == null || now >= until) {
                    FOREST_CAT_SOUND_UNTIL.put(attacker.getUUID(), now + FOREST_CAT_SOUND_COOLDOWN_TICKS);
                    playCatSound(world, attacker, entity.getX(), entity.getY(), entity.getZ());
                }
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        // 5) 祭生期间动物形态受到「致死伤害」→ 才打断技能
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer serverPlayer && amount > 0.0f
                    && amount >= serverPlayer.getHealth()) {
                DruidState state = DruidState.peek(serverPlayer);
                if (state != null && state.active) {
                    endJisheng(serverPlayer, state);
                    return false; // 技能已打断，这次伤害不再结算到恢复本体的玩家身上
                }
            }
            return true;
        });

        // 5b) SRE 的枪/刀击杀走 GameUtils.killPlayer（不经过 ALLOW_DAMAGE）→ 祭生动物形态只打断技能，取消击杀；
        //     但小脑处死（shot_innocent）无视祭生保护：结束祭生后照常结算，德鲁伊会被处死
        PlayerEliminationEvents.BEFORE_KILL.register(attempt -> {
            if (attempt.victim() instanceof ServerPlayer victim) {
                DruidState state = DruidState.peek(victim);
                if (state != null && state.active) {
                    boolean xiaonaoPunishment = GameConstants.DeathReasons.SHOT_INNOCENT.equals(attempt.reason());
                    endJisheng(victim, state);
                    return xiaonaoPunishment ? attempt : null;
                }
            }
            return attempt;
        });

        // 5c) 猫击退导致的掉虚空/出界/掉出火车死亡 → 把击杀归因给德鲁伊（与 SRE 皮革猪/噪音制造者同一入口），
        //     双方都是好人时 SRE 会走小脑误杀判定
        EarlyKillPlayer.FIND_KILLER_EVENT.register((victim, originalKiller, deathReason, forceDeath) -> {
            if (forceDeath || originalKiller != null) {
                return null;
            }
            if (!(victim instanceof ServerPlayer serverVictim)) {
                return null;
            }
            if (!GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) {
                return null;
            }
            CatKnockbackCredit credit = CAT_KNOCKBACK_CREDITS.get(serverVictim.getUUID());
            if (credit == null) {
                return null;
            }
            ServerLevel level = serverVictim.serverLevel();
            long now = level.getGameTime();
            if (now > credit.expiresAtGameTime()) {
                CAT_KNOCKBACK_CREDITS.remove(serverVictim.getUUID(), credit);
                return null;
            }
            SREGameWorldComponent world = SREGameWorldComponent.KEY.getNullable(level);
            if (world == null || !world.isRunning()) {
                return null;
            }
            if (!world.isInnocent(serverVictim)) {
                CAT_KNOCKBACK_CREDITS.remove(serverVictim.getUUID(), credit);
                return null;
            }
            ServerPlayer attacker = level.getServer().getPlayerList().getPlayer(credit.attacker());
            if (attacker == null || attacker.level() != level || !isDruid(attacker)
                    || !GameUtils.isPlayerAliveAndSurvival(attacker)) {
                return null;
            }
            CAT_KNOCKBACK_CREDITS.remove(serverVictim.getUUID(), credit);
            return attacker;
        });

        // 6) 祭生期间禁止使用道具
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (isInJisheng(player)) {
                return InteractionResultHolder.fail(player.getItemInHand(hand));
            }
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        });

        // 7) 祭生期间允许开关门，禁止其他方块交互
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (isInJisheng(player)) {
                BlockPos pos = hitResult.getBlockPos();
                Block block = world.getBlockState(pos).getBlock();
                if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                        || block instanceof DoorPartBlock) { // DoorPartBlock = SRE 的小门/车门等
                    return InteractionResult.PASS;
                }
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        // 8) 换局 / 重置玩家清理
        ResetPlayerEvent.EVENT.register((ResetPlayerEvent) player -> {
            if (player instanceof ServerPlayer serverPlayer) {
                exit(serverPlayer);
                ForestFriendState.clearForPlayer(serverPlayer);
            }
        });

        OnGameEnd.EVENT.register((OnGameEnd) (level, game) -> {
            if (level.getServer() != null) {
                for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                    exit(player);
                }
            }
            ForestFriendState.clearAll(level.getServer());
            DECOY_OWNERS.clear();
            CAT_KNOCKBACK_CREDITS.clear();
        });
    }
}
