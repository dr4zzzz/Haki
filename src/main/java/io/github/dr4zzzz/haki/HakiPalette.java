package io.github.dr4zzzz.haki;

import java.io.IOException;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import org.slf4j.LoggerFactory;

final class HakiPalette {
    // -1 means the original artwork. Black is a valid RGB choice.
    static int lightning=-1,slash=-1;
    private static final Map<Identifier,Identifier> layers=new HashMap<>();
    private static volatile boolean dirty=true;
    private static int applied=-1,appliedSlash=-1;
    static void init(){
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener(){
                    public Identifier getFabricId(){return Identifier.of("haki","palette");}
                    public void reload(ResourceManager resources){dirty=true;}
                });
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(dirty || applied!=lightning || appliedSlash!=slash){
                dirty=false;
                rebuild(mc);
            }
        });
    }
    static Identifier texture(Identifier id){return layers.getOrDefault(id,id);}
    static int slash(int original){
        return slash<0?original:0xff000000|slash;
    }
    static int accent(int original){
        if(lightning<0) return original;
        return 0xff000000|scale(lightning,Math.min(1,((original>>>16)&255)/190f));
    }
    private static int scale(int rgb,float k){
        return Math.round((rgb>>16&255)*k)<<16 | Math.round((rgb>>8&255)*k)<<8 | Math.round((rgb&255)*k);
    }
    private static void rebuild(MinecraftClient mc){
        var textures=mc.getTextureManager();
        for(var id:layers.values()) textures.destroyTexture(id);
        layers.clear();
        applied=lightning;
        appliedSlash=slash;
        if(applied<0 && appliedSlash<0) return;
        for(String name:List.of("lightning_0","lightning_1","lightning_2","lightning_3",
                "grip","wake","burst","fork","fault","tension","awakening",
                "punch","guard","temper","shed","fault_crit","sweep","chop",
                "arm_arc","slim_arc","blade_arc")){
            int tint=(name.equals("chop") || name.equals("sweep")) ? appliedSlash : applied;
            if(tint<0)continue;
            Identifier source=Dominion.texture(name);
            Identifier output=Identifier.of("haki","palette/"+name);
            try(var stream=mc.getResourceManager().open(source)){
                NativeImage image=NativeImage.read(stream);
                try{
                    int ref=switch(name){
                        case "grip","wake","fault" -> 145;
                        case "fork","burst" -> 235;
                        case "chop","sweep","guard","punch","temper","shed","fault_crit",
                                "arm_arc","slim_arc","blade_arc" -> 198;
                        default -> 178;
                    };
                    for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++){
                        // NativeImage in 1.21.1 uses ABGR. Preserve cutout coverage,
                        // dark cores and neutral flecks, including translucent edges.
                        int abgr=image.getColor(x,y);
                        int r=abgr&255,g=abgr>>8&255,b=abgr>>16&255;
                        if((abgr>>>24)==0 || r<42 || r<2*Math.max(g,b)) continue;
                        int rgb=scale(tint,Math.min(1,r/(float)ref));
                        image.setColor(x,y,(abgr&0xff000000)|(rgb&255)<<16|(rgb&0xff00)|(rgb>>>16));
                    }
                    textures.registerTexture(output,new NativeImageBackedTexture(image));
                    layers.put(source,output);
                }catch(RuntimeException ex){image.close();throw ex;}
            }catch(IOException | RuntimeException ex){
                LoggerFactory.getLogger("Haki").warn("Using original Haki sprite {}",name,ex);
            }
        }
    }
}
