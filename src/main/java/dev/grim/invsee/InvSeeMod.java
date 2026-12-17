package dev.grim.invsee;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.util.Optional;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class InvSeeMod implements ModInitializer {
    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
            dispatcher.register(literal("invsee")
                .requires(source -> source.hasPermission(2))
                .then(argument("player", StringArgumentType.word())
                    .executes(context -> open(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "player"), false))));

            dispatcher.register(literal("ecsee")
                .requires(source -> source.hasPermission(2))
                .then(argument("player", StringArgumentType.word())
                    .executes(context -> open(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "player"), true))));
        });
    }

    private static int open(ServerPlayer viewer, String playerName, boolean enderChest) {
        MinecraftServer server = viewer.getServer();
        if (server == null) return 0;

        ServerPlayer onlineTarget = server.getPlayerList().getPlayerByName(playerName);
        if (onlineTarget != null) {
            Container source = enderChest ? onlineTarget.getEnderChestInventory() : onlineTarget.getInventory();
            int size = enderChest ? 27 : 54;
            SimpleContainer view = new SimpleContainer(size);
            int copyCount = Math.min(source.getContainerSize(), enderChest ? 27 : 41);
            for (int i = 0; i < copyCount; i++) view.setItem(i, source.getItem(i).copy());

            Runnable save = () -> {
                for (int i = 0; i < copyCount; i++) source.setItem(i, view.getItem(i).copy());
                source.setChanged();
            };
            openMenu(viewer, view, playerName, enderChest, save);
            return 1;
        }

        Optional<NameAndId> resolved = server.services().nameToIdCache().get(playerName);
        if (resolved.isEmpty()) {
            viewer.sendSystemMessage(Component.literal("Player not found in the server name cache: " + playerName));
            return 0;
        }

        NameAndId identity = resolved.get();
        Optional<CompoundTag> playerData = server.getPlayerList().loadPlayerData(identity);
        if (playerData.isEmpty()) {
            viewer.sendSystemMessage(Component.literal("No saved player data found for " + playerName + "."));
            return 0;
        }

        CompoundTag root = playerData.get();
        String listName = enderChest ? "EnderItems" : "Inventory";
        ListTag stored = root.getList(listName);
        int size = enderChest ? 27 : 54;
        SimpleContainer view = new SimpleContainer(size);
        for (int i = 0; i < stored.size(); i++) {
            CompoundTag stackTag = stored.getCompound(i);
            int nbtSlot = stackTag.getByte("Slot");
            int menuSlot = enderChest ? nbtSlot : playerSlotToMenuSlot(nbtSlot);
            if (menuSlot >= 0 && menuSlot < (enderChest ? 27 : 41)) {
                ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stackTag)
                    .result().ifPresent(stack -> view.setItem(menuSlot, stack));
            }
        }

        Path playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR)
            .resolve(identity.id().toString() + ".dat");
        Runnable save = () -> {
            // If the target joined while the admin menu was open, update the live inventory
            // instead of writing an offline file that the server could later overwrite.
            ServerPlayer joinedTarget = server.getPlayerList().getPlayer(identity.id());
            if (joinedTarget != null) {
                Container live = enderChest ? joinedTarget.getEnderChestInventory() : joinedTarget.getInventory();
                int limit = enderChest ? 27 : 41;
                for (int slot = 0; slot < limit; slot++) live.setItem(slot, view.getItem(slot).copy());
                live.setChanged();
                viewer.sendSystemMessage(Component.literal("Saved edits to " + playerName + "'s live data."));
                return;
            }

            ListTag replacement = new ListTag();
            int limit = enderChest ? 27 : 41;
            for (int slot = 0; slot < limit; slot++) {
                ItemStack stack = view.getItem(slot);
                if (stack.isEmpty()) continue;
                int nbtSlot = enderChest ? slot : menuSlotToPlayerSlot(slot);
                CompoundTag encoded = ItemStack.CODEC.encodeStart(
                    server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack)
                    .result().map(tag -> (CompoundTag) tag).orElseGet(CompoundTag::new);
                encoded.putByte("Slot", (byte) nbtSlot);
                replacement.add(encoded);
            }
            root.put(listName, replacement);
            Path tempFile = playerFile.resolveSibling(playerFile.getFileName() + ".invsee.tmp");
            try {
                NbtIo.writeCompressed(root, tempFile);
                try {
                    Files.move(tempFile, playerFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException atomicMoveUnavailable) {
                    Files.move(tempFile, playerFile, StandardCopyOption.REPLACE_EXISTING);
                }
                viewer.sendSystemMessage(Component.literal("Saved edits to offline player " + playerName + "."));
            } catch (IOException exception) {
                try { Files.deleteIfExists(tempFile); } catch (IOException ignored) { }
                viewer.sendSystemMessage(Component.literal("Could not save offline player data: " + exception.getMessage()));
            }
        };

        openMenu(viewer, view, playerName, enderChest, save);
        return 1;
    }

    private static int playerSlotToMenuSlot(int nbtSlot) {
        if (nbtSlot >= 0 && nbtSlot <= 35) return nbtSlot;
        if (nbtSlot >= 100 && nbtSlot <= 103) return 36 + (nbtSlot - 100);
        if (nbtSlot == -106) return 40;
        return -1;
    }

    private static int menuSlotToPlayerSlot(int menuSlot) {
        if (menuSlot <= 35) return menuSlot;
        if (menuSlot <= 39) return 100 + (menuSlot - 36);
        return -106;
    }

    private static void openMenu(ServerPlayer viewer, SimpleContainer container, String target,
                                 boolean enderChest, Runnable save) {
        Component title = Component.literal((enderChest ? "Ender Chest: " : "Inventory: ") + target);
        viewer.openMenu(new SimpleMenuProvider(
            (syncId, playerInventory, player) -> new SavingChestMenu(
                enderChest ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6,
                syncId, playerInventory, container, enderChest ? 3 : 6, save),
            title));
    }
}
