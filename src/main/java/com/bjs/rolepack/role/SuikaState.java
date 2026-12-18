package com.bjs.rolepack.role;

import com.habitrain.core.api.EffectOwnershipApi;
import com.habitrain.core.api.role.v2.RoleKey;
import com.habitrain.core.api.role.v2.state.ResetCause;
import com.habitrain.core.api.role.v2.state.RoleStateApi;
import com.habitrain.core.api.role.v2.state.RoleStateKey;
import com.habitrain.core.api.role.v2.state.RoleStateSpec;
import com.habitrain.core.api.role.v2.state.StateScope;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.player.Player;
import java.util.function.Consumer;
import org.agmas.noellesroles.init.ModEffects;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-only, unsynced PLAYER slot. No player or world references survive a cast. */
final class SuikaState {
    enum Form { NORMAL, BIG, SMALL }
    static final RoleStateSpec<SuikaState> SPEC = RoleStateSpec.of("b_js", "suika_form", SuikaState.class)
            .role(RoleKey.of(SuikaRoleProvider.SUIKA_ID)).scope(StateScope.PLAYER)
            .resetOn(ResetCause.ROLE_LOST, ResetCause.ROUND_END).build();
    static final RoleStateKey<SuikaState> KEY = new RoleStateKey<>(SPEC.id(), SPEC.role(), SPEC.type());
    private static final String SOURCE = SPEC.id().toString();

    Form form = Form.NORMAL;
    final Set<UUID> damaged = new HashSet<>();
    int burst;
    long smallUntil;
    private final Map<Holder<MobEffect>, Applied> effects = new HashMap<>();
    private final Map<Item, Consumer<Player>> indicators = new HashMap<>();
    private record Applied(MobEffectInstance instance, int amplifier, int duration) {}

    static SuikaState peek(ServerPlayer player) {
        return RoleStateApi.instance().getOrNull(KEY, player);
    }

    static SuikaState start(ServerPlayer player) {
        var state = peek(player);
        if (state == null && RoleStateApi.instance().spec(KEY) != null) {
            RoleStateApi.instance().set(KEY, player, new SuikaState());
            state = peek(player); // Disabled entries reject writes. Never apply an untracked form.
        }
        return state;
    }

    void apply(ServerPlayer player, Holder<MobEffect> type, int amplifier, int duration, boolean ambient) {
        var current = player.getEffect(type);
        if (current != null && !owns(type, current)) return;
        if (player.addEffect(ModEffects.of(type, duration, amplifier, ambient, false, true))) {
            EffectOwnershipApi.claim(player, type, SOURCE);
            effects.put(type, new Applied(player.getEffect(type), amplifier, duration));
        }
    }

    private boolean owns(Holder<MobEffect> type, MobEffectInstance current) {
        var applied = effects.get(type);
        return applied != null && current == applied.instance() && current.getAmplifier() == applied.amplifier()
                && current.getDuration() <= applied.duration();
    }

    void indicate(ServerPlayer player, Item item, int ticks) {
        indicators.put(item, ItemCooldownModifierApi.startOwned(player, item, ticks));
    }

    void restoreForm(ServerPlayer player) {
        for (var type : effects.keySet()) {
            var current = player.getEffect(type);
            if (EffectOwnershipApi.releaseIfClaimed(player.getUUID(), type, SOURCE)
                    && current != null && owns(type, current)) player.removeEffect(type);
        }
        effects.clear();
        form = Form.NORMAL;
        smallUntil = 0;
        burst = 0;
        damaged.clear();
    }

    void release(ServerPlayer player) {
        indicators.values().forEach(release -> release.accept(player));
        indicators.clear();
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var big = ability.getSkillState(BingSuikaRole.BIG_SCALE_ID);
        var small = ability.getSkillState(BingSuikaRole.SMALL_SCALE_ID);
        if (big.cooldown > 0 || small.cooldown > 0) {
            if (ability.cooldown == big.cooldown || ability.cooldown == small.cooldown) ability.cooldown = 0;
            big.cooldown = small.cooldown = 0;
            ability.sync();
        }
        RoleStateApi.instance().reset(player, KEY.role(), ResetCause.ROLE_LOST);
    }
}
