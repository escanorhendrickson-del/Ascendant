package com.ascendant;

import com.ascendant.client.ClientState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

public class Net {
    public static final int BEAM = 0, SHOCKWAVE = 1, NOVA = 2, BOLT = 3, VORTEX = 4, PILLAR = 5, AURA = 6, TENDRIL = 7, RIFT = 8;

    private static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Ascendant.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** slot 0-2 casts an ability, slot 3 cycles the power set. */
    public record Cast(int slot) {}
    public record Sync(boolean ascended, int set, int energy, int[] cooldowns) {}
    public record Vfx(int type, Vec3 from, Vec3 to, int color, float size, int life, int entity) {}
    public record Disguise(int entity, String type) {}

    static void register() {
        CH.messageBuilder(Cast.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.slot))
                .decoder(b -> new Cast(b.readVarInt()))
                .consumerMainThread((m, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null) Abilities.handle(p, m.slot);
                }).add();
        CH.messageBuilder(Sync.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> {
                    b.writeBoolean(m.ascended); b.writeVarInt(m.set); b.writeVarInt(m.energy); b.writeVarIntArray(m.cooldowns);
                })
                .decoder(b -> new Sync(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarIntArray()))
                .consumerMainThread((m, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.sync(m)))
                .add();
        CH.messageBuilder(Vfx.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> {
                    b.writeVarInt(m.type); vec(b, m.from); vec(b, m.to); b.writeInt(m.color);
                    b.writeFloat(m.size); b.writeVarInt(m.life); b.writeInt(m.entity);
                })
                .decoder(b -> new Vfx(b.readVarInt(), vec(b), vec(b), b.readInt(), b.readFloat(), b.readVarInt(), b.readInt()))
                .consumerMainThread((m, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.vfx(m)))
                .add();
        CH.messageBuilder(Disguise.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeInt(m.entity); b.writeUtf(m.type); })
                .decoder(b -> new Disguise(b.readInt(), b.readUtf()))
                .consumerMainThread((m, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.disguise(m)))
                .add();
    }

    private static void vec(FriendlyByteBuf b, Vec3 v) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }
    private static Vec3 vec(FriendlyByteBuf b) { return new Vec3(b.readDouble(), b.readDouble(), b.readDouble()); }

    public static void cast(int slot) { CH.sendToServer(new Cast(slot)); }

    public static void sync(ServerPlayer p) {
        var d = PlayerData.get(p);
        CH.send(PacketDistributor.PLAYER.with(() -> p),
                new Sync(d.getBoolean("ascended"), d.getInt("set"), d.getInt("energy"), Abilities.cooldowns(p)));
    }

    private static void near(ServerLevel l, Vfx m) {
        CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                m.from.x, m.from.y, m.from.z, 128, l.dimension())), m);
    }
    public static void vfx(ServerLevel l, int type, Vec3 from, Vec3 to, int color, float size, int life) {
        near(l, new Vfx(type, from, to, color, size, life, -1));
    }
    public static void aura(ServerPlayer p, int color) {
        near(p.serverLevel(), new Vfx(AURA, p.position(), p.position(), color, 1F, 12, p.getId()));
    }
    public static void disguise(ServerPlayer about, String type) {
        CH.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> about), new Disguise(about.getId(), type));
    }
    public static void disguiseTo(ServerPlayer viewer, ServerPlayer about, String type) {
        CH.send(PacketDistributor.PLAYER.with(() -> viewer), new Disguise(about.getId(), type));
    }
}
