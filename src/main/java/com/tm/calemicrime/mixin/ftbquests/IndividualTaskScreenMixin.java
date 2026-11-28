package com.tm.calemicrime.mixin.ftbquests;

import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.block.entity.TaskScreenBlockEntity;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Legacy party-bound automation must be rebound to a personal owner. */
@Mixin(value = TaskScreenBlockEntity.class, remap = false)
public abstract class IndividualTaskScreenMixin {
    @Inject(method = "getCachedTeamData", at = @At("HEAD"), cancellable = true)
    private void personalScreen(CallbackInfoReturnable<TeamData> cir) {
        if (!CCConfig.SPEC.isLoaded() || !CCConfig.server.individualQuestProgression.get()) return;
        var screen = (TaskScreenBlockEntity) (Object) this;
        if (screen.getLevel() == null || screen.getLevel().isClientSide()) return;
        if (!FTBTeamsAPI.api().getManager().getTeamByID(screen.getTeamId())
                .map(team -> team.isPlayerTeam()).orElse(false)) {
            cir.setReturnValue(null);
        }
    }
}
