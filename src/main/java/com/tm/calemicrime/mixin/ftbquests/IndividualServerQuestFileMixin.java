package com.tm.calemicrime.mixin.ftbquests;
import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.*;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(value=ServerQuestFile.class,remap=false)
public abstract class IndividualServerQuestFileMixin {
    private static boolean enabled() {return CCConfig.SPEC.isLoaded() && CCConfig.server.individualQuestProgression.get();}
    @Redirect(method="playerLoggedIn",at=@At(value="INVOKE",target="Ldev/ftb/mods/ftbquests/quest/ServerQuestFile;getOrCreateTeamData(Ldev/ftb/mods/ftbteams/api/Team;)Ldev/ftb/mods/ftbquests/quest/TeamData;"))
    private TeamData personalLogin(ServerQuestFile file,Team team,PlayerLoggedInAfterTeamEvent event) {
        return enabled() ? file.getTeamData(event.getPlayer()).orElseThrow() : file.getOrCreateTeamData(team);
    }
    @Inject(method="teamCreated",at=@At("HEAD"),cancellable=true)
    private void noPartyCopy(TeamCreatedEvent event,CallbackInfo ci) {
        if (enabled() && event.getTeam().isPartyTeam()) ci.cancel();
    }
    @Inject(method="playerChangedTeam",at=@At("HEAD"),cancellable=true)
    private void noPartyMerge(PlayerChangedTeamEvent event,CallbackInfo ci) {
        if (!enabled()) return;
        // Personal quest identity does not change with party membership. In particular this
        // callback also runs during FTB Teams login, before SyncQuestsMessage creates the
        // client's quest file. FTB's normal RequestTeamDataMessage handshake supplies the
        // personal data after the full quest file is installed; do not send an early delta.
        ci.cancel();
    }
    @Inject(method="isPlayerOnTeam",at=@At("HEAD"),cancellable=true)
    private void personalPermission(Player player,TeamData data,CallbackInfoReturnable<Boolean> cir) {
        if(enabled()) cir.setReturnValue(player.getUUID().equals(data.getTeamId()));
    }
}
