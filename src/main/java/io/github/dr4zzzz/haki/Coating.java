package io.github.dr4zzzz.haki;

import java.util.*;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.*;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.*;
import net.minecraft.util.Identifier;

public final class Coating {
    private static final Identifier INK = Identifier.of("haki", "textures/entity/ink.png");
    private static final Map<Integer, Integer> timers = new HashMap<>();
    private static final Map<Integer,Integer> hardenAt=new HashMap<>();
    private static final ModelPart[] parts = new ModelPart[8 * 16];
    static final Identifier FLECK = Identifier.of("haki", "textures/entity/fleck.png");
    static final ModelPart SPARK = spark();
    private static ModelPart spark() {
        var data = new ModelData();
        data.getRoot().addChild("spark", ModelPartBuilder.create().uv(0, 0)
            .cuboid(-0.5f, -0.5f, -0.5f, 1, 1, 1), ModelTransform.NONE);
        return TexturedModelData.of(data, 4, 4).createModel().getChild("spark");
    }

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Armament.State.ID, (state, ctx) ->
            ctx.client().execute(() -> {
                var client=ctx.client();
                if (client.world==null) return;
                if (state.agePlusOne() <= 0) {
                    hardenAt.remove(state.entityId());
                    var user=client.world.getEntityById(state.entityId());
                    if (timers.remove(state.entityId())!=null && user!=null && user.isAlive()) {
                        Dominion.coatingEffect(user,false);
                        client.world.playSound(user.getX(),user.getY(),user.getZ(),
                                SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK,SoundCategory.PLAYERS,.55f,.62f,false);
                    }
                }
                else {
                    timers.put(state.entityId(), state.agePlusOne());
                    var local = ctx.client().player;
                    if (local != null && local.getId() == state.entityId() && state.agePlusOne() == 1)
                        Ritual.begin(local);
                    if (state.agePlusOne()==1) {
                        boolean scene=local!=null && local.getId()==state.entityId() && Ritual.playing(local)
                                && !Ritual.conquering;
                        hardenAt.put(state.entityId(),scene?55:20);
                    }
                }
            }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { timers.clear(); hardenAt.clear(); });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world==null || client.isPaused()) return;
            timers.keySet().removeIf(id -> client.world.getEntityById(id)==null);
            timers.replaceAll((id,t) -> t+1);
            hardenAt.entrySet().removeIf(e -> {
                var user=client.world.getEntityById(e.getKey());
                if (user==null || !timers.containsKey(e.getKey())) return true;
                int age=timers.get(e.getKey())-1;
                if (age<e.getValue() && (age<20 || (user==client.player && Ritual.playing(user)))) return false;
                if (user.isAlive()) {
                    Dominion.coatingEffect(user,true);
                    client.world.playSound(user.getX(),user.getY(),user.getZ(),SoundEvents.BLOCK_ANVIL_LAND,
                            SoundCategory.PLAYERS,.42f,.62f,false);
                }
                return true;
            });
        });
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer playerRenderer)
                helper.register(new Arms(playerRenderer));
        });
    }

    public static boolean active(LivingEntity player) {
        return player instanceof AbstractClientPlayerEntity && player.isAlive() && timers.containsKey(player.getId());
    }

    public static int elapsed(LivingEntity player) {
        return Math.max(0,timers.getOrDefault(player.getId(),1)-1);
    }

    // Two whole skin pixels across the shoulder, one along the outer chest.
    static void collar(ModelPart body,boolean jacket,MatrixStack m,VertexConsumerProvider buffers,
                       int light,float progress) {
        if (!body.visible || progress<=0) return;
        m.push();
        body.rotate(m);
        float pad=jacket ? 0.25f : 0;
        float col=(8+2*pad)/8, row=(12+2*pad)/12;
        var out=buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(FLECK));
        for (int sign=-1;sign<=1;sign+=2) {
            int rows=Math.min(4,(int)(progress*4+0.5f));
            for (int i=0;i<rows;i++) {
                float w=(i<2 && progress>=0.5f ? 2 : 1)*col;
                block(m,out,sign*(4+pad+0.015f-w/2),-pad+(i+0.5f)*row,0,
                        w,row,4+2*pad+0.04f,light,0xff0b0b0e);
            }
        }
        m.pop();
    }

    static void block(MatrixStack m,VertexConsumer out,float x,float y,float z,
                      float w,float h,float d,int light,int color) {
        m.push();
        m.translate(x/16,y/16,z/16);
        m.scale(w,h,d);
        SPARK.render(m,out,light,OverlayTexture.DEFAULT_UV,color);
        m.pop();
    }

    private static ModelPart part(boolean left, boolean slim, boolean sleeve, int frame) {
        int index = (frame << 3) | (left ? 1 : 0) | (slim ? 2 : 0) | (sleeve ? 4 : 0);
        if (parts[index] == null) {
            ModelData data = new ModelData();
            float x = left ? -1 : slim ? -2 : -3;
            data.getRoot().addChild("shell", ModelPartBuilder.create().uv(0, (frame + (slim ? 16 : 0)) * 16)
                    .cuboid(x, -2, -2, slim ? 3 : 4, 12, 4, new Dilation(sleeve ? 0.26f : 0.012f)),
                    ModelTransform.NONE);
            parts[index] = TexturedModelData.of(data, 16, 512).createModel().getChild("shell");
        }
        return parts[index];
    }

    public static void draw(AbstractClientPlayerEntity player, ModelPart pose, boolean left,
                            boolean sleeve, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (!active(player) || player.isInvisible() || !pose.visible) return;
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        // Reconstruct the stage from the server timer so new observers see the right frame.
        int elapsed = elapsed(player);
        int frame = Math.min(15, elapsed * 16 / 20);
        paint(pose, left, slim, sleeve, matrices, buffers, light, elapsed, frame, HakiHud.low(player));
    }

    static void paint(ModelPart pose, boolean left, boolean slim, boolean sleeve, MatrixStack matrices,
                      VertexConsumerProvider buffers, int light, int elapsed, int frame, boolean low) {
        ModelPart shell = part(left, slim, sleeve, frame);
        shell.copyTransform(pose);
        shell.render(matrices, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(INK)),
                light, OverlayTexture.DEFAULT_UV);
        stream(pose, matrices, buffers, left, slim, elapsed, frame, low);
    }

    // Local coordinates keep the stream aligned to each arm during punches and camera turns.
    private static void stream(ModelPart pose, MatrixStack matrices, VertexConsumerProvider buffers,
                               boolean left, boolean slim, int elapsed, int frame, boolean low) {
        matrices.push();
        pose.rotate(matrices);
        float center = (left ? 1 : -1) * (slim ? 0.5f : 1f);
        var vertices = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(FLECK));
        int full=LightmapTextureManager.MAX_LIGHT_COORDINATE;
        float half=slim ? 1.5f : 2f;
        int phase=(elapsed+(left?5:0))%(low?14:54);
        boolean charging=frame<15;
        // Keep the red seam on the advancing edge of the black coating.
        if (charging || phase<4) {
            float y=charging ? 9.8f-frame*.77f : 8.5f;
            for (int j=0;j<6;j++) {
                float dx=(j/5f-.5f)*2*half;
                float offset=((elapsed/2+j*7)%3-1)*.42f;
                block(matrices,vertices,center+dx,y+offset,-2.34f,
                        half*.46f,.51f,.12f,full,j==2?0xfff62939:0xff9e071a);
                if (charging) block(matrices,vertices,center+(left?1:-1)*(half+.34f),
                        y-offset,j*.8f-2,.13f,.43f,.87f,full,0xff85091c);
            }
        }
        if (!charging) {
            int sweep=(elapsed+(left?11:0))%64;
            if (sweep<20) {
                float y=9.5f-.55f*sweep;
                for(int i=0;i<3;i++)
                    block(matrices,vertices,center+(i-1)*half*.6f,y+i*.28f,-2.31f,
                            half*.65f,.45f,.08f,full,i==1?0xff54101b:0xff300a12);
            }
        }
        for (int i=0;i<(low?4:2);i++) {
            int age=(elapsed+7*i+(left?4:0))%(charging?10:22);
            if (age>=9) continue;
            float size=.48f*(1-age/10f);
            block(matrices,vertices,center+(i%2==0?1:-1)*(half+.5f+age*.09f),
                    9.6f-age*.38f,-1.8f+.71f*i,size,size*1.4f,size,full,
                    low?0xffe8202a:0xff870d1c);
        }
        matrices.pop();
    }

    private static final class Arms extends FeatureRenderer<AbstractClientPlayerEntity,
            PlayerEntityModel<AbstractClientPlayerEntity>> {
        Arms(PlayerEntityRenderer renderer) { super(renderer); }
        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light,
                AbstractClientPlayerEntity player, float angle, float distance, float delta,
                float animation, float headYaw, float headPitch) {
            if (!active(player) || player.isInvisible()) return;
            float age=elapsed(player)+delta;
            var model=getContextModel();
            collar(model.body,model.jacket.visible,matrices,buffers,light,
                    Ritual.ease((age-15)/8));
            draw(player, getContextModel().rightArm, false, getContextModel().rightSleeve.visible, matrices, buffers, light);
            draw(player, getContextModel().leftArm, true, getContextModel().leftSleeve.visible, matrices, buffers, light);
        }
    }
}
