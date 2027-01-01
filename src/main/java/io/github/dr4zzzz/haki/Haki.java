package io.github.dr4zzzz.haki;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.*;
import java.util.*;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class Haki implements ModInitializer {
    static final int MAX = 100;
    static final ComponentType<Integer> CHARGE = ComponentType.<Integer>builder()
            .codec(Codec.intRange(0, MAX)).packetCodec(PacketCodecs.VAR_INT).build();
    public static final Item KNOT = new KnotItem();

    public static final Item TEST_KNOT = new KnotItem();

    record Pulse(int before, int after, double x, double y, double z) implements CustomPayload {
        static final Id<Pulse> ID = new Id<>(Identifier.of("haki", "pulse"));
        static final PacketCodec<RegistryByteBuf, Pulse> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Pulse::before, PacketCodecs.VAR_INT, Pulse::after,
                PacketCodecs.DOUBLE, Pulse::x, PacketCodecs.DOUBLE, Pulse::y,
                PacketCodecs.DOUBLE, Pulse::z, Pulse::new);
        public Id<Pulse> getId() { return ID; }
    }

    static int charge(ItemStack stack) {
        return stack.isOf(TEST_KNOT) ? MAX : stack.getOrDefault(CHARGE, 0);
    }

    static void setCharge(ItemStack stack, int amount) {
        stack.set(CHARGE, amount);
        stack.set(DataComponentTypes.CUSTOM_MODEL_DATA,
                new CustomModelDataComponent(amount == MAX ? 3 : amount >= 50 ? 2 : amount > 0 ? 1 : 0));
    }

    static void notifyPlayer(ServerPlayerEntity player, Entity source, int before, int after) {
        if (ServerPlayNetworking.canSend(player, Pulse.ID)) {
            ServerPlayNetworking.send(player, new Pulse(before, after, source.getX(),
                    source.getBodyY(0.5), source.getZ()));
        }
    }

    @Override
    public void onInitialize() {
        Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of("haki", "willpower"), CHARGE);
        Registry.register(Registries.ITEM, Identifier.of("haki", "knot"), KNOT);
        Registry.register(Registries.ITEM, Identifier.of("haki", "test_knot"), TEST_KNOT);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS)
                .register(entries -> entries.add(KNOT));
        for (int i = 1; i <= 4; i++) {
            Item tester = Registry.register(Registries.ITEM, Identifier.of("haki", "tester" + i), new KnotTester());
            ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> entries.add(tester));
        }
        Armament.init();
        Conqueror.init();
        Skyfall.init();
        Willpower.init();
        Foes.init();
        Trial.init();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> intake.clear());
        KnotPull.init();
        PayloadTypeRegistry.playS2C().register(Pulse.ID, Pulse.CODEC);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim,source,amount) -> {
            if (victim instanceof MobEntity && source.getAttacker() instanceof ServerPlayerEntity
                    && !excluded(source)) {
                baseline.put(victim,victim.getHealth());
            } else baseline.remove(victim);
            return true;
        });
        // Lethal hits have their own callback. Consume the snapshot exactly once.
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim,source,base,taken,blocked) ->
                collect(victim,source));
        ServerLivingEntityEvents.AFTER_DEATH.register(Haki::collect);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> baseline.clear());
    }

    private static final Map<LivingEntity,Float> baseline=new IdentityHashMap<>();
    private static final Map<UUID,Balance.Intake> intake=new HashMap<>();

    // Haki's own ranged attacks and Harming potions never charge it.
    private static boolean excluded(DamageSource source) {
        return source.isOf(DamageTypes.INDIRECT_MAGIC) || source.isOf(Skyfall.DAMAGE);
    }

    private static void collect(LivingEntity victim, DamageSource source) {
        Float health=baseline.remove(victim);
        if (health==null || excluded(source)
                || !(source.getAttacker() instanceof ServerPlayerEntity player)) return;
        double dealt=(health-Math.max(0,victim.getHealth()))*Foes.weight(victim);
        if (!(dealt>0)) return;
        int tick=player.getServer().getTicks();
        var in=intake.computeIfAbsent(player.getUuid(),k -> new Balance.Intake());
        if (!Willpower.unlocked(player)) {
            ItemStack target=ItemStack.EMPTY;
            var inventory=player.getInventory();
            for (int i=0;i<inventory.size();i++) {
                ItemStack stack=inventory.getStack(i);
                if (stack.isOf(KNOT) && charge(stack)<MAX &&
                        (target.isEmpty() || charge(stack)>charge(target))) target=stack;
            }
            if (target.isEmpty()) return;
            int before=charge(target), gain=in.points(dealt,tick);
            if (gain==0) return;
            int after=Math.min(MAX,before+gain);
            setCharge(target,after);
            inventory.markDirty();
            notifyPlayer(player,victim,before,after);
            return;
        }
        int reserve=Willpower.arm(player), before=Willpower.get(player);
        int seconds=!Armament.active(player) && reserve<Willpower.CAP ? in.armament(dealt,tick) : 0;
        int points=Willpower.king(player) && before<MAX ? in.points(dealt,tick) : 0;
        if (seconds>0) Willpower.setArm(player,reserve+seconds);
        int after=Math.min(MAX,before+points);
        if (points>0) Willpower.set(player,after);
        if (seconds>0 || points>0) Willpower.sync(player,false);
        if (after>before) notifyPlayer(player,victim,before,after);
    }
}
