package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL32C.*;

/** Freeze a cutout of the actual victim for the selected duration. No world colour enters this pass. */
public final class TargetFrame {
    private static SimpleFramebuffer mask;
    private static ClientWorld world;
    private static int entity, ticks;
    private static float focusX,focusY,reach,beat,seed;
    private static boolean captured, show, disabled, accent, above;

    /** A blow along the player's own aim. */
    static void start(ClientWorld level,int target) { start(level,target,false); }
    /** Above: the blow came down on the victim's head, as with lightning or the falling mace. */
    static void start(ClientWorld level,int target,boolean fromAbove) {
        if (disabled) return;
        above=fromAbove;
        accent=true;
        entity=target;
        world=level;
        ticks=3;
        captured=show=false;
    }

    static void tick(MinecraftClient mc) {
        if (world!=mc.world || !Ritual.flash || mc.player==null || !mc.player.isAlive()
                || (ticks>0 && !mc.isPaused() && --ticks==0)) {
            world=null;
            ticks=0;
            captured=show=false;
        }
    }

    // Skip labels, leashes, glint and other layers that do not form an entity outline.
    private static final VertexConsumer SKIP=new VertexConsumer() {
        public VertexConsumer vertex(float x,float y,float z) { return this; }
        public VertexConsumer color(int r,int g,int b,int a) { return this; }
        public VertexConsumer texture(float u,float v) { return this; }
        public VertexConsumer overlay(int u,int v) { return this; }
        public VertexConsumer light(int u,int v) { return this; }
        public VertexConsumer normal(float x,float y,float z) { return this; }
    };

    static void capture(WorldRenderContext ctx) {
        show=false;
        if (disabled || ticks<=0 || ctx.world()!=world || ctx.matrixStack()==null || !Ritual.flash) return;
        var mc=MinecraftClient.getInstance();
        int w=mc.getFramebuffer().textureWidth,h=mc.getFramebuffer().textureHeight;
        if (w<=0 || h<=0) return;
        if (captured) {
            show=mask.textureWidth==w && mask.textureHeight==h;
            beat=progress(ctx);
            return;
        }
        if (!(world.getEntityById(entity) instanceof LivingEntity victim)
                || victim.isInvisibleTo(mc.player) || victim==mc.getCameraEntity()) return;
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport=new int[4];
        glGetIntegerv(GL_VIEWPORT,viewport);
        if (glGetQueryi(GL_SAMPLES_PASSED,GL_CURRENT_QUERY)!=0) return;
        var matrices=ctx.matrixStack();
        matrices.push();
        int query=glGenQueries();
        try (var storage=new BufferAllocator(131072)) {
            if (mask==null) mask=new SimpleFramebuffer(w,h,true,MinecraftClient.IS_SYSTEM_MAC);
            if (mask.textureWidth!=w || mask.textureHeight!=h) mask.resize(w,h,MinecraftClient.IS_SYSTEM_MAC);
            mask.setClearColor(0,0,0,0);
            mask.clear(MinecraftClient.IS_SYSTEM_MAC);
            mask.beginWrite(true);
            var renderer=mc.getEntityRenderDispatcher().getRenderer(victim);
            float dt=ctx.tickCounter().getTickDelta(false);
            var pos=victim.getLerpedPos(dt).subtract(ctx.camera().getPos()).add(renderer.getPositionOffset(victim,dt));
            matrices.translate(pos.x,pos.y,pos.z);
            // Freeze the projection with the mask, even if the camera moves.
            var focus=new org.joml.Vector4f(0,victim.getHeight()*(above?1:.53f),0,1)
                    .mul(matrices.peek().getPositionMatrix()).mul(ctx.projectionMatrix());
            focusX=focus.w>0 ? .5f+.5f*focus.x/focus.w : .5f;
            focusY=focus.w>0 ? .5f+.5f*focus.y/focus.w : .5f;
            // Half extent in screen heights. Point-blank giants stop short of filling the view.
            reach=focus.w>0 ? MathHelper.clamp(.25f*Math.max(victim.getHeight(),victim.getWidth())
                    *Math.abs(ctx.projectionMatrix().m11())/focus.w,.03f,.62f) : .4f;
            // A melee hit lands where the crosshair is, unless the victim is nowhere near it.
            if (!above && Math.hypot((.5f-focusX)*w/h,.5f-focusY)<reach*1.3f) focusX=focusY=.5f;
            seed=java.util.concurrent.ThreadLocalRandom.current().nextFloat();
            var buffers=VertexConsumerProvider.immediate(storage);
            // Test just this isolated draw once. Empty/off-screen silhouettes must never
            // replace the player's view with an empty black screen.
            glBeginQuery(GL_SAMPLES_PASSED,query);
            try {
                renderer.render(victim,MathHelper.lerpAngleDegrees(dt,victim.prevYaw,victim.getYaw()),
                        dt,matrices,layer -> layer.getAffectedOutline().isPresent()
                            ? buffers.getBuffer(layer) : SKIP,LightmapTextureManager.MAX_LIGHT_COORDINATE);
                buffers.draw();
            } finally {
                glEndQuery(GL_SAMPLES_PASSED);
            }
            captured=show=glGetQueryObjecti(query,GL_QUERY_RESULT)>0;
            ticks=captured?ImpactOptions.duration:0;
            beat=0;
            if (!captured) world=null;
        } catch (RuntimeException ex) {
            disabled=true;
            LoggerFactory.getLogger("Haki").warn("Skipping unsupported target outline pass",ex);
        } finally {
            glDeleteQueries(query);
            matrices.pop();
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }

    private static float progress(WorldRenderContext ctx) {
        float left=ticks-ctx.tickCounter().getTickDelta(false);
        return MathHelper.clamp(1-left/ImpactOptions.duration,0,1);
    }

    public static void present() {
        if (!show || !Ritual.flash || mask==null) return;
        show=false;
        if (InkFrame.outline(new InkFrame.Cutout(mask.getColorAttachment(),
                mask.getDepthAttachment(),focusX,focusY,reach,beat,seed,above)) && accent) {
            accent=false;
            if (ImpactOptions.volume==0) return;
            var rng=java.util.concurrent.ThreadLocalRandom.current();
            accentSound("ink",.86f+rng.nextFloat()*.04f,.982f+rng.nextFloat()*.036f);
        }
    }

    private static void accentSound(String id,float volume,float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(
                new net.minecraft.client.sound.PositionedSoundInstance(
                        net.minecraft.util.Identifier.of("haki",id),net.minecraft.sound.SoundCategory.PLAYERS,
                        volume*ImpactOptions.volume/100f,pitch,net.minecraft.client.sound.SoundInstance.createRandom(),false,0,
                        net.minecraft.client.sound.SoundInstance.AttenuationType.NONE,0,0,0,true));
    }

    static void close() {
        if (mask!=null) mask.delete();
        mask=null;
        world=null;
    }
}
