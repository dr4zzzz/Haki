package io.github.dr4zzzz.haki;

import static org.lwjgl.opengl.GL32C.*;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.Entity;
import org.joml.*;
import org.slf4j.LoggerFactory;

/**
 * The impact frame of the punch, with both bodies in it. First a black puncher against a white Squire, lit out of
 * the fist, then the same with light and dark swapped. The scene stands still underneath, so each drawing is made
 * once and then shown again.
 */
public final class Duel {
    private Duel() {}
    private static SimpleFramebuffer both, puncher;
    private static InkFrame.Cutout cut;
    private static PunchScene made;
    private static int drawing, width, height;
    private static boolean show, again, disabled;
    /** Build server only: told whenever a drawing is on screen. */
    static Runnable watcher=() -> {};

    static String note() { return "disabled="+disabled+" flash="+Ritual.flash+" made="+(made!=null)+" drawing="+drawing+" show="+show+" again="+again; }
    static boolean works() { return !disabled && Ritual.flash; }

    private static boolean warm;
    /** Builds the shader and draws once, far out of sight, on joining a world. Otherwise the first punch hitches on impact. */
    static void warm(MinecraftClient mc) {
        if (warm || disabled || mc.world==null) return;
        warm=true;
        int[] viewport=new int[4];
        glGetIntegerv(GL_VIEWPORT,viewport);
        var tiny=new SimpleFramebuffer(16,16,true,MinecraftClient.IS_SYSTEM_MAC);
        try {
            both=clean(both,mc.getFramebuffer().textureWidth,mc.getFramebuffer().textureHeight);
            puncher=clean(puncher,both.textureWidth,both.textureHeight);
            tiny.beginWrite(true);
            InkFrame.duel(new InkFrame.Cutout(both.getColorAttachment(),both.getDepthAttachment(),.5f,.5f,.34f,.1f,0,false,
                    puncher.getColorAttachment(),puncher.getDepthAttachment()));
        } catch (RuntimeException ex) {
            LoggerFactory.getLogger("Haki").warn("Could not prepare the impact frame",ex);
        } finally {
            tiny.delete();
            mc.getFramebuffer().beginWrite(true);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }

    static void capture(WorldRenderContext ctx) {
        show=again=false;
        var mc=MinecraftClient.getInstance();
        var scene=PunchScene.inked();
        if (scene==null) { made=null; return; }
        if (ctx.matrixStack()==null) return;
        int w=mc.getFramebuffer().textureWidth,h=mc.getFramebuffer().textureHeight, now=scene.drawing();
        if (w<=0 || h<=0) return;
        if (made==scene && drawing==now && width==w && height==h) { show=again=true; return; }
        Entity me=mc.world.getEntityById(scene.user), squire=mc.world.getEntityById(scene.squire);
        if (me==null || squire==null) return;
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport=new int[4];
        glGetIntegerv(GL_VIEWPORT,viewport);
        try {
            both=clean(both,w,h);
            paint(ctx,both,me,squire);
            puncher=clean(puncher,w,h);
            paint(ctx,puncher,me);
            // Where the fist is on screen. The light comes out of it.
            var at=scene.knuckles().subtract(ctx.camera().getPos());
            var spot=new Vector4f(new Vector3f((float)at.x,(float)at.y,(float)at.z).rotate(ctx.camera().getRotation().conjugate(new Quaternionf())),1)
                    .mul(ctx.projectionMatrix());
            float x=spot.w>0 ? .5f+.5f*spot.x/spot.w : .5f, y=spot.w>0 ? .5f+.5f*spot.y/spot.w : .5f;
            cut=new InkFrame.Cutout(both.getColorAttachment(),both.getDepthAttachment(),x,y,.34f,now==0 ? .1f : .7f,
                    (float)scene.ink,false,puncher.getColorAttachment(),puncher.getDepthAttachment());
            made=scene;
            drawing=now;
            width=w;
            height=h;
            show=true;
        } catch (RuntimeException ex) {
            disabled=true;
            LoggerFactory.getLogger("Haki").warn("Skipping the impact frame of the punch",ex);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }
    private static SimpleFramebuffer clean(SimpleFramebuffer f,int w,int h) {
        if (f==null) f=new SimpleFramebuffer(w,h,true,MinecraftClient.IS_SYSTEM_MAC);
        if (f.textureWidth!=w || f.textureHeight!=h) f.resize(w,h,MinecraftClient.IS_SYSTEM_MAC);
        f.setClearColor(0,0,0,0);
        f.clear(MinecraftClient.IS_SYSTEM_MAC);
        return f;
    }
    private static void paint(WorldRenderContext ctx,SimpleFramebuffer into,Entity... bodies) {
        into.beginWrite(true);
        var dispatcher=MinecraftClient.getInstance().getEntityRenderDispatcher();
        float dt=ctx.tickCounter().getTickDelta(false);
        var m=ctx.matrixStack();
        try (var storage=new BufferAllocator(131072)) {
            var buffers=VertexConsumerProvider.immediate(storage);
            for (var body : bodies) {
                @SuppressWarnings("unchecked") var renderer=(EntityRenderer<Entity>)dispatcher.getRenderer(body);
                var at=body.getLerpedPos(dt).subtract(ctx.camera().getPos()).add(renderer.getPositionOffset(body,dt));
                m.push();
                try {
                    m.translate(at.x,at.y,at.z);
                    renderer.render(body,body.getYaw(dt),dt,m,
                            layer -> layer.getAffectedOutline().isPresent() ? buffers.getBuffer(layer) : TargetFrame.SKIP,
                            LightmapTextureManager.MAX_LIGHT_COORDINATE);
                    buffers.draw();
                } finally { m.pop(); }
            }
        }
    }

    public static void present() {
        if (!show) return;
        show=false;
        if (again ? InkFrame.hold() : InkFrame.duel(cut)) watcher.run();
        else disabled=true;
    }
    static void close() {
        if (both!=null) both.delete();
        if (puncher!=null) puncher.delete();
        both=puncher=null;
        made=null;
    }
}
