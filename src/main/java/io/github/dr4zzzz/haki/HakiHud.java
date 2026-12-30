package io.github.dr4zzzz.haki;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.particle.*;
import org.joml.Vector3f;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

final class HakiHud {
    private static int charge=-1,recovery,age=-1,armTicks;
    // Cue flight from the visible burst, independent of lingering particle lifetimes.
    private static final int BURST=24, DEPART=BURST+6, DOCK=DEPART+10;
    private static float fill;
    private static boolean shown=true,practice;
    private static KeyBinding toggle;
    private static ItemStack knot;
    static boolean unlocked() { return charge>=0 || practice; }

    static void init() {
        toggle=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.haki.hud",
                InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_V,"category.haki"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> {
            charge=age=-1; fill=armTicks=recovery=0; practice=false; shown=true;
        });
        ClientPlayNetworking.registerGlobalReceiver(Willpower.State.ID,(state,ctx) ->
            ctx.client().execute(() -> {
                if (charge<0) fill=Math.max(0,state.charge());
                charge=state.charge();
                armTicks=state.armTicks();
                recovery=state.recovery();
                if (state.awaken()) {
                    knot=new ItemStack(Haki.KNOT);
                    Haki.setCharge(knot,Haki.MAX);
                    age=0; shown=true; fill=0;
                }
            }));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            var p=mc.player;
            if (p==null || mc.isPaused()) return;
            practice=KnotItem.training(p);
            while (toggle.wasPressed()) {
                if (!unlocked()) p.sendMessage(Text.translatable("haki.locked"),true);
                else shown=!shown;
            }
            if (recovery>0) recovery--;
            if (!practice && Coating.active(p) && armTicks>0) armTicks--;
            if (age>=0) {
                age++;
                awaken(mc);
                if (age==DOCK) {
                    p.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP,0.48f,1.18f);
                    p.sendMessage(Text.literal(practice ? "Training preview  •  " : "Haki awakened  •  ")
                            .append(toggle.getBoundKeyLocalizedText()).append("  Toggle HUD"),true);
                }
                if (age>=DOCK+8) age=-1;
            }
            if (age<0 || age>=DEPART) fill+=((practice ? Haki.MAX : charge)-fill)*0.32f;
        });
        HudRenderCallback.EVENT.register((d,ticks) -> render(d,ticks.getTickDelta(false)));
    }

    private static final DustColorTransitionParticleEffect EMBER=new DustColorTransitionParticleEffect(
            new Vector3f(0.92f,0.055f,0.10f),new Vector3f(0.24f,0.015f,0.05f),0.68f);

    // Emit once per game tick. Vanilla owns movement, fading and particle settings.
    private static void awaken(MinecraftClient mc) {
        var p=mc.player;
        var world=mc.world;
        if (p==null || world==null || age>BURST) return;
        boolean first=mc.options.getPerspective().isFirstPerson();
        Vec3d forward=p.getRotationVec(1);
        Vec3d right=Vec3d.fromPolar(0,p.getYaw()+90);
        Vec3d up=right.crossProduct(forward).normalize();
        Vec3d centre=first ? p.getEyePos().add(forward.multiply(1.4)).add(up.multiply(-0.1))
                : p.getPos().add(0,1.05,0);
        if (age<=22) {
            float t=age/22f;
            double radius=(first ? 0.62 : 1.14)*(1-0.84*Ritual.ease(t));
            for (int i=0;i<2;i++) {
                double a=t*6.6+i*Math.PI;
                Vec3d offset=first ? right.multiply(radius*Math.cos(a)).add(up.multiply(radius*Math.sin(a)))
                        : new Vec3d(radius*Math.cos(a),1.25*t-0.65,radius*Math.sin(a));
                Vec3d point=centre.add(offset);
                world.addParticle(EMBER,point.x,point.y,point.z,-offset.x*0.04,0.006,-offset.z*0.04);
                if ((age+i)%3==0)
                    world.addParticle(ParticleTypes.ENCHANT,centre.x,centre.y,centre.z,offset.x,offset.y,offset.z);
            }
        }
        if (age==BURST) {
            for (int i=0;i<16;i++) {
                double a=i*Math.PI/8;
                Vec3d v=right.multiply(Math.cos(a)).add(up.multiply(Math.sin(a))).multiply(i%2==0 ? 0.065 : 0.035);
                world.addParticle(i%4==0 ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                        centre.x,centre.y,centre.z,v.x,v.y,v.z);
            }
        }
    }

    private static void render(DrawContext d,float dt) {
        var mc=MinecraftClient.getInstance();
        var p=mc.player;
        if (!shown || !unlocked() || mc.options.hudHidden || p==null || !p.isAlive() || p.isSpectator()) return;
        var m=d.getMatrices();
        if (age>=0 && age<DOCK) {
            float t=age+dt, travel=Ritual.ease((t-DEPART)/(DOCK-DEPART));
            float scale=(1.4f+1.1f*Ritual.ease(t/8))*(1-0.72f*travel);
            m.push();
            m.translate(MathHelper.lerp(travel,d.getScaledWindowWidth()*0.5f,55f),
                    MathHelper.lerp(travel,d.getScaledWindowHeight()*0.52f,28f)-18*Math.sin(travel*Math.PI),0);
            m.multiply(RotationAxis.POSITIVE_Z.rotation((float)(0.25*Math.sin(t*0.31))));
            m.scale(scale,scale,1);
            d.drawItem(knot,-8,-8);
            m.pop();
            return;
        }
        int value=practice ? Haki.MAX : charge;
        m.push();
        m.translate(8,8,0);
        int reserve=practice ? Willpower.CAP : armTicks;
        boolean active=Coating.active(p);
        int seconds=practice ? 0 : (recovery+19)/20;
        // The four wells around the knot fill clockwise. The sword drains separately.
        tile(d,33,6,28);
        glyph(d,35,12,KNOT,0xffa47146,0xffefc68a);
        float q=value==Haki.MAX ? 100 : Math.min(99,Math.round(fill));
        well(d,37,0,0,q*4,RED);
        well(d,67,10,1,q*4-100,RED);
        well(d,57,40,2,q*4-200,RED);
        well(d,27,30,3,q*4-300,RED);
        well(d,3,0,0,100f*reserve/Willpower.CAP,active ? 0xffed4327 : RED);
        tile(d,0,7,26);
        tile(d,68,7,26);
        glyph(d,3,10,SWORD,active ? 0xff160e19 : 0xff217676,active ? 0xffef3042 : 0xff96ffdf);
        glyph(d,71,10,CROWN,0xffc58321,0xffffec80);
        key(d,0,Ritual.activate);
        key(d,68,Ritual.conquer);
        number(d,13,Integer.toString((reserve+Willpower.UNIT-1)/Willpower.UNIT),active ? 0xffff9359 : LIGHT);
        number(d,81,seconds>0 ? seconds+"s" : value+"%",seconds>0 ? 0xffc5ad91 : LIGHT);
        m.pop();
    }

    private static final int DARK=0xff2a1009, BRASS=0xffad7929, LIGHT=0xffffdf95, RED=0xff951e18;
    private static final String[] KNOT={
        "..###..###..",
        ".#+++#o+++#.",
        "#+o#o+o##o+#",
        "+o###+o###o+",
        "#oo#o+oo#oo#",
        ".#ooo#oooo#.",
        "..###.####.."
    };
    private static final String[] SWORD={
        ".......###",
        "......#+o#",
        ".....#+o#.",
        "....#+o#..",
        ".#.#+o#...",
        ".o#+o#....",
        ".#oo#.....",
        "..##o#....",
        ".o#.##....",
        "#........."
    };
    private static final String[] CROWN={
        "..........",
        "....##....",
        "#..#++#..#",
        "+##+oo##++",
        "o++o++o+o#",
        "#oo#oo#oo#",
        "#++++++++#",
        "#oooooooo#",
        ".########."
    };

    private static void glyph(DrawContext d,int x,int y,String[] rows,int mid,int high) {
        for (int j=0;j<rows.length;j++) {
            String row=rows[j];
            for (int i=0;i<row.length();) {
                char c=row.charAt(i);
                int start=i++;
                while (i<row.length() && row.charAt(i)==c) i++;
                if (c!='.') d.fill(x+2*start,y+2*j,x+2*i,y+2*j+2,c=='#' ? DARK : c=='+' ? high : mid);
            }
        }
    }

    private static void tile(DrawContext d,int x,int y,int n) {
        for (int row=0;row<n;row++) {
            int edge=Math.min(row,n-1-row);
            int cut=Math.max(0,5-edge);
            int a=x+cut,b=x+n-cut;
            d.fill(a,y+row,b,y+row+1,row<n/2 ? 0xffce983a : BRASS);
            if (edge<2) continue;
            int inset=Math.max(2,7-edge)-cut;
            d.fill(a+inset,y+row,b-inset,y+row+1,DARK);
            if (edge>=4) d.fill(a+inset+1,y+row,b-inset-1,y+row+1,
                    row<6 ? 0xff60311a : row<n-6 ? 0xff875535 : 0xff724024);
        }
    }

    private static void well(DrawContext d,int x,int y,int turn,float amount,int color) {
        var m=d.getMatrices();
        m.push();
        m.translate(x,y,0);
        if (turn!=0) m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90f*turn));
        d.fill(1,0,19,5,BRASS);
        d.fill(0,1,20,4,BRASS);
        d.fill(1,1,19,4,0xff320c0b);
        int length=MathHelper.clamp((int)(amount>0 ? Math.max(1,Math.floor(amount*18/100)) : 0),0,18);
        if (length>0) {
            d.fill(1,1,1+length,4,color);
            for (int i=2;i<1+length;i+=6)
                d.fill(i,2,Math.min(i+3,1+length),3,0xffe39956);
        }
        m.pop();
    }

    private static void key(DrawContext d,int x,KeyBinding key) {
        var font=MinecraftClient.getInstance().textRenderer;
        String k=font.trimToWidth(key.getBoundKeyLocalizedText().getString(),13);
        int right=x+25;
        d.fill(right-font.getWidth(k)-2,23,right+1,33,DARK);
        d.drawTextWithShadow(font,k,right-font.getWidth(k)-1,24,LIGHT);
    }

    private static void number(DrawContext d,int x,String text,int color) {
        var font=MinecraftClient.getInstance().textRenderer;
        d.drawTextWithShadow(font,text,x-font.getWidth(text)/2,34,color);
    }
}
