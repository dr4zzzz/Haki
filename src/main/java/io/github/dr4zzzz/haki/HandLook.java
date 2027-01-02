package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.*;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.client.sound.*;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import org.joml.*;

/** After a step the player looks at their own hand: the red of Advanced Armament tries to catch. Numbers are in HandPose. */
public final class HandLook {
    private HandLook() {}
    private static int waiting, step, age=-1;
    private static boolean released;
    /** The red has taken the whole arm: the bar hands over to the treasure chest. */
    private static final int CHEST=60;
    private static SoundInstance sound;

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Trial.Quarter.ID,(q,ctx) -> ctx.client().execute(() ->
                waiting=MathHelper.clamp(q.done(),1,4)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> { waiting=0; age=-1; sound=null; });
        ClientTickEvents.END_CLIENT_TICK.register(HandLook::tick);
        HudRenderCallback.EVENT.register((d,ticks) -> bar(d,ticks.getTickDelta(false)));
        ChestView.init();
    }

    private static void tick(MinecraftClient mc) {
        if (mc.player==null || mc.isPaused()) return;
        ChestView.tick(mc);
        if (age>=0 && !mc.player.isAlive()) end(mc);
        if (waiting>0 && !PunchScene.playing(mc.player)) { // The first frame back in the player's own eyes.
            if (age>=0) end(mc);
            step=waiting;
            waiting=age=0;
            released=false;
            sound=PunchScene.close(Trial.LOOK[step-1],1);
            return;
        }
        if (age<0) return;
        boolean press=mc.options.attackKey.isPressed() || mc.options.useKey.isPressed();
        if (!press) released=true;
        // Fighting comes first. The unlock itself is only cut short once the red has taken the arm.
        else if (released && age>(step<4 ? 4 : HandPose.T0+HandPose.SURGE+25)) { end(mc); return; }
        if (++age==CHEST && step==4) ChestView.start();
        if (age>=HandPose.length(step)) { sound=null; end(mc); }
    }
    private static void end(MinecraftClient mc) {
        age=-1;
        if (sound!=null) mc.getSoundManager().stop(sound);
        sound=null;
        mc.gameRenderer.firstPersonRenderer.resetEquipProgress(Hand.MAIN_HAND);
        mc.gameRenderer.firstPersonRenderer.resetEquipProgress(Hand.OFF_HAND);
        Coating.again(mc.player); // Armament may still be on, as with the Training Knot.
    }

    /** True for the one tick in which a look begins. */
    static boolean fresh() { return age==0; }
    static int step() { return age<0 ? 0 : step; }
    /** The fourth look is on or about to start, so the HUD keeps the secret. */
    static boolean unlocking() { return waiting==4 || age>=0 && step==4; }
    /** Degrees the surge kicks the view. */
    public static float kick(float delta) {
        return age<0 || MinecraftClient.getInstance().options.getPerspective()!=Perspective.FIRST_PERSON ? 0
                : (float)HandPose.jolt(step,age+delta)*.67f;
    }

    /** Draws the arm in place of both hands. Camera space: one block is 16 units, -z is ahead. */
    public static boolean draw(float delta,MatrixStack m,VertexConsumerProvider.Immediate buffers,ClientPlayerEntity p,int light) {
        if (age<0) return false;
        var mc=MinecraftClient.getInstance();
        if (p.isInvisible() || !(mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerEntityRenderer renderer)) return true;
        boolean left=p.getMainArm()==Arm.LEFT;
        SkinTextures skin=p.getSkinTextures();
        boolean slim=skin.model()==SkinTextures.Model.SLIM;
        var model=renderer.getModel();
        ModelPart arm=left ? model.leftArm : model.rightArm, sleeve=left ? model.leftSleeve : model.rightSleeve;
        var armWas=arm.getTransform();
        var sleeveWas=sleeve.getTransform();
        boolean armShown=arm.visible, sleeveShown=sleeve.visible;
        var hold=HandPose.hold(step,age+delta,left);
        double[][] r=hold.turn();
        m.push();
        try {
            m.translate(hold.at()[0]/16,hold.at()[1]/16,hold.at()[2]/16);
            m.multiply(new Quaternionf().setFromNormalized(new Matrix3f(column(r,0),column(r,1),column(r,2))));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180)); // Model parts hang down and face the other way.
            m.translate((left ? -1 : 1)*(slim ? .5f : 1f)/16,0,0);
            for (var part : new ModelPart[]{arm,sleeve}) {
                part.setPivot(0,0,0);
                part.setAngles(0,0,0);
                part.visible=true;
            }
            sleeve.visible=p.isPartVisible(left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE);
            arm.render(m,buffers.getBuffer(RenderLayer.getEntitySolid(skin.texture())),light,OverlayTexture.DEFAULT_UV);
            sleeve.render(m,buffers.getBuffer(RenderLayer.getEntityTranslucent(skin.texture())),light,OverlayTexture.DEFAULT_UV);
            ArmWrap.red(arm,left,slim,sleeve.visible,m,buffers,light,HandPose.red(step,age+delta));
            buffers.draw();
        } finally {
            m.pop();
            arm.setTransform(armWas);
            sleeve.setTransform(sleeveWas);
            arm.visible=armShown;
            sleeve.visible=sleeveShown;
        }
        return true;
    }
    private static Vector3f column(double[][] r,int c) { return new Vector3f((float)r[0][c],(float)r[1][c],(float)r[2][c]); }

    /** Four quarters above the hotbar, nothing else. The newest one fills while the red peaks. */
    private static void bar(DrawContext d,float delta) {
        var mc=MinecraftClient.getInstance();
        if (age<0 || step==4 && age>=CHEST || mc.options.hudHidden || mc.player==null) return;
        double t=age+delta;
        int alpha=(int)(255*HandPose.shown(step,t));
        if (alpha<8) return;
        int a=alpha<<24, w=24, x=d.getScaledWindowWidth()/2-(4*w+6)/2, y=d.getScaledWindowHeight()-62;
        for (int i=0;i<4;i++,x+=w+2) {
            d.fill(x-1,y-1,x+w+1,y+4,a|0x100a19);
            d.fill(x,y,x+w,y+3,a|0x3a0409);
            int full=i<step-1 ? w : i==step-1 ? (int)(w*HandPose.fill(step,t)) : 0;
            if (full<=0) continue;
            d.fill(x,y,x+full,y+3,a|0x96112d);
            d.fill(x,y,x+full,y+1,a|0xc61938);
            if (i==step-1 && full<w) d.fill(x+full-1,y,x+full,y+3,a|0xfff3cc);
        }
    }
}
