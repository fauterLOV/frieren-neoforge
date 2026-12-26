package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;
import static com.mak.frieren.client.SpellInk.ramp;
import static com.mak.frieren.client.SpellInk.sample;

/** World-space cores, a granular sheath, and a separately composited additive light pass. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class JudradjimVisuals {
    private static final RenderType BODY = FrierenRenderTypes.JUDRADJIM;
    private static final RenderType LIGHT = FrierenRenderTypes.JUDRADJIM_LIGHT;
    private static final int LIFE = 11;
    private static final int NUCLEUS=0, ARC=1, FORK=2, STRIKE=3, FILAMENT=4;
    private static final int LIGHT_DISCHARGE=5, LIGHT_MARK=6, SHEATH=7;
    private static final List<Cast> ACTIVE = ClientFxState.track(new ArrayList<>());
    private static int nextSeed=1;
    public static int boltsDrawn, castsDrawn;
    private JudradjimVisuals() {}

    private record Arc(Vec3[] path, Vec3[][] forks, Vec3[] filament, Vec3 end,
                       boolean primary, int key, float half) {}
    private record Cast(Vec3 origin, Vec3 nucleus, Vec3[][] cage, Arc[] arcs, long born) {}

    public static void addCast(float[] segments) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null || segments.length<6) return;
        int count=Math.min(64,segments.length/6);
        Vec3 eye=point(segments,0), direction=Vec3.ZERO;
        double advance=1.05;
        for(int i=0;i<count;i++) {
            int at=6*i; Vec3 start=point(segments,at);
            if(start.distanceToSqr(eye)<0.0001) {
                Vec3 delta=point(segments,at+3).subtract(start);
                direction=direction.add(delta.normalize());
                advance=Math.min(advance,delta.length()*0.48);
            }
        }
        if(direction.lengthSqr()<1.0E-6) direction=new Vec3(0,0,1);
        direction=direction.normalize();
        Vec3 nucleus=eye.add(direction.scale(advance));
        Arc[] arcs=new Arc[count]; int key=nextSeed++*131;
        for(int i=0;i<count;i++) {
            int at=6*i; Vec3 start=point(segments,at);
            boolean primary=start.distanceToSqr(eye)<0.0001;
            // Only the primary source moves forward; chain endpoints remain server-authored.
            arcs[i]=arc(primary?nucleus:start,point(segments,at+3),primary,key+i);
        }
        // Cache the major bends once, so geometry agrees between materials and camera angles.
        ACTIVE.add(new Cast(eye,nucleus,cage(nucleus,direction,key),arcs,mc.level.getGameTime()));
        if(ACTIVE.size()>16) ACTIVE.remove(0);
    }
    private static Vec3 point(float[] v,int i) { return new Vec3(v[i],v[i+1],v[i+2]); }
    public static int activeCasts() { return ACTIVE.size(); }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc=Minecraft.getInstance(); if(mc.level==null) return;
        long now=mc.level.getGameTime(); ACTIVE.removeIf(c->now-c.born>=LIFE);
        if(ACTIVE.isEmpty()) return;
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f pose=event.getPoseStack().last().pose(); Vec3 camera=event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers=mc.renderBuffers().bufferSource();
        renderPass(buffers.getBuffer(BODY),pose,camera,now,partial,false); buffers.endBatch(BODY);
        renderPass(buffers.getBuffer(LIGHT),pose,camera,now,partial,true); buffers.endBatch(LIGHT);
    }
    private static void renderPass(VertexConsumer out,Matrix4f pose,Vec3 camera,long now,float partial,boolean lightPass) {
        for(Cast c:ACTIVE) {
            float age=Math.max(0F,(now-c.born)+partial);
            draw(new SpellInk(out,pose,camera,age),c,age,camera,lightPass);
            if(!lightPass) castsDrawn++;
        }
    }
    private static void draw(SpellInk ink,Cast c,float age,Vec3 camera,boolean lightPass) {
        for(Arc arc:c.arcs) {
            float t=age-(arc.primary?0.45F:1.35F); if(t<=0) continue;
            float strike=ramp(t/0.45F);
            float echo=ramp((t-3.2F)/0.45F)*(1F-ramp((t-3.8F)/1.1F));
            float energy=(strike*(1F-0.57F*ramp((t-0.8F)/2.1F))+0.54F*echo)
                    *(1F-ramp((age-5.2F)/5.8F));
            if(energy<0.01F) continue;
            float tag=sample(arc.key,103);
            if(lightPass) {
                ink.stroke(arc.path,arc.half*2.0F,arc.half*0.90F,LIGHT_DISCHARGE,tag,energy*0.045F);
                for(int i=0;i<arc.forks.length;i++) ink.stroke(arc.forks[i],arc.half*0.85F,
                        arc.half*0.12F,LIGHT_DISCHARGE,sample(arc.key,110+i),energy*0.026F);
            } else {
                // Both pigment layers are world-space meshes. A broad billboard on these
                // sharp bends would create triangular sails when viewed down the fan.
                boolean drawn=ink.tube(arc.path,arc.half*0.55F,arc.half*0.25F,SHEATH,tag,energy*0.82F,8);
                drawn|=ink.tube(arc.path,arc.half*0.27F,arc.half*0.12F,ARC,tag,energy,6);
                if(drawn) boltsDrawn++;
                for(int i=0;i<arc.forks.length;i++) {
                    ink.tube(arc.forks[i],arc.half*0.14F,arc.half*0.018F,FILAMENT,
                            sample(arc.key,110+i),energy*0.88F,5);
                    ink.stroke(arc.forks[i],arc.half*0.31F,arc.half*0.035F,FORK,
                            sample(arc.key,110+i),energy*0.82F);
                }
                ink.tube(arc.filament,arc.half*0.042F,arc.half*0.015F,FILAMENT,tag,energy*0.85F,4);
            }
            float flash=strike*(1F-ramp(t/3.6F))+0.42F*echo;
            if(flash>0.01F) {
                float size=(arc.primary?0.32F:0.19F)*(0.60F+0.32F*ramp(t/1.8F));
                ink.mark(arc.end,lightPass?size*1.5F:size,lightPass?LIGHT_MARK:STRIKE,
                        sample(arc.key,101),lightPass?flash*0.030F:flash*0.72F);
            }
        }
        float charge=1F-ramp((age-0.65F)/3F); if(charge<=0.01F) return;
        boolean close=c.origin.distanceToSqr(camera)<2.25;
        float size=(0.15F+0.12F*ramp(age/1.1F))*(close?0.62F:1F);
        ink.mark(c.nucleus,lightPass?size*1.6F:size,lightPass?LIGHT_MARK:NUCLEUS,0F,
                charge*(lightPass?0.045F:close?0.50F:0.75F));
        for(int i=0;i<c.cage.length;i++) {
            float energy=charge*(close?0.40F:0.75F);
            if(lightPass) ink.stroke(c.cage[i],0.040F,0.025F,LIGHT_DISCHARGE,i*0.25F,energy*0.055F);
            else ink.tube(c.cage[i],0.010F,0.005F,FILAMENT,i*0.25F,energy,5);
        }
    }
    private static Arc arc(Vec3 start,Vec3 end,boolean primary,int key) {
        Vec3 delta=end.subtract(start); float distance=(float)delta.length();
        Vec3 axis=distance>0.0001F?delta.scale(1.0/distance):new Vec3(0,0,1);
        Vec3 side=SpellInk.perpendicular(axis),up=side.cross(axis).normalize();
        int n=Math.max(4,Math.min(26,(int)(distance*2.1F)+3));
        float swing=Math.min(distance*0.10F,primary?0.62F:0.25F);
        float half=Math.min(distance*0.085F,primary?0.19F:0.105F),tag=sample(key,103);
        Vec3[] path=new Vec3[n+1],filament=new Vec3[n+1];
        path[0]=filament[0]=start; path[n]=filament[n]=end;
        for(int i=1;i<n;i++) {
            float u=i/(float)n,envelope=(float)Math.sin(Math.PI*u);
            double kink=(i%2==0?1:-1)*(0.18+sample(key,24+i)*0.43);
            double x=0.52*Math.sin(9*u+tag*6.28)+kink+(sample(key,i)-0.5)*0.20;
            double y=0.44*Math.sin(14*u+2*tag)+sample(key,64+i)-0.5-0.55*kink;
            path[i]=start.add(delta.scale(u)).add(side.scale(swing*envelope*x)).add(up.scale(swing*envelope*y));
            double separation=Math.min(0.12,distance*0.015)*envelope;
            filament[i]=path[i].add(side.scale(separation*(0.8+0.5*Math.sin(i*2.7+tag))));
        }
        int count=primary&&distance>1.6F?3:distance>0.5F?1:0;
        Vec3[][] forks=new Vec3[count][];
        for(int i=0;i<count;i++) {
            int at=Math.min(n-1,Math.max(1,(i+1)*n/(count+1)));
            float variation=sample(key,110+i);
            float length=Math.min(primary?1.6F:0.62F,distance*(0.09F+0.10F*variation));
            Vec3 root=path[at]; double angle=(i+0.27*tag)*2.4+tag*6.28;
            Vec3 out=side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            forks[i]=new Vec3[]{root,root.add(axis.scale(0.19*length)).add(out.scale(0.42*length)),
                    root.add(axis.scale(0.47*length)).add(out.scale(0.29*length)),
                    root.add(axis.scale(0.73*length)).add(out.scale(0.87*length))};
        }
        return new Arc(path,forks,filament,end,primary,key,half);
    }
    private static Vec3[][] cage(Vec3 center,Vec3 axis,int key) {
        Vec3 side=SpellInk.perpendicular(axis),up=side.cross(axis).normalize();
        Vec3[][] result=new Vec3[3][];
        for(int ring=0;ring<3;ring++) {
            Vec3 a=ring==0?side:axis,b=ring==2?side:up; result[ring]=new Vec3[11];
            double offset=sample(key,190+ring)*Math.PI*2;
            for(int i=0;i<=10;i++) {
                double angle=offset+i*Math.PI*1.55/10;
                double r=0.23+0.010*Math.sin(i*2.9+ring);
                result[ring][i]=center.add(a.scale(Math.cos(angle)*r)).add(b.scale(Math.sin(angle)*r));
            }
        }
        return result;
    }
}
