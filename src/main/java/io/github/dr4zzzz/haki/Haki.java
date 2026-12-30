package io.github.dr4zzzz.haki;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.HostileEntity;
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
        Armament.init();
        Conqueror.init();
        Willpower.init();
        PayloadTypeRegistry.playS2C().register(Pulse.ID, Pulse.CODEC);
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, attacker, victim) -> {
            if (!(attacker instanceof ServerPlayerEntity player) || !(victim instanceof MobEntity)) return;
            if (Willpower.unlocked(player)) {
                int before=Willpower.get(player);
                int after=Math.min(MAX,before+(victim instanceof HostileEntity ? 10 : 5));
                if (after>before) {
                    Willpower.set(player,after);
                    Willpower.sync(player,false);
                    notifyPlayer(player,victim,before,after);
                }
                return;
            }
            var inventory = player.getInventory();
            // Finish the fullest knot first, breaking ties in inventory order.
            ItemStack target = ItemStack.EMPTY;
            for (int i = 0; i < inventory.size(); i++) {
                ItemStack stack = inventory.getStack(i);
                if (stack.isOf(KNOT) && charge(stack) < MAX &&
                        (target.isEmpty() || charge(stack) > charge(target))) target = stack;
            }
            if (target.isEmpty()) return;
            int before = charge(target);
            int after = Math.min(MAX, before + (victim instanceof HostileEntity ? 10 : 5));
            setCharge(target, after);
            inventory.markDirty();
            notifyPlayer(player, victim, before, after);
        });
    }
}
