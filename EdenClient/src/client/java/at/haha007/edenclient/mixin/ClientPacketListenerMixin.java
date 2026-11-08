package at.haha007.edenclient.mixin;

import at.haha007.edenclient.EdenClient;
import at.haha007.edenclient.callbacks.*;
import at.haha007.edenclient.command.CommandManager;
import at.haha007.edenclient.mods.EdenStorageMod;
import at.haha007.edenclient.network.EdenStoragePayload;
import at.haha007.edenclient.utils.ContainerInfo;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Objects;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Shadow
    @Nullable
    private ClientLevel level;

    @Shadow
    private CommandDispatcher<SharedSuggestionProvider> commands;

    @Shadow
    public abstract void sendUnattendedCommand(String command, @Nullable Screen screenAfterCommand);

    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void onLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        boolean connect = level != null;
        if (connect && !EdenClient.connected) {
            EdenClient.onJoin();
            JoinWorldCallback.EVENT.invoker().join();
            EdenClient.connected = true;
        } else if (!connect && EdenClient.connected) {
            LeaveWorldCallback.EVENT.invoker().leave();
            EdenClient.onQuit();
            EdenClient.connected = false;
        }
    }

    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void onSendCommand(String command, CallbackInfo ci) {
        if (!CommandManager.isClientSideCommand(command.split(" ")[0])) return;
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        ClientSuggestionProvider suggestionsProvider = connection.getSuggestionsProvider();
        CommandManager.execute(command, suggestionsProvider);
        ci.cancel();
    }

    @Inject(method = "sendUnattendedCommand", at = @At("HEAD"), cancellable = true)
    private void sendUnattendedCommand(String command, Screen screenAfterCommand, CallbackInfo ci) {
        if (!CommandManager.isClientSideCommand(command.split(" ")[0])) return;
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        ClientSuggestionProvider suggestionsProvider = connection.getSuggestionsProvider();
        CommandManager.execute(command, suggestionsProvider);
        ci.cancel();
    }

    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
    private void onSendChat(String content, CallbackInfo ci) {
        if (!content.startsWith("/")) return;
        ci.cancel();
        sendUnattendedCommand(content.substring(1), null);
    }

    @Inject(method = "handleCommandSuggestions", at = @At("HEAD"))
    private void onSuggestCommands(ClientboundCommandSuggestionsPacket packet, CallbackInfo ci) {
        Suggestions sug = packet.toSuggestions();
        int id = packet.id();
        CommandSuggestionCallback.EVENT.invoker().suggest(sug, id);
    }

    @Inject(method = "handleCommands", at = @At("RETURN"))
    private void onCommandTree(ClientboundCommandsPacket packet, CallbackInfo info) {
        ecAddCommands();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void onConstruct(Minecraft minecraft, Connection connection, CommonListenerCookie cookie, CallbackInfo ci) {
        ecAddCommands();
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void onInventoryContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        //get items, remove player items
        List<ItemStack> items = packet.items();
        if (items.size() < 36) return;
        items = items.subList(0, items.size() - 36);
        int id = packet.containerId();
        ContainerInfo containerInfo = ContainerInfo.update(id, items);
        if (!containerInfo.isComplete()) return;
        InventoryOpenCallback.EVENT.invoker().open(containerInfo);
        ContainerInfo.remove(id);
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void onUpdateLevelChunk(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        LevelChunk chunk = Objects.requireNonNull(this.level).getChunkSource().getChunkNow(packet.x(), packet.z());
        UpdateLevelChunkCallback.EVENT.invoker().updateLevelChunk(chunk);
    }

    @Inject(method = "handleBlockDestruction", at = @At("RETURN"))
    private void onBlockDestruction(ClientboundBlockDestructionPacket packet, CallbackInfo ci) {
        BlockPos pos = packet.getPos();
        LevelChunk chunk = Objects.requireNonNull(this.level).getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        UpdateLevelChunkCallback.EVENT.invoker().updateLevelChunk(chunk);
    }

    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void onInventoryOpen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        MenuType<?> type = packet.getType();
        int id = packet.getContainerId();
        Component title = packet.getTitle();

        ContainerInfo containerInfo = ContainerInfo.update(id, type, title);
        if (containerInfo.isComplete()) {
            InventoryOpenCallback.EVENT.invoker().open(containerInfo);
            ContainerInfo.remove(id);
        }

        // Check if any listener wants to cancel the container opening
        if (ContainerOpenCallback.EVENT.invoker().onContainerOpen(type, id, title)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleSystemChat", at = @At("HEAD"), cancellable = true)
    void onGameMessage(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (packet.overlay()) {
            PacketUtils.ensureRunningOnSameThread(packet, (ClientGamePacketListener) this, Minecraft.getInstance().packetProcessor());
            Minecraft.getInstance().gui.chatListener().handleOverlay(packet.content());
        } else {
            ci.cancel();
            EdenClient.chatMessagesToHandle.add(packet.content());
        }
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void onCustomPayload(CustomPacketPayload payload, CallbackInfo ci) {
        if (payload instanceof EdenStoragePayload storagePayload) {
            EdenStorageMod.handlePayload(storagePayload);
            ci.cancel();
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private void ecAddCommands() {
        CommandManager.register((CommandDispatcher<ClientSuggestionProvider>) (Object) commands);
    }
}