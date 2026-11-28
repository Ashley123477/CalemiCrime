package com.tm.calemicrime.mixin.ftbquests;
import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.quest.*;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.*;
@Mixin(value=TeamData.class,remap=false)
public abstract class IndividualTeamDataMixin {
    @Inject(method="getOnlineMembers",at=@At("HEAD"),cancellable=true)
    private void onlyPersonalRecipient(CallbackInfoReturnable<Collection<ServerPlayer>> cir) {
        if (!CCConfig.SPEC.isLoaded() || !CCConfig.server.individualQuestProgression.get()) return;
        var data=(TeamData)(Object)this;
        var file=ServerQuestFile.getInstance().orElse(null);
        if(file==null) {cir.setReturnValue(List.of());return;}
        var player=file.server.getPlayerList().getPlayer(data.getTeamId());
        cir.setReturnValue(player==null ? List.of() : List.of(player));
    }
}
