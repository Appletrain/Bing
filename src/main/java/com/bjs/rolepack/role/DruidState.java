package com.bjs.rolepack.role;

import com.habitrain.core.api.EffectOwnershipApi;
import com.habitrain.core.api.role.v3.RoleKey;
import com.habitrain.core.api.role.v3.state.ResetCause;
import com.habitrain.core.api.role.v3.state.RoleStateApi;
import com.habitrain.core.api.role.v3.state.RoleStateKey;
import com.habitrain.core.api.role.v3.state.RoleStateSpec;
import com.habitrain.core.api.role.v3.state.StateScope;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 德鲁伊「祭生」服务端状态槽（v3 RoleStateSpec，换局/丢职业自动重置）。
 */
final class DruidState {

    static final RoleStateSpec<DruidState> SPEC = RoleStateSpec.of("b_js", "druid_form", DruidState.class)
            .role(RoleKey.of(DruidRoleProvider.DRUID_ID))
            .scope(StateScope.PLAYER)
            .resetOn(ResetCause.ROLE_LOST, ResetCause.ROUND_END)
            .build();

    static final RoleStateKey<DruidState> KEY = new RoleStateKey<>(SPEC.id(), SPEC.role(), SPEC.type());
    private static final String SOURCE = SPEC.id().toString();

    boolean active;
    DruidAnimalForm animal;
    long endTick;
    ResourceKey<Level> originDim;
    Vec3 originPos;
    float originYRot;
    float originXRot;
    UUID decoyUuid;
    long dogAttackCooldownUntil;
    long catAttackCooldownUntil;

    private final Map<Holder<MobEffect>, Applied> effects = new HashMap<>();

    private record Applied(MobEffectInstance instance, int amplifier, int duration) {}

    static DruidState peek(ServerPlayer player) {
        return RoleStateApi.instance().getOrNull(KEY, player);
    }

    static DruidState start(ServerPlayer player) {
        DruidState state = peek(player);
        if (state == null && RoleStateApi.instance().spec(KEY) != null) {
            RoleStateApi.instance().set(KEY, player, new DruidState());
            state = peek(player);
        }
        return state;
    }

    void applyEffect(ServerPlayer player, Holder<MobEffect> type, int amplifier, int duration, boolean ambient) {
        MobEffectInstance current = player.getEffect(type);
        if (current != null && !owns(type, current)) {
            return;
        }
        if (player.addEffect(ModEffects.of(type, duration, amplifier, ambient, false, true))) {
            EffectOwnershipApi.claim(player, type, SOURCE);
            effects.put(type, new Applied(player.getEffect(type), amplifier, duration));
        }
    }

    private boolean owns(Holder<MobEffect> type, MobEffectInstance current) {
        Applied applied = effects.get(type);
        return applied != null
                && current == applied.instance()
                && current.getAmplifier() == applied.amplifier()
                && current.getDuration() <= applied.duration();
    }

    void clearEffects(ServerPlayer player) {
        for (Holder<MobEffect> type : effects.keySet()) {
            MobEffectInstance current = player.getEffect(type);
            if (EffectOwnershipApi.releaseIfClaimed(player.getUUID(), type, SOURCE)
                    && current != null && owns(type, current)) {
                player.removeEffect(type);
            }
        }
        effects.clear();
    }

    void clearTransformData() {
        active = false;
        animal = null;
        endTick = 0;
        originDim = null;
        originPos = null;
        originYRot = 0;
        originXRot = 0;
        decoyUuid = null;
    }

    void release(ServerPlayer player) {
        clearEffects(player);
        clearTransformData();
        dogAttackCooldownUntil = 0;
        catAttackCooldownUntil = 0;
        RoleStateApi.instance().reset(player, KEY.role(), ResetCause.ROLE_LOST);
    }
}
