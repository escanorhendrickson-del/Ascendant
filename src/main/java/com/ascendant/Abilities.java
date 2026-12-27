package com.ascendant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.Tags;
import java.util.*;

public class Abilities {
    private static final Map<UUID, long[]> READY = new HashMap<>();

    private static long[] ready(ServerPlayer p) {
        return READY.computeIfAbsent(p.getUUID(), k -> new long[PowerSet.values().length * 3]);
    }

    public static void forget(ServerPlayer p) { READY.remove(p.getUUID()); }

    public static int[] cooldowns(ServerPlayer p) {
        int set = PowerSet.of(PlayerData.get(p).getInt("set")).ordinal();
        long now = p.server.getTickCount();
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) out[i] = (int) Math.max(0, ready(p)[set * 3 + i] - now);
        return out;
    }

    public static void handle(ServerPlayer p, int slot) {
        CompoundTag d = PlayerData.get(p);
        if (!d.getBoolean("ascended") || p.isSpectator() || !p.isAlive() || slot < 0 || slot > 3) return;
        if (slot == 3) {
            d.putInt("set", PowerSet.of(d.getInt("set") + (p.isShiftKeyDown() ? -1 : 1)).ordinal());
            sound(p, SoundEvents.BEACON_POWER_SELECT, 1.6F);
            Net.sync(p);
            return;
        }
        PowerSet set = PowerSet.of(d.getInt("set"));
        PowerSet.Ability ab = set.abilities[slot];
        long now = p.server.getTickCount();
        int key = set.ordinal() * 3 + slot;
        if (ready(p)[key] > now) return;
        if (d.getInt("energy") < ab.cost() && !p.isCreative()) {
            say(p, "§cNot enough energy");
            return;
        }
        boolean used = switch (set) {
            case TITAN -> titan(p, slot);
            case SOLAR -> solar(p, slot);
            case REALITY -> reality(p, slot);
            case SHADOW -> shadow(p, slot);
            case MIND -> mind(p, slot);
            case VOID -> oblivion(p, slot);
            case ELEMENTS -> elements(p, slot);
            case SHIFTER -> shifter(p, slot);
        };
        if (used) {
            if (!p.isCreative()) d.putInt("energy", d.getInt("energy") - ab.cost());
            ready(p)[key] = now + ab.cooldown();
        }
        Net.sync(p);
    }

    // ---------- helpers ----------
    private static void say(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    private static void sound(ServerPlayer p, SoundEvent s, float pitch) {
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 1F, pitch);
    }

    private static void particles(ServerPlayer p, ParticleOptions o, Vec3 at, int n, double spread, double speed) {
        p.serverLevel().sendParticles(o, at.x, at.y, at.z, n, spread, spread, spread, speed);
    }

    private static void fx(ServerPlayer p, int type, Vec3 a, Vec3 b, int color, float size, int life) {
        Net.vfx(p.serverLevel(), type, a, b, color, size, life);
    }

    private static boolean valid(ServerPlayer p, Entity e) {
        if (e == p || !(e instanceof LivingEntity le) || !le.isAlive() || e.isSpectator()) return false;
        if (e instanceof Player other && (other.isCreative() || !p.canHarmPlayer(other))) return false;
        return !(e instanceof OwnableEntity pet && p.getUUID().equals(pet.getOwnerUUID()));
    }

    private static List<LivingEntity> around(ServerPlayer p, Vec3 c, double r) {
        return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r),
                e -> valid(p, e) && e.position().distanceToSqr(c) <= r * r);
    }

    /** Where the player is looking, stopping at blocks. */
    private static Vec3 aim(ServerPlayer p, double range) { return p.pick(range, 1F, false).getLocation(); }

    private static LivingEntity target(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = aim(p, range);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end,
                new AABB(eye, end).inflate(1.5), e -> valid(p, e), range * range);
        if (hit == null) {
            say(p, "§7No target");
            return null;
        }
        return (LivingEntity) hit.getEntity();
    }

    private static void hurt(ServerPlayer p, LivingEntity e, float amount) {
        e.hurt(p.damageSources().indirectMagic(p, p), amount);
    }

    private static void push(Entity e, Vec3 v) {
        e.setDeltaMovement(v);
        e.hurtMarked = true;
    }

    private static void effect(LivingEntity e, MobEffect m, int ticks, int amp) {
        e.addEffect(new MobEffectInstance(m, ticks, amp));
    }

    private static Vec3 mid(Entity e) { return e.position().add(0, e.getBbHeight() * 0.5, 0); }

    // ---------- Titan: strength, speed, durability, regeneration ----------
    private static boolean titan(ServerPlayer p, int slot) {
        Vec3 at = p.position();
        if (slot == 0) {
            Vec3 look = p.getLookAngle();
            push(p, look.scale(2.8).add(0, 0.2, 0));
            fx(p, Net.BEAM, mid(p), mid(p).add(look.scale(10)), 0xFF4040, 0.5F, 10);
            for (LivingEntity e : around(p, at.add(look.scale(4)), 4)) hurt(p, e, 10);
            sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6F);
        } else if (slot == 1) {
            for (LivingEntity e : around(p, at, 9)) {
                hurt(p, e, 18);
                push(e, e.position().subtract(at).normalize().scale(1.4).add(0, 0.9, 0));
            }
            fx(p, Net.SHOCKWAVE, at, at, 0xFF7030, 10F, 18);
            particles(p, ParticleTypes.EXPLOSION, at, 20, 4, 0);
            sound(p, SoundEvents.GENERIC_EXPLODE, 0.7F);
        } else {
            effect(p, MobEffects.DAMAGE_BOOST, 300, 4);
            effect(p, MobEffects.MOVEMENT_SPEED, 300, 3);
            effect(p, MobEffects.DAMAGE_RESISTANCE, 300, 2);
            effect(p, MobEffects.REGENERATION, 300, 3);
            fx(p, Net.PILLAR, at, at.add(0, 8, 0), 0xFF3030, 1.2F, 30);
            sound(p, SoundEvents.WARDEN_ROAR, 1.3F);
        }
        return true;
    }

    // ---------- Solar ----------
    private static boolean solar(ServerPlayer p, int slot) {
        Vec3 at = p.position();
        if (slot == 0) {
            Vec3 from = p.getEyePosition().add(0, -0.3, 0), to = aim(p, 48);
            for (LivingEntity e : around(p, from.add(to).scale(0.5), from.distanceTo(to) / 2 + 2)) {
                if (e.getBoundingBox().inflate(0.8).clip(from, to).isPresent()) {
                    hurt(p, e, 24);
                    e.setSecondsOnFire(6);
                }
            }
            fx(p, Net.BEAM, from.add(p.getLookAngle()), to, 0xFFC030, 0.6F, 14);
            fx(p, Net.NOVA, to, to, 0xFFE080, 2.5F, 12);
            particles(p, ParticleTypes.FLAME, to, 40, 0.5, 0.15);
            sound(p, SoundEvents.BEACON_DEACTIVATE, 2F);
        } else if (slot == 1) {
            for (LivingEntity e : around(p, at, 16)) {
                hurt(p, e, 40);
                e.setSecondsOnFire(10);
                push(e, e.position().subtract(at).normalize().scale(2).add(0, 0.6, 0));
            }
            fx(p, Net.NOVA, mid(p), mid(p), 0xFFB020, 16F, 30);
            fx(p, Net.SHOCKWAVE, at, at, 0xFFE060, 20F, 30);
            fx(p, Net.PILLAR, at, at.add(0, 60, 0), 0xFFD040, 2F, 30);
            particles(p, ParticleTypes.FLASH, mid(p), 3, 1, 0);
            sound(p, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.5F);
        } else {
            boolean on = !PlayerData.get(p).getBoolean("flight");
            setFlight(p, on);
            fx(p, Net.SHOCKWAVE, at, at, 0xFFD040, 4F, 14);
            say(p, on ? "§eSun Flight on (double-tap jump)" : "§7Sun Flight off");
        }
        return true;
    }

    public static void setFlight(ServerPlayer p, boolean on) {
        PlayerData.get(p).putBoolean("flight", on);
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = on;
            if (!on) p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    // ---------- Reality and dimensions ----------
    private static boolean reality(ServerPlayer p, int slot) {
        if (slot == 0) {
            Vec3 from = mid(p), look = p.getLookAngle();
            Vec3 to = aim(p, 40).subtract(look);
            for (int i = 0; i < 4 && !p.level().noCollision(p, p.getBoundingBox().move(to.subtract(p.position()))); i++)
                to = to.add(0, 1, 0);
            if (!p.level().noCollision(p, p.getBoundingBox().move(to.subtract(p.position())))) return false;
            fx(p, Net.RIFT, from, from, 0x40FFE0, 1.6F, 20);
            p.teleportTo(to.x, to.y, to.z);
            p.fallDistance = 0;
            fx(p, Net.RIFT, mid(p), mid(p), 0x40FFE0, 1.6F, 20);
            sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.8F);
        } else if (slot == 1) {
            Vec3 c = aim(p, 30);
            for (LivingEntity e : around(p, c, 10)) {
                effect(e, MobEffects.LEVITATION, 80, 2);
                effect(e, MobEffects.GLOWING, 80, 0);
            }
            fx(p, Net.VORTEX, c, c, 0x40FFE0, 8F, 80);
            sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.6F);
        } else {
            return shift(p);
        }
        return true;
    }

    private static boolean shift(ServerPlayer p) {
        var from = p.level().dimension();
        var next = from == Level.OVERWORLD ? Level.NETHER : from == Level.NETHER ? Level.END : Level.OVERWORLD;
        ServerLevel dest = p.server.getLevel(next);
        if (dest == null) return false;
        double scale = p.level().dimensionType().coordinateScale() / dest.dimensionType().coordinateScale();
        int x = (int) Math.floor(p.getX() * scale), z = (int) Math.floor(p.getZ() * scale);
        if (next == Level.END) { x = 100; z = 0; }
        else if (from == Level.END) {
            x = dest.getSharedSpawnPos().getX();
            z = dest.getSharedSpawnPos().getZ();
        }
        dest.getChunk(x >> 4, z >> 4);
        BlockPos spot = null;
        if (next == Level.OVERWORLD) {
            spot = new BlockPos(x, dest.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        } else if (next == Level.NETHER) {
            for (int y = 34; y < 115 && spot == null; y++) {
                BlockPos c = new BlockPos(x, y, z);
                if (dest.getBlockState(c.below()).isSolidRender(dest, c.below())
                        && dest.getBlockState(c).isAir() && dest.getBlockState(c.above()).isAir()) spot = c;
            }
        }
        if (spot == null) {
            spot = new BlockPos(x, next == Level.END ? 50 : 70, z);
            for (BlockPos b : BlockPos.betweenClosed(spot.offset(-2, -1, -2), spot.offset(2, 2, 2))) {
                if (dest.getBlockEntity(b) != null || dest.getBlockState(b).getDestroySpeed(dest, b) < 0) continue;
                dest.setBlockAndUpdate(b, b.getY() < spot.getY() ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
        }
        fx(p, Net.RIFT, mid(p), mid(p), 0xC040FF, 3F, 30);
        p.teleportTo(dest, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.fallDistance = 0;
        fx(p, Net.RIFT, mid(p), mid(p), 0xC040FF, 3F, 40);
        fx(p, Net.PILLAR, p.position(), p.position().add(0, 30, 0), 0x8040FF, 1.5F, 40);
        sound(p, SoundEvents.PORTAL_TRAVEL, 1.4F);
        return true;
    }

    // ---------- Darkness and souls ----------
    private static boolean shadow(ServerPlayer p, int slot) {
        if (slot == 0) {
            List<LivingEntity> list = around(p, p.position(), 14);
            if (list.isEmpty()) return false;
            for (LivingEntity e : list.subList(0, Math.min(12, list.size()))) {
                hurt(p, e, 12);
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 100, 4);
                effect(e, MobEffects.DARKNESS, 100, 0);
                fx(p, Net.TENDRIL, p.position().add(0, 0.2, 0), mid(e), 0x6010B0, 0.25F, 30);
                particles(p, ParticleTypes.SQUID_INK, mid(e), 20, 0.4, 0.02);
            }
            sound(p, SoundEvents.WARDEN_TENDRIL_CLICKS, 0.5F);
        } else if (slot == 1) {
            LivingEntity e = target(p, 24);
            if (e == null) return false;
            float before = e.getHealth();
            hurt(p, e, 20);
            p.heal(Math.max(0, before - e.getHealth()));
            effect(e, MobEffects.WITHER, 80, 1);
            fx(p, Net.TENDRIL, mid(e), mid(p), 0x40E0FF, 0.35F, 30);
            fx(p, Net.VORTEX, e.position(), e.position(), 0x40E0FF, 1.5F, 30);
            particles(p, ParticleTypes.SOUL, mid(e), 30, 0.4, 0.08);
            sound(p, SoundEvents.SOUL_ESCAPE, 0.7F);
        } else {
            for (LivingEntity e : around(p, p.position(), 20)) {
                effect(e, MobEffects.BLINDNESS, 160, 0);
                effect(e, MobEffects.WEAKNESS, 160, 2);
            }
            effect(p, MobEffects.INVISIBILITY, 160, 0);
            effect(p, MobEffects.NIGHT_VISION, 320, 0);
            fx(p, Net.NOVA, mid(p), mid(p), 0x500090, 20F, 50);
            fx(p, Net.VORTEX, p.position(), p.position(), 0x7020C0, 12F, 100);
            sound(p, SoundEvents.WITHER_SPAWN, 0.6F);
        }
        return true;
    }

    // ---------- Mind ----------
    private static boolean mind(ServerPlayer p, int slot) {
        if (slot == 1) {
            var list = around(p, p.position(), 48);
            for (LivingEntity e : list) effect(e, MobEffects.GLOWING, 200, 0);
            LivingEntity focus = list.stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
            if (focus != null) p.sendSystemMessage(Component.literal("§dYou sense " + list.size() + " minds. Closest: "
                    + focus.getName().getString() + " (" + (int) focus.getHealth() + " HP, " + (int) p.distanceTo(focus) + " blocks)"));
            fx(p, Net.SHOCKWAVE, mid(p), mid(p), 0xFF60D0, 32F, 40);
            sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F);
            return true;
        }
        LivingEntity e = target(p, 32);
        if (e == null) return false;
        if (slot == 0) {
            if (e instanceof Mob m && !m.getType().is(Tags.EntityTypes.BOSSES)) {
                m.getPersistentData().putUUID("ascOwner", p.getUUID());
                m.getPersistentData().putLong("ascUntil", m.level().getGameTime() + 600);
                m.setTarget(null);
                effect(m, MobEffects.GLOWING, 600, 0);
                say(p, "§d" + m.getName().getString() + " obeys you for 30s");
            } else if (e instanceof Player) {
                effect(e, MobEffects.CONFUSION, 160, 0);
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 160, 2);
            } else return false;
        } else {
            if (e instanceof Mob m) {
                m.setTarget(null);
                m.setLastHurtByMob(null);
                m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                m.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
                if (m instanceof NeutralMob n) n.stopBeingAngry();
                m.getPersistentData().remove("ascOwner");
                m.getPersistentData().putLong("ascCalm", m.level().getGameTime() + 300);
            }
            effect(e, MobEffects.BLINDNESS, 60, 0);
            say(p, "§dMemory erased");
        }
        fx(p, Net.TENDRIL, p.getEyePosition().add(0, -0.2, 0), e.getEyePosition(), 0xFF60D0, 0.15F, 30);
        fx(p, Net.VORTEX, e.getEyePosition(), e.getEyePosition(), 0xFFA0E8, 1F, 40);
        sound(p, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1.2F);
        return true;
    }

    // ---------- Erasure and absorption ----------
    private static boolean oblivion(ServerPlayer p, int slot) {
        if (slot == 2) {
            Vec3 c = aim(p, 32).add(0, 2, 0);
            BlackHoles.add(p, c);
            fx(p, Net.VORTEX, c, c, 0x9060FF, 9F, 100);
            fx(p, Net.NOVA, c, c, 0x100020, 2F, 100);
            sound(p, SoundEvents.END_PORTAL_SPAWN, 0.5F);
            return true;
        }
        LivingEntity e = target(p, 32);
        if (e == null) return false;
        Vec3 at = mid(e);
        if (slot == 0) {
            fx(p, Net.BEAM, p.getEyePosition().add(0, -0.3, 0).add(p.getLookAngle()), at, 0xC0C0FF, 0.3F, 16);
            fx(p, Net.RIFT, at, at, 0xFFFFFF, Math.max(1.5F, e.getBbHeight()), 30);
            particles(p, ParticleTypes.REVERSE_PORTAL, at, 120, 0.5, 0.4);
            // Players and bosses resist: heavy damage instead of deletion.
            if (e instanceof Player || e.getType().is(Tags.EntityTypes.BOSSES)) hurt(p, e, 40);
            else e.discard();
            sound(p, SoundEvents.ENDERMAN_DEATH, 0.5F);
        } else {
            for (MobEffectInstance m : new ArrayList<>(e.getActiveEffects())) {
                if (m.getEffect().isBeneficial()) {
                    p.addEffect(new MobEffectInstance(m));
                    e.removeEffect(m.getEffect());
                }
            }
            float taken = Math.min(e.getMaxHealth() * 0.25F, 40F);
            hurt(p, e, taken);
            effect(p, MobEffects.ABSORPTION, 600, Math.min(4, (int) (taken / 8)));
            effect(p, MobEffects.DAMAGE_BOOST, 600, taken >= 10 ? 2 : 1);
            effect(e, MobEffects.WEAKNESS, 600, 1);
            PlayerData.get(p).putInt("energy", 100);
            fx(p, Net.TENDRIL, at, mid(p), 0xB0B0FF, 0.4F, 30);
            sound(p, SoundEvents.BEACON_ACTIVATE, 1.5F);
        }
        return true;
    }

    // ---------- Elements and weather ----------
    private static boolean elements(ServerPlayer p, int slot) {
        ServerLevel l = p.serverLevel();
        if (slot == 0) {
            Vec3 c = aim(p, 40);
            for (LivingEntity e : around(p, c, 6)) {
                hurt(p, e, 16);
                e.setSecondsOnFire(10);
            }
            fx(p, Net.BEAM, c.add(6, 24, 6), c, 0xFF5010, 1.2F, 16);
            fx(p, Net.NOVA, c, c, 0xFF6010, 6F, 24);
            fx(p, Net.SHOCKWAVE, c, c, 0xFF9020, 8F, 20);
            particles(p, ParticleTypes.LAVA, c, 60, 2, 0);
            particles(p, ParticleTypes.FLAME, c, 120, 2, 0.2);
            sound(p, SoundEvents.BLAZE_SHOOT, 0.5F);
        } else if (slot == 1) {
            l.getServer().overworld().setWeatherParameters(0, 2400, true, true);
            List<LivingEntity> list = around(p, p.position(), 24);
            for (LivingEntity e : list.subList(0, Math.min(10, list.size()))) {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(l);
                if (bolt != null) {
                    bolt.moveTo(e.position());
                    bolt.setVisualOnly(true);
                    l.addFreshEntity(bolt);
                }
                hurt(p, e, 18);
                fx(p, Net.BOLT, e.position().add(0, 30, 0), mid(e), 0x60B0FF, 0.3F, 12);
            }
            fx(p, Net.VORTEX, p.position(), p.position(), 0x80C0FF, 10F, 60);
            sound(p, SoundEvents.TRIDENT_THUNDER, 0.8F);
        } else {
            for (LivingEntity e : around(p, p.position(), 10)) {
                hurt(p, e, 10);
                e.clearFire();
                e.setTicksFrozen(300);
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 140, 6);
            }
            fx(p, Net.SHOCKWAVE, p.position(), p.position(), 0xA0F0FF, 12F, 24);
            fx(p, Net.NOVA, mid(p), mid(p), 0x80D8FF, 9F, 20);
            particles(p, ParticleTypes.SNOWFLAKE, mid(p), 250, 4, 0.1);
            sound(p, SoundEvents.GLASS_BREAK, 0.5F);
        }
        return true;
    }

    // ---------- Shapeshifting and possession ----------
    private static boolean shifter(ServerPlayer p, int slot) {
        CompoundTag d = PlayerData.get(p);
        if (slot == 2) {
            release(p);
            setDisguise(p, "");
        } else if (slot == 1 && d.contains("host")) {
            release(p);
            setDisguise(p, "");
        } else {
            LivingEntity e = target(p, 24);
            if (!(e instanceof Mob m) || m.getType().is(Tags.EntityTypes.BOSSES)) return false;
            String type = EntityType.getKey(m.getType()).toString();
            if (slot == 1) {
                CompoundTag host = new CompoundTag();
                if (m.isPassenger() || m.isVehicle() || m instanceof OwnableEntity o && o.getOwnerUUID() != null
                        || !m.saveAsPassenger(host)) {
                    say(p, "§7That creature resists you");
                    return false;
                }
                release(p);
                d.put("host", host);
                fx(p, Net.TENDRIL, mid(p), mid(m), 0x50FF70, 0.5F, 24);
                p.teleportTo(m.getX(), m.getY(), m.getZ());
                m.discard();
                say(p, "§aPossessing. Press again to release.");
            }
            setDisguise(p, type);
        }
        fx(p, Net.VORTEX, p.position(), p.position(), 0x50FF70, 1.5F, 30);
        particles(p, ParticleTypes.POOF, mid(p), 40, 0.6, 0.05);
        sound(p, SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1.5F);
        return true;
    }

    public static void release(ServerPlayer p) {
        CompoundTag d = PlayerData.get(p);
        if (!d.contains("host")) return;
        Entity e = EntityType.loadEntityRecursive(d.getCompound("host"), p.level(), x -> {
            x.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
            return x;
        });
        if (e != null) p.serverLevel().addFreshEntity(e);
        d.remove("host");
        setDisguise(p, "");
    }

    public static void setDisguise(ServerPlayer p, String type) {
        PlayerData.get(p).putString("form", type);
        Net.disguise(p, type);
    }
}
