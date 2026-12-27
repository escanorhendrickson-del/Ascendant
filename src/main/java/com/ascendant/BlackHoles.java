package com.ascendant;

import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid = Ascendant.ID)
public class BlackHoles {
    private static class Hole {
        ServerPlayer owner; ServerLevel level; Vec3 pos; int life = 100;
    }
    private static final List<Hole> HOLES = new ArrayList<>();

    static void add(ServerPlayer p, Vec3 pos) {
        Hole h = new Hole();
        h.owner = p; h.level = p.serverLevel(); h.pos = pos;
        HOLES.add(h);
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent e) { HOLES.clear(); }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (Iterator<Hole> it = HOLES.iterator(); it.hasNext(); ) {
            Hole h = it.next();
            for (LivingEntity e : h.level.getEntitiesOfClass(LivingEntity.class, new AABB(h.pos, h.pos).inflate(14))) {
                if (e == h.owner || e.isSpectator()) continue;
                if (e instanceof Player o && (o.isCreative() || !h.owner.canHarmPlayer(o))) continue;
                Vec3 pull = h.pos.subtract(e.position());
                e.setDeltaMovement(e.getDeltaMovement().scale(0.7).add(pull.normalize().scale(0.3)));
                e.hurtMarked = true;
                if (pull.length() < 3 && h.life % 10 == 0) e.hurt(h.level.damageSources().magic(), 8);
            }
            if (--h.life <= 0) it.remove();
        }
    }
}
