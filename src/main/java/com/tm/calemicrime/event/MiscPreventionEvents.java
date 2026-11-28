package com.tm.calemicrime.event;

import com.jaquadro.minecraft.storagedrawers.block.BlockDrawers;
import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import com.tm.calemicrime.api.Location;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

public class MiscPreventionEvents {

    @SubscribeEvent
    public void onPistonEvent(PistonEvent.Pre event) {

        Location location = new Location((Level) event.getLevel(), event.getPos());

        if (location.getBlock() == Blocks.STICKY_PISTON) {
            event.setCanceled(true);
            return;
        }

        Location moveLocation = new Location((Level) event.getLevel(), event.getFaceOffsetPos());

        if (event.getPistonMoveType().isExtend) {
            if (!moveLocation.isAirBlock() && moveLocation.getBlockState().getPistonPushReaction() != PushReaction.DESTROY) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onPistonEvent(BlockEvent.PortalSpawnEvent event) {
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onSaplingGrow(BlockGrowFeatureEvent event) {

        if (event.getFeature() != null && (event.getFeature().is(TreeFeatures.HUGE_BROWN_MUSHROOM) || event.getFeature().is(TreeFeatures.HUGE_RED_MUSHROOM))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onExplosion(ExplosionEvent.Start event) {
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockEvent.BreakEvent event) {

        Level level = (Level) event.getLevel();
        Location location = new Location(level, event.getPos());
        Player player = event.getPlayer();

        if (player instanceof DeployerFakePlayer) {

            if (location.getBlock() instanceof BlockDrawers) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onLivingDamage(LivingIncomingDamageEvent event) {

        if (event.getSource().getDirectEntity() instanceof FireworkRocketEntity) {
            event.setCanceled(true);
        }
    }
}
