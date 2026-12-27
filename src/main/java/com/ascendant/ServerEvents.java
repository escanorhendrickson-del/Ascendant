package com.ascendant;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Ascendant.ID)
public class ServerEvents {
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !PlayerData.ascended(p)) return;
        CompoundTag d = PlayerData.get(p);
        if (p.tickCount % 5 == 0) {
            d.putInt("energy", Math.min(100, d.getInt("energy") + 2));
            Net.sync(p);
        }
        if (p.tickCount % 10 == 0) Net.aura(p, PowerSet.of(d.getInt("set")).color);
        if (p.tickCount % 20 == 0) {
            passive(p, MobEffects.DAMAGE_BOOST, 1);
            passive(p, MobEffects.MOVEMENT_SPEED, 1);
            passive(p, MobEffects.DAMAGE_RESISTANCE, 1);
            passive(p, MobEffects.REGENERATION, 1);
            passive(p, MobEffects.FIRE_RESISTANCE, 0);
        }
    }

    private static void passive(ServerPlayer p, MobEffect effect, int amp) {
        p.addEffect(new MobEffectInstance(effect, 60, amp, true, false, false));
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && PlayerData.ascended(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void target(LivingChangeTargetEvent e) {
        if (!(e.getEntity() instanceof Mob m) || e.getNewTarget() == null) return;
        CompoundTag d = m.getPersistentData();
        long now = m.level().getGameTime();
        boolean isOwner = d.hasUUID("ascOwner") && d.getLong("ascUntil") > now
                && d.getUUID("ascOwner").equals(e.getNewTarget().getUUID());
        if (isOwner || d.getLong("ascCalm") > now) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void thrall(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Mob m) || m.level().isClientSide || m.tickCount % 20 != 0) return;
        CompoundTag d = m.getPersistentData();
        if (!d.hasUUID("ascOwner")) return;
        if (d.getLong("ascUntil") <= m.level().getGameTime()) {
            d.remove("ascOwner");
            m.setTarget(null);
            return;
        }
        if (m.getTarget() != null && m.getTarget().isAlive()) return;
        m.level().getEntitiesOfClass(Mob.class, m.getBoundingBox().inflate(16),
                        o -> o != m && o instanceof Enemy && !o.getPersistentData().hasUUID("ascOwner"))
                .stream().min(java.util.Comparator.comparingDouble(m::distanceToSqr))
                .ifPresent(m::setTarget);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Abilities.release(p);
            Abilities.setDisguise(p, "");
        }
    }

    private static void refresh(ServerPlayer p) {
        CompoundTag d = PlayerData.get(p);
        if (d.getBoolean("flight")) Abilities.setFlight(p, true);
        Net.disguise(p, d.getString("form"));
        Net.sync(p);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) refresh(p);
    }
    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) refresh(p);
    }
    @SubscribeEvent
    public static void changed(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) refresh(p);
    }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) Abilities.forget(p);
    }
    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer about)
            Net.disguiseTo(viewer, about, PlayerData.get(about).getString("form"));
    }
}
