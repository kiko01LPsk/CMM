package net.kiko.superglue;

import net.kiko.KikoMod;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The super glue rules. A glued player cannot move, jump, attack or use items and blocks until freed.
 * Permission: kiko01LPsk always; others with /superglue allow (saved with the world), like the Mjolnir "worthy" list.
 */
public final class SuperGlue {

    public static final String OWNER_NAME = "kiko01LPsk";
    private static final String TAG = "kiko_glued";
    /** Where each glued player is held (only for players that are online). */
    private static final Map<UUID, Vec3> HELD = new HashMap<>();

    private SuperGlue() {}

    // permission list

    public static class Saved extends SavedData {
        private static final String NAME = "kiko_superglue";
        final Set<UUID> allowed = new HashSet<>();

        public static Saved get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(Saved::load, Saved::new, NAME);
        }

        static Saved load(CompoundTag tag) {
            Saved s = new Saved();
            for (Tag t : tag.getList("Allowed", Tag.TAG_INT_ARRAY)) s.allowed.add(NbtUtils.loadUUID(t));
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (UUID id : allowed) list.add(NbtUtils.createUUID(id));
            tag.put("Allowed", list);
            return tag;
        }
    }

    public static boolean isOwner(Player player) {
        return OWNER_NAME.equalsIgnoreCase(player.getGameProfile().getName());
    }

    public static boolean mayUse(Player player) {
        if (isOwner(player)) return true;
        return player.getServer() != null && Saved.get(player.getServer()).allowed.contains(player.getUUID());
    }

    // freezing

    public static boolean isGlued(Player player) {
        return player.getPersistentData().getBoolean(TAG);
    }

    /** Freezes or frees; returns true if the player is now stuck. */
    public static boolean toggle(ServerPlayer player) {
        boolean now = !isGlued(player);
        set(player, now);
        return now;
    }

    public static void set(ServerPlayer player, boolean stuck) {
        if (stuck) {
            player.getPersistentData().putBoolean(TAG, true);
            HELD.put(player.getUUID(), player.position());
            hold(player);
        } else {
            player.getPersistentData().remove(TAG);
            HELD.remove(player.getUUID());
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            player.removeEffect(MobEffects.JUMP);
        }
    }

    private static void hold(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 255, false, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 128, false, false, false)); // 128 = cannot jump
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID)
    public static final class Events {

        @SubscribeEvent
        public static void onTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || !isGlued(player)) return;
            Vec3 held = HELD.computeIfAbsent(player.getUUID(), id -> player.position());
            if (player.tickCount % 10 == 0) hold(player);
            if (player.isPassenger()) player.stopRiding();
            // pushed, knocked back or dragged away: put them back
            if (player.position().distanceToSqr(held) > 0.04D) {
                player.teleportTo(held.x, held.y, held.z);
            }
            player.setDeltaMovement(0.0D, Math.min(0.0D, player.getDeltaMovement().y), 0.0D);
        }

        @SubscribeEvent
        public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer p && isGlued(p)) HELD.put(p.getUUID(), p.position());
        }

        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            HELD.remove(event.getEntity().getUUID());
        }

        @SubscribeEvent
        public static void onAttack(AttackEntityEvent event) {
            if (isGlued(event.getEntity())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
            if (isGlued(event.getEntity())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
            if (isGlued(event.getEntity())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onLeftBlock(PlayerInteractEvent.LeftClickBlock event) {
            if (isGlued(event.getEntity())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
            if (isGlued(event.getEntity())) event.setCanceled(true);
        }

        /** /superglue allow|deny|free [player], /superglue list (needs operator rights). */
        @SubscribeEvent
        public static void onCommands(RegisterCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("superglue").requires(s -> s.hasPermission(2))
                    .then(Commands.literal("allow").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        Saved s = Saved.get(c.getSource().getServer());
                        s.allowed.add(p.getUUID());
                        s.setDirty();
                        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + " may use the super glue."), true);
                        return 1;
                    })))
                    .then(Commands.literal("deny").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        Saved s = Saved.get(c.getSource().getServer());
                        s.allowed.remove(p.getUUID());
                        s.setDirty();
                        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + " may no longer use the super glue."), true);
                        return 1;
                    })))
                    .then(Commands.literal("free").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        set(p, false);
                        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + " is free."), true);
                        return 1;
                    })))
                    .then(Commands.literal("list").executes(c -> {
                        Saved s = Saved.get(c.getSource().getServer());
                        c.getSource().sendSuccess(() -> Component.literal("Super glue allowed: " + OWNER_NAME + " + " + s.allowed.size() + " other player(s)."), false);
                        return s.allowed.size();
                    })));
        }
    }
}
