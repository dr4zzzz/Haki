package io.github.dr4zzzz.haki;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;

final class KnotPull {
    static final int CLOSE=24, START=0, FINISH=1, CANCEL=2;
    record Cue(int actor,int event) implements CustomPayload {
        static final Id<Cue> ID=new Id<>(Identifier.of("haki","knot_pull"));
        public Id<Cue> getId(){return ID;}
    }
    private record Pending(Hand hand, ItemStack stack, int until){}
    private static final Map<ServerPlayerEntity,Pending> pulls=new IdentityHashMap<>();

    static void init(){
        PayloadTypeRegistry.playS2C().register(Cue.ID,PacketCodec.tuple(
                PacketCodecs.VAR_INT,Cue::actor,PacketCodecs.VAR_INT,Cue::event,Cue::new));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->pulls.remove(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            var it=pulls.entrySet().iterator();
            while(it.hasNext()){
                var entry=it.next();
                var p=entry.getKey();
                var pull=entry.getValue();
                var stack=pull.stack();
                boolean preview=stack.isOf(Haki.TEST_KNOT);
                if(!p.isAlive() || p.isRemoved() || p.isSpectator() || p.getStackInHand(pull.hand())!=stack
                        || stack.isEmpty() || Haki.charge(stack)<Haki.MAX || (!preview && Willpower.unlocked(p))){
                    it.remove();
                    send(p,CANCEL);
                    continue;
                }
                if(server.getTicks()<pull.until())continue;
                it.remove();
                if(!preview){
                    Willpower.set(p,Haki.MAX);
                    Willpower.setArm(p,Willpower.CAP);
                    stack.decrement(1);
                    p.getInventory().markDirty();
                }
                Willpower.sync(p,false);
                send(p,FINISH);
            }
        });
    }
    static boolean begin(ServerPlayerEntity p,Hand hand,ItemStack stack){
        if(pulls.containsKey(p) || Skyfall.busy(p) || p.getItemCooldownManager().isCoolingDown(stack.getItem()))return false;
        pulls.put(p,new Pending(hand,stack,p.getServer().getTicks()+CLOSE));
        if(stack.isOf(Haki.TEST_KNOT))p.getItemCooldownManager().set(stack.getItem(),CLOSE+12);
        send(p,START);
        return true;
    }
    private static void send(ServerPlayerEntity p,int event){
        Cue cue=new Cue(p.getId(),event);
        if(ServerPlayNetworking.canSend(p,Cue.ID))ServerPlayNetworking.send(p,cue);
        for(var viewer:PlayerLookup.tracking(p))
            if(viewer!=p && ServerPlayNetworking.canSend(viewer,Cue.ID))ServerPlayNetworking.send(viewer,cue);
    }
}
