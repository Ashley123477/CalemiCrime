package com.tm.calemicrime.mixin.ftbquests;
import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.util.FTBQuestsInventoryListener;
import dev.ftb.mods.ftbteams.api.*;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import java.util.Optional;
@Mixin(value=FTBQuestsInventoryListener.class,remap=false)
public abstract class IndividualInventoryListenerMixin {
    @Redirect(method="detect",at=@At(value="INVOKE",target="Ldev/ftb/mods/ftbteams/api/TeamManager;getTeamForPlayer(Lnet/minecraft/server/level/ServerPlayer;)Ljava/util/Optional;"))
    private static Optional<Team> personalInventoryTeam(TeamManager manager,ServerPlayer player) {
        return CCConfig.SPEC.isLoaded() && CCConfig.server.individualQuestProgression.get() ? manager.getPlayerTeamForPlayerID(player.getUUID()) : manager.getTeamForPlayer(player);
    }
}
