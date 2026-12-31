package io.github.dr4zzzz.haki;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.IntConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import org.slf4j.LoggerFactory;

final class ImpactOptions extends Screen {
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("haki-impact.properties");
    static int duration=2, chance=10, volume=100;
    static boolean detail=true;
    private String hint="Aim at a mob before opening to preview.";

    ImpactOptions() { super(Text.literal("Haki impact frames")); }

    private static int read(Properties p,String key,int fallback,int min,int max) {
        try { return Math.clamp(Integer.parseInt(p.getProperty(key)),min,max); }
        catch (NumberFormatException e) { return fallback; }
    }
    static void load() {
        HakiPalette.init();
        if (!Files.isRegularFile(FILE)) return;
        Properties p=new Properties();
        try (var in=Files.newInputStream(FILE)) {
            p.load(in);
            HakiPalette.lightning=read(p,"lightningRGB",-1,-1,0xffffff);
            HakiPalette.slash=read(p,"slashRGB",-1,-1,0xffffff);
            duration=read(p,"ticks",2,1,12);
            chance=read(p,"armamentPercent",10,0,100);
            volume=read(p,"accentVolume",100,0,100);
            detail=Boolean.parseBoolean(p.getProperty("detail","true"));
            Ritual.flash=Boolean.parseBoolean(p.getProperty("enabled","true"));
        } catch (IOException | IllegalArgumentException e) {
            LoggerFactory.getLogger("Haki").warn("Could not load impact settings",e);
        }
    }
    static void save() {
        Properties p=new Properties();
        p.setProperty("lightningRGB",Integer.toString(HakiPalette.lightning));
        p.setProperty("slashRGB",Integer.toString(HakiPalette.slash));
        p.setProperty("ticks",Integer.toString(duration));
        p.setProperty("armamentPercent",Integer.toString(chance));
        p.setProperty("accentVolume",Integer.toString(volume));
        p.setProperty("detail",Boolean.toString(detail));
        p.setProperty("enabled",Boolean.toString(Ritual.flash));
        try (var out=Files.newOutputStream(FILE)) { p.store(out,"Haki client impact frames"); }
        catch (IOException e) { LoggerFactory.getLogger("Haki").warn("Could not save impact settings",e); }
    }
    @Override public void removed() { save(); super.removed(); }

    private void slider(int x,int y,int min,int max,int initial,String label,int scale,String suffix,IntConsumer set) {
        addDrawableChild(new SliderWidget(x,y,230,20,Text.empty(),(initial-min)/(double)(max-min)) {
            { updateMessage(); }
            private int current() { return min+(int)Math.round(value*(max-min)); }
            @Override protected void updateMessage() {
                setMessage(Text.literal(label+"  "+current()*scale+suffix));
            }
            @Override protected void applyValue() { set.accept(current()); }
        });
    }
    private String enabledLabel() { return Ritual.flash?"Frames on":"Frames off"; }
    private String styleLabel() { return detail?"Ink detail":"Outline only"; }
    private void button(int x,int y,int w,String label,ButtonWidget.PressAction action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label),action).dimensions(x,y,w,20).build());
    }
    @Override protected void init() {
        int x=width/2-115,y=height/2-70;
        button(x,y,113,enabledLabel(),b -> {
            Ritual.flash=!Ritual.flash;
            b.setMessage(Text.literal(enabledLabel()));
        });
        button(x+117,y,113,styleLabel(),b -> {
            detail=!detail;
            b.setMessage(Text.literal(styleLabel()));
        });
        slider(x,y+24,1,12,duration,"Duration",50," ms",v -> duration=v);
        slider(x,y+48,0,100,chance,"Armament crit chance",1,"%",v -> chance=v);
        slider(x,y+72,0,100,volume,"Extra hit sound",1,"%",v -> volume=v);
        button(x,y+96,113,"Preview",b -> {
            if (!Ritual.flash) { hint="Turn frames on to preview."; return; }
            if (client.world!=null && client.crosshairTarget instanceof EntityHitResult hit
                    && hit.getEntity() instanceof LivingEntity mob && mob.isAlive()) {
                close();
                TargetFrame.start(client.world,mob.getId());
            } else hint="Close, aim at a nearby mob and reopen.";
        });
        button(x+117,y+96,113,"Reset",b -> {
            duration=2; chance=10; volume=100; detail=Ritual.flash=true;
            clearChildren();
            init();
        });
        button(x,y+136,113,"Colours",b -> client.setScreen(new ColourOptions(this)));
        button(x+117,y+136,113,"Done",b -> close());
    }
    @Override public void render(DrawContext draw,int mx,int my,float delta) {
        super.render(draw,mx,my,delta);
        draw.drawCenteredTextWithShadow(textRenderer,title,width/2,height/2-89,0xffffcf72);
        draw.drawCenteredTextWithShadow(textRenderer,Text.literal(hint),width/2,height/2+52,0xffdddddd);
    }
}
