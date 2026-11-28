package com.tm.calemicrime.mixin.ftbquests;
import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Optional;
@Mixin(value=BaseQuestFile.class,remap=false)
public abstract class IndividualBaseQuestFileMixin {
    @Inject(method="getTeamData",at=@At("HEAD"),cancellable=true)
    private void personalData(Player player,CallbackInfoReturnable<Optional<TeamData>> cir) {
        if (!CCConfig.SPEC.isLoaded() || !CCConfig.server.individualQuestProgression.get()) return;
        BaseQuestFile file=(BaseQuestFile)(Object)this;
        if (player.level().isClientSide()) cir.setReturnValue(Optional.of(file.getOrCreateTeamData(player.getUUID())));
        else cir.setReturnValue(FTBTeamsAPI.api().getManager().getPlayerTeamForPlayerID(player.getUUID()).map(file::getOrCreateTeamData));
    }
    @Inject(method="getOrCreateTeamData(Lnet/minecraft/world/entity/Entity;)Ldev/ftb/mods/ftbquests/quest/TeamData;",at=@At("HEAD"),cancellable=true)
    private void personalEntity(Entity player,CallbackInfoReturnable<TeamData> cir) {
        if (!CCConfig.SPEC.isLoaded() || !CCConfig.server.individualQuestProgression.get()) return;
        var file=(BaseQuestFile)(Object)this;
        cir.setReturnValue(FTBTeamsAPI.api().getManager().getPlayerTeamForPlayerID(player.getUUID()).map(file::getOrCreateTeamData).orElse(null));
    }
}
