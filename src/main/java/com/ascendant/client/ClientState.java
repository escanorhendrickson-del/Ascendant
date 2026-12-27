package com.ascendant.client;

import com.ascendant.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import java.util.*;

public class ClientState {
    public static Net.Sync data = new Net.Sync(false, 0, 0, new int[3]);
    public static final List<Effect> EFFECTS = new ArrayList<>();
    public static final Map<Integer, String> FORMS = new HashMap<>();
    public static final Map<Integer, LivingEntity> DUMMIES = new HashMap<>();
    public static float shake, flash;
    public static int flashColor;

    public static class Effect {
        public final Net.Vfx v;
        public int age;
        public final long seed = new Random().nextLong();
        Effect(Net.Vfx v) { this.v = v; }
    }

    public static void sync(Net.Sync s) { data = s; }

    public static void vfx(Net.Vfx v) {
        if (EFFECTS.size() > 200) EFFECTS.remove(0);
        EFFECTS.add(new Effect(v));
        var player = Minecraft.getInstance().player;
        if (player == null || v.type() == Net.AURA) return;
        double dist = player.position().distanceTo(v.from());
        float power = (float) (Math.min(v.size(), 12) * Math.max(0, 1 - dist / 40));
        if (v.type() == Net.NOVA || v.type() == Net.SHOCKWAVE) {
            shake = Math.max(shake, power * 0.25F);
            flash = Math.max(flash, power * 0.025F);
            flashColor = v.color();
        }
    }

    public static void disguise(Net.Disguise d) {
        DUMMIES.remove(d.entity());
        if (d.type().isEmpty()) FORMS.remove(d.entity());
        else FORMS.put(d.entity(), d.type());
    }

    static LivingEntity dummy(int id) {
        String form = FORMS.get(id);
        var level = Minecraft.getInstance().level;
        if (form == null || level == null) return null;
        LivingEntity cached = DUMMIES.get(id);
        if (cached != null && cached.level() == level) return cached;
        Entity made = EntityType.byString(form).map(t -> (Entity) t.create(level)).orElse(null);
        if (!(made instanceof LivingEntity living)) return null;
        DUMMIES.put(id, living);
        return living;
    }
}
