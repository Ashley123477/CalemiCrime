package com.tm.calemicrime.mixin;

import com.tm.calemicrime.util.WorldConfigMigration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server-start events run after config loading, so migration must precede the hook itself. */
@Mixin(value = ServerLifecycleHooks.class, remap = false)
public abstract class ServerConfigMigrationMixin {
    @Inject(method = "handleServerAboutToStart", at = @At("HEAD"))
    private static void calemicrime$migrateWorldConfig(MinecraftServer server, CallbackInfo ci) {
        WorldConfigMigration.migrate(server.getWorldPath(new LevelResource("serverconfig")));
    }
}
