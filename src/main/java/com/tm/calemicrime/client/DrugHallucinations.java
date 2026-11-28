package com.tm.calemicrime.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.util.*;
import java.util.function.Supplier;

/** A changing cast of render-only actors. No actor is inserted into a level or runs entity AI. */
@EventBusSubscriber(modid=CCReference.MOD_ID,value=Dist.CLIENT)
public final class DrugHallucinations {
    private enum Kind { SKY_SWIM, WANDER, VISITOR, STALK, CHARGE }
    private static final class Apparition {
        final LivingEntity entity;
        final Vec3 origin;
        final Kind kind;
        final float phase, scale;
        final int lifetime;
        int age;
        boolean struck;
        Apparition(LivingEntity entity,Vec3 origin,Kind kind,float phase,float scale,int lifetime) {
            this.entity=entity;this.origin=origin;this.kind=kind;this.phase=phase;this.scale=scale;this.lifetime=lifetime;
        }
    }
    private static final class FamiliarPlayer extends RemotePlayer {
        private final Supplier<PlayerSkin> skin;
        FamiliarPlayer(ClientLevel level,GameProfile profile) {
            super(level,profile);skin=Minecraft.getInstance().getSkinManager().lookupInsecure(profile);
        }
        @Override public PlayerSkin getSkin() {return skin.get();}
    }
    private static final List<Apparition> APPARITIONS=new ArrayList<>();
    private static final RandomSource RANDOM=RandomSource.create();
    private static final MultiBufferSource.BufferSource BUFFERS=MultiBufferSource.immediate(new ByteBufferBuilder(262144));
    private static final EntityType<?>[] PEACEFUL={EntityType.COW,EntityType.SHEEP,EntityType.PIG,EntityType.RABBIT,EntityType.CHICKEN,EntityType.ALLAY,EntityType.SQUID};
    private static final EntityType<?>[] HOSTILE={EntityType.ZOMBIE,EntityType.SPIDER,EntityType.ENDERMAN,EntityType.SKELETON,EntityType.PHANTOM,EntityType.CREEPER};
    private static ClientLevel level;
    private static UUID viewer;
    private static MobEffectInstance trip;
    private static boolean bad;
    private static int age,nextSpawn,impactTicks,perceivedHits;

