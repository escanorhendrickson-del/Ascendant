package com.ascendant;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Saved under PlayerPersisted, which Forge keeps through death. */
public class PlayerData {
    public static CompoundTag get(Player p) {
        CompoundTag root = p.getPersistentData();
        CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, kept);
        CompoundTag mine = kept.getCompound(Ascendant.ID);
        kept.put(Ascendant.ID, mine);
        return mine;
    }
    public static boolean ascended(Player p) { return get(p).getBoolean("ascended"); }
}
