package com.tm.calemicrime.mixin.client;
import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=ClientQuestFile.class,remap=false)
public abstract class IndividualClientQuestFileMixin {
    @Inject(method="getOrCreateTeamData(Lnet/minecraft/world/entity/Entity;)Ldev/ftb/mods/ftbquests/quest/TeamData;",at=@At("HEAD"),cancellable=true)
    private void personalClientData(Entity player,CallbackInfoReturnable<TeamData> cir) {
        if(CCConfig.SPEC.isLoaded() && CCConfig.server.individualQuestProgression.get()) cir.setReturnValue(((ClientQuestFile)(Object)this).getOrCreateTeamData(player.getUUID()));
    }
    @Inject(method="isPlayerOnTeam",at=@At("HEAD"),cancellable=true)
    private void personalClientPermission(Player player,TeamData data,CallbackInfoReturnable<Boolean> cir) {
        if(CCConfig.SPEC.isLoaded() && CCConfig.server.individualQuestProgression.get()) cir.setReturnValue(player.getUUID().equals(data.getTeamId()));
    }
}
