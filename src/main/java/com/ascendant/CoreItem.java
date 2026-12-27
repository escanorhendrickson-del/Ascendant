package com.ascendant;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public class CoreItem extends Item {
    public CoreItem(Properties p) { super(p); }

    @Override
    public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            boolean now = !PlayerData.ascended(sp);
            PlayerData.get(sp).putBoolean("ascended", now);
            PlayerData.get(sp).putInt("energy", 100);
            if (!now) {
                Abilities.release(sp);
                Abilities.setFlight(sp, false);
                Abilities.setDisguise(sp, "");
            } else {
                Net.vfx(sp.serverLevel(), Net.PILLAR, sp.position(), sp.position().add(0, 40, 0), 0xFFD860, 3F, 60);
                Net.vfx(sp.serverLevel(), Net.SHOCKWAVE, sp.position(), sp.position(), 0xB050FF, 12F, 30);
                level.playSound(null, sp.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1F, 1F);
            }
            sp.displayClientMessage(Component.literal(now ? "§6§lYOU HAVE ASCENDED" : "§7Your powers fade."), true);
            Net.sync(sp);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