    private DrugHallucinations() {}
    public static int apparitionCount(){return APPARITIONS.size();}
    public static int perceivedHits(){return perceivedHits;}
    private static void clear(){APPARITIONS.clear();MushroomRainbows.clear();level=null;viewer=null;trip=null;age=0;nextSpawn=0;impactTicks=0;perceivedHits=0;}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();
        var high=mc.player==null?null:mc.player.getEffect(InitMobEffects.MUSHROOM_HIGH);
        if(mc.level==null || high==null || !mc.player.isAlive() || CCConfig.drugVisualIntensity.get()==0 || !CCConfig.drugHallucinations.get()) {clear();return;}
        boolean nextBad=high.getAmplifier()>0;
        if(level!=mc.level || !mc.player.getUUID().equals(viewer) || nextBad!=bad || high!=trip) {
            clear();level=mc.level;viewer=mc.player.getUUID();trip=high;bad=nextBad;nextSpawn=15;
        }
        if(mc.isPaused())return;
        age++;if(impactTicks>0)impactTicks--;
        MushroomRainbows.tick(mc,bad,age);
        int limit=bad?8:CCConfig.goodTripApparitions.get();
        while(APPARITIONS.size()>limit)APPARITIONS.removeFirst();
        if(age>=nextSpawn) {
            // Independent encounters arrive throughout the high, not in a repeating fixed lineup.
            for(int birth=0;birth<(bad?1:2) && APPARITIONS.size()<limit;birth++) {
                Kind kind;
                int choice=RANDOM.nextInt(100);
                if(bad && !ClientKnownPlayers.profiles().isEmpty() && choice<25) kind=Kind.VISITOR;
                else if(bad) kind=choice<65?Kind.CHARGE:choice<85?Kind.STALK:Kind.SKY_SWIM;
                else kind=Kind.SKY_SWIM;
                spawn(mc,kind);
            }
            nextSpawn=age+(bad?35+RANDOM.nextInt(50):8+RANDOM.nextInt(12));
        }
        Iterator<Apparition> iterator=APPARITIONS.iterator();
        while(iterator.hasNext()) {
            Apparition a=iterator.next();a.age++;
            if(a.age>=a.lifetime || a.entity.position().distanceToSqr(mc.player.position())>4096) {iterator.remove();continue;}
            update(mc,a);
        }
        if(age%180==45) mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),
            bad?SoundEvents.AMBIENT_CAVE.value():SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM,SoundSource.AMBIENT,.22f,bad?.75f:1.25f,false);
    }

    private static void spawn(Minecraft mc,Kind kind) {
        LivingEntity entity;
        if(kind==Kind.VISITOR) {
            if(!bad)return;
            var profiles=ClientKnownPlayers.profiles();if(profiles.isEmpty())return;
            entity=new FamiliarPlayer(mc.level,profiles.get(RANDOM.nextInt(profiles.size())).profile());
        } else {
            EntityType<?>[] pool=bad && kind!=Kind.SKY_SWIM?HOSTILE:PEACEFUL;
            var created=pool[RANDOM.nextInt(pool.length)].create(mc.level);
            if(!(created instanceof LivingEntity living))return;entity=living;
        }
        // Many appear ahead, some at the edge or behind. They keep their world position when you turn.
        double bearing=mc.player.getYRot()+(RANDOM.nextInt(100)<70?RANDOM.nextDouble()*110-55:RANDOM.nextDouble()*360);
        double angle=Math.toRadians(bearing);
        double distance=kind==Kind.SKY_SWIM?10+RANDOM.nextDouble()*12:6+RANDOM.nextDouble()*7;
        Vec3 start=mc.player.position().add(-Math.sin(angle)*distance,4,Math.cos(angle)*distance);
        var ground=mc.level.clip(new ClipContext(start,start.add(0,-12,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
        double y=kind==Kind.SKY_SWIM?mc.player.getY()+5+RANDOM.nextDouble()*7
            :ground.getType()==HitResult.Type.BLOCK?ground.getLocation().y+.05:mc.player.getY();
        Vec3 origin=new Vec3(start.x,y,start.z);entity.setPos(origin);
        entity.xo=origin.x;entity.yo=origin.y;entity.zo=origin.z;entity.xOld=origin.x;entity.yOld=origin.y;entity.zOld=origin.z;
        entity.setSilent(true);entity.setNoGravity(true);
        if(entity instanceof Mob mob) {mob.setNoAi(true);mob.setAggressive(bad && (kind==Kind.CHARGE || kind==Kind.STALK));}
        float scale=kind==Kind.SKY_SWIM?.8f+RANDOM.nextFloat()*1.8f:kind==Kind.STALK?1.15f:1f;
        APPARITIONS.add(new Apparition(entity,origin,kind,RANDOM.nextFloat()*6.28f,scale,180+RANDOM.nextInt(200)));
    }

    private static void update(Minecraft mc,Apparition a) {
        LivingEntity entity=a.entity;
        entity.xo=entity.getX();entity.yo=entity.getY();entity.zo=entity.getZ();
        entity.xOld=entity.getX();entity.yOld=entity.getY();entity.zOld=entity.getZ();entity.tickCount++;
        entity.oAttackAnim=entity.attackAnim;entity.attackAnim=0;
        boolean motion=CCConfig.drugVisualMotion.get();
        double t=a.age/20.0;
        Vec3 position=entity.position();
        if(motion) {
            switch(a.kind) {
                case SKY_SWIM -> position=a.origin.add(Math.sin(t*.35+a.phase)*6,Math.sin(t*.7+a.phase)*1.4,Math.cos(t*.35+a.phase)*4);
                case WANDER -> position=a.origin.add(Math.sin(t*.7+a.phase)*2,.15+Math.sin(t)*.15,Math.cos(t*.7+a.phase)*2);
                case STALK -> {
                    // Watches from the edge, then slips closer when you look away.
                    Vec3 toPlayer=mc.player.position().subtract(position).multiply(1,0,1);
                    double looking=mc.player.getLookAngle().dot(position.subtract(mc.player.getEyePosition()).normalize());
                    if(looking<.45 && toPlayer.length()>2.5) position=position.add(toPlayer.normalize().scale(.10));
                }
                case CHARGE,VISITOR -> {
                    Vec3 toPlayer=mc.player.position().subtract(position).multiply(1,0,1);
                    boolean attacks=a.kind==Kind.CHARGE || bad;
                    double distance=toPlayer.length();
                    if(distance>(attacks?.8:2.8)) position=position.add(toPlayer.normalize().scale(attacks?.22:.075));
                    if(attacks && distance<2.4) entity.attackAnim=(float)Math.max(0,Math.sin(a.age*.7));
                    if(attacks && distance<1.4 && !a.struck) {
                        a.struck=true;perceivedHits++;impactTicks=14;
                        entity.swing(InteractionHand.MAIN_HAND);
                        mc.level.playLocalSound(mc.player.getX(),mc.player.getY(),mc.player.getZ(),SoundEvents.PLAYER_HURT,
                            SoundSource.AMBIENT,.35f,.8f+RANDOM.nextFloat()*.3f,false);
                        // Perceived impact only: never call hurt(), knockback(), attack() or mob AI.
                        a.age=Math.max(a.age,a.lifetime-18);
                    }
                }
            }
        }
        entity.setPos(position);
        Vec3 facing=(a.kind==Kind.SKY_SWIM || a.kind==Kind.WANDER)?position.subtract(new Vec3(entity.xo,entity.yo,entity.zo))
            :mc.player.position().subtract(position);
        float yaw=facing.horizontalDistanceSqr()>.00001?(float)Math.toDegrees(Math.atan2(facing.z,facing.x))-90:entity.getYRot();
        entity.yRotO=entity.getYRot();entity.yBodyRotO=entity.yBodyRot;entity.yHeadRotO=entity.yHeadRot;
        entity.setYRot(yaw);entity.yBodyRot=yaw;entity.yHeadRot=yaw;
        entity.walkAnimation.update(motion?(a.kind==Kind.CHARGE?.7f:.22f):0,.4f);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || APPARITIONS.isEmpty())return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level!=level || mc.player==null || !mc.player.isAlive() || !mc.player.hasEffect(InitMobEffects.MUSHROOM_HIGH)
                || CCConfig.drugVisualIntensity.get()==0 || !CCConfig.drugHallucinations.get())return;
        Vec3 camera=event.getCamera().getPosition();float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for(Apparition a:APPARITIONS) {
            LivingEntity entity=a.entity;
            if(!event.getFrustum().isVisible(entity.getBoundingBox().inflate(4)))continue;
            float materialize=Math.min(1f,Math.min((a.age+partial)/16f,(a.lifetime-a.age-partial)/18f));
            float scale=Math.max(.02f,a.scale*materialize);
            if(CCConfig.drugVisualMotion.get())scale*=1+.05f*(float)Math.sin((a.age+partial)*.04+a.phase);
            var pose=event.getPoseStack();pose.pushPose();
            pose.translate(entity.xo+(entity.getX()-entity.xo)*partial-camera.x,
                entity.yo+(entity.getY()-entity.yo)*partial-camera.y,entity.zo+(entity.getZ()-entity.zo)*partial-camera.z);
            pose.scale(scale,scale,scale);
            mc.getEntityRenderDispatcher().render(entity,0,0,0,entity.getYRot(),partial,pose,BUFFERS,
                bad?mc.getEntityRenderDispatcher().getPackedLightCoords(entity,partial):LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        BUFFERS.endBatch();
    }

    @SubscribeEvent public static void impact(RenderGuiEvent.Post event) {
        if(impactTicks==0 || !bad || !CCConfig.drugHallucinations.get() || CCConfig.drugVisualIntensity.get()==0)return;
        var graphics=event.getGuiGraphics();int w=graphics.guiWidth(),h=graphics.guiHeight();
        int alpha=(int)(impactTicks/14f*65*CCConfig.drugVisualIntensity.get());int red=alpha<<24|0x8f1225;
        graphics.fillGradient(0,0,w,Math.min(45,h/4),red,0);
        graphics.fillGradient(0,h-Math.min(45,h/4),w,h,0,red);
    }

    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event) {
        if(!CCConfig.drugVisualMotion.get())return;
        float strength=DrugClientEvents.visualStrength(),time=DrugClientEvents.visualClock();
        var profile=DrugClientEvents.activeProfile();if(strength<.01f || profile==null)return;
        if(profile==DrugVisualProfile.BLACK_TAR_HEROIN) {
            event.setYaw(event.getYaw()+strength*(float)(Math.sin(time*19)*1.4+Math.sin(time*31)*.6));
            event.setPitch(event.getPitch()+strength*(float)Math.cos(time*23)*1.5f);
            event.setRoll(event.getRoll()+strength*(float)Math.sin(time*11)*2.5f);
        } else if(profile==DrugVisualProfile.KETAMINE) event.setRoll(event.getRoll()+strength*(float)Math.sin(time*.45)*4);
        else if(profile==DrugVisualProfile.HEROIN) event.setPitch(event.getPitch()+strength*(float)(1+Math.sin(time*.35))*2.5f);
        else if(profile==DrugVisualProfile.MUSHROOM_BAD && impactTicks>0 && CCConfig.drugHallucinations.get()) {
            event.setRoll(event.getRoll()+strength*impactTicks/14f*(float)Math.sin((14-impactTicks)*.6)*3);
            event.setPitch(event.getPitch()+strength*impactTicks/14f*2);
        }
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){clear();}
}
