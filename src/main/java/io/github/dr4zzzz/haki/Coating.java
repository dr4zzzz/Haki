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
    /** The kneeling scene when Armament starts. Off for now; set true to bring it back. */
    private static final boolean KNEEL = false;
    private static final Map<Integer, Integer> timers = new HashMap<>();
    private static final Map<Integer,Integer> hardenAt=new HashMap<>();
    /** Players who have really earned Advanced Armament. They keep the red lightning. */
    private static final Set<Integer> masters=new HashSet<>();
    public static boolean advanced(Entity e) { return masters.contains(e.getId()); }
    /** Put the coating on again from the first frame. */
    static void again(Entity e) { timers.computeIfPresent(e.getId(),(id,age) -> 1); }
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
                if (state.advanced()) masters.add(state.entityId()); else masters.remove(state.entityId());
                if (state.agePlusOne() <= 0) {
                    hardenAt.remove(state.entityId());
                    var user=client.world.getEntityById(state.entityId());
                    if (timers.remove(state.entityId())!=null && user!=null && user.isAlive()) {
                        if (advanced(user)) Dominion.coatingEffect(user,false);
                        if (!PunchScene.playing(user)) client.world.playSound(user.getX(),user.getY(),user.getZ(),
                                SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK,SoundCategory.PLAYERS,.55f,.62f,false);
                    }
                }
                else {
                    timers.put(state.entityId(), state.agePlusOne());
                    var local = ctx.client().player;
                    if (KNEEL && local != null && local.getId() == state.entityId() && state.agePlusOne() == 1)
                        Ritual.begin(local);
                    if (state.agePlusOne()==1) {
                        boolean scene=local!=null && local.getId()==state.entityId() && Ritual.playing(local)
                                && !Ritual.conquering;
                        hardenAt.put(state.entityId(),scene?55:20);
                    }
                }
            }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { timers.clear(); hardenAt.clear(); masters.clear(); });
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
                    if (advanced(user)) Dominion.coatingEffect(user,true);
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

    public static void draw(AbstractClientPlayerEntity player, ModelPart pose, boolean left,
                            boolean sleeve, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        int cell = PunchScene.cell(player);
        if (cell==PunchPose.BARE || (cell<0 && !active(player)) || player.isInvisible() || !pose.visible) return;
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        // Reconstruct the stage from the server timer so new observers see the right frame.
        int elapsed = cell>=0 ? cell : elapsed(player);
        ArmWrap.draw(pose,left,slim,sleeve,matrices,buffers,light,elapsed,elapsed,cell<0 && HakiHud.low(player),advanced(player));
    }

    private static final class Arms extends FeatureRenderer<AbstractClientPlayerEntity,
            PlayerEntityModel<AbstractClientPlayerEntity>> {
        Arms(PlayerEntityRenderer renderer) { super(renderer); }
        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light,
                AbstractClientPlayerEntity player, float angle, float distance, float delta,
                float animation, float headYaw, float headPitch) {
            int cell=PunchScene.cell(player);
            if (cell==PunchPose.BARE || (cell<0 && !active(player)) || player.isInvisible()) return;
            float age=cell>=0 ? cell : elapsed(player)+delta;
            var model=getContextModel();
            collar(model.body,model.jacket.visible,matrices,buffers,light,
                    Ritual.ease((age-15)/8));
            draw(player, getContextModel().rightArm, false, getContextModel().rightSleeve.visible, matrices, buffers, light);
            draw(player, getContextModel().leftArm, true, getContextModel().leftSleeve.visible, matrices, buffers, light);
        }
    }
}
