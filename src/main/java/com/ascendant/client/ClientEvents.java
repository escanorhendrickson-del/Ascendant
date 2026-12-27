package com.ascendant.client;

import com.ascendant.Net;
import com.ascendant.PowerSet;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public class ClientEvents {
    private static final KeyMapping[] KEYS = {
            key("a1", GLFW.GLFW_KEY_Z), key("a2", GLFW.GLFW_KEY_X), key("a3", GLFW.GLFW_KEY_C), key("next", GLFW.GLFW_KEY_V)};

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.ascendant." + name, InputConstants.Type.KEYSYM, code, "key.categories.ascendant");
    }

    @Mod.EventBusSubscriber(modid = "ascendant", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBus {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : KEYS) e.register(k);
        }
        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("hud", (gui, g, pt, w, h) -> hud(g, w, h));
        }
    }

    private static void hud(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (ClientState.flash > 0.01F) {
            int alpha = (int) (Math.min(0.5F, ClientState.flash) * 255);
            g.fill(0, 0, w, h, alpha << 24 | ClientState.flashColor);
        }
        Net.Sync d = ClientState.data;
        if (!d.ascended() || mc.options.hideGui) return;
        PowerSet set = PowerSet.of(d.set());
        int color = 0xFF000000 | set.color;
        int x = 8, y = 8;
        g.fillGradient(x - 4, y - 4, x + 152, y + 66, 0xD0101020, 0x90101020);
        g.fill(x - 4, y - 4, x - 2, y + 66, color);
        g.drawString(mc.font, "§l" + set.title.toUpperCase(), x + 2, y, color);
        g.fill(x + 2, y + 12, x + 142, y + 18, 0xFF303040);
        g.fillGradient(x + 2, y + 12, x + 2 + d.energy() * 140 / 100, y + 18, 0xFFFFFFFF, color);
        for (int i = 0; i < 3; i++) {
            var ab = set.abilities[i];
            int cd = i < d.cooldowns().length ? d.cooldowns()[i] : 0;
            int row = y + 24 + i * 13;
            int text = cd > 0 || d.energy() < ab.cost() ? 0xFF707080 : 0xFFFFFFFF;
            String label = "[" + KEYS[i].getTranslatedKeyMessage().getString() + "] " + ab.name();
            g.drawString(mc.font, label, x + 2, row, text);
            if (cd > 0) g.drawString(mc.font, (cd / 20 + 1) + "s", x + 130, row, color);
        }
    }

    @Mod.EventBusSubscriber(modid = "ascendant", value = Dist.CLIENT)
    public static class ForgeBus {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                ClientState.EFFECTS.clear();
                ClientState.FORMS.clear();
                ClientState.DUMMIES.clear();
                ClientState.data = new Net.Sync(false, 0, 0, new int[3]);
                return;
            }
            if (mc.isPaused()) return;
            for (int i = 0; i < KEYS.length; i++)
                while (KEYS[i].consumeClick()) Net.cast(i);
            ClientState.EFFECTS.removeIf(f -> ++f.age >= f.v.life());
            ClientState.shake *= 0.85F;
            ClientState.flash *= 0.8F;
            for (Player p : mc.level.players()) {
                LivingEntity d = ClientState.dummy(p.getId());
                if (d == null) continue;
                d.tickCount++;
                double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
                d.walkAnimation.update((float) Math.min(1, Math.sqrt(dx * dx + dz * dz) * 4), 0.4F);
            }
        }

        @SubscribeEvent
        public static void camera(ViewportEvent.ComputeCameraAngles e) {
            float s = ClientState.shake;
            if (s < 0.05F) return;
            double t = System.currentTimeMillis() / 18.0;
            e.setPitch(e.getPitch() + (float) Math.sin(t) * s);
            e.setRoll(e.getRoll() + (float) Math.cos(t * 1.3) * s);
        }

        @SubscribeEvent
        public static void player(RenderPlayerEvent.Pre e) {
            Player p = e.getEntity();
            LivingEntity d = ClientState.dummy(p.getId());
            if (d == null) return;
            e.setCanceled(true);
            if (p.isInvisible()) return;
            d.setPos(p.getX(), p.getY(), p.getZ());
            d.setYRot(p.getYRot());
            d.yRotO = p.yRotO;
            d.setXRot(p.getXRot());
            d.xRotO = p.xRotO;
            d.yBodyRot = p.yBodyRot;
            d.yBodyRotO = p.yBodyRotO;
            d.yHeadRot = p.yHeadRot;
            d.yHeadRotO = p.yHeadRotO;
            d.setOnGround(p.onGround());
            Minecraft.getInstance().getEntityRenderDispatcher().render(d, 0, 0, 0, p.getViewYRot(e.getPartialTick()),
                    e.getPartialTick(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
        }
    }
}
