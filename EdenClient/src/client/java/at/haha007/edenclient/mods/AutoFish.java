package at.haha007.edenclient.mods;

import at.haha007.edenclient.annotations.Mod;
import at.haha007.edenclient.callbacks.PlayerTickCallback;
import at.haha007.edenclient.mixin.FishingHookMixin;
import at.haha007.edenclient.utils.PlayerUtils;
import at.haha007.edenclient.utils.config.ConfigSubscriber;
import at.haha007.edenclient.utils.config.PerWorldConfig;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import at.haha007.edenclient.command.argument.ClientAngleArgument;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;

import static at.haha007.edenclient.command.CommandManager.*;

@Mod
public class AutoFish {
    @ConfigSubscriber("0")
    private float turn;
    private boolean enabled;

    public AutoFish() {
        registerCommand();
        PerWorldConfig.get().register(this, "autoFish");
        PlayerTickCallback.EVENT.register(this::tick, getClass());
    }

    private void registerCommand() {
        LiteralArgumentBuilder<ClientSuggestionProvider> node = literal("eautofish");
        node.then(literal("toggle").executes(_ -> {
            enabled = !enabled;
            PlayerUtils.sendModMessage((enabled ? "AutoFish enabled" : "AutoFish disabled"));
            return 1;
        }));
        node.then(literal("turn").executes(_ -> {
                    PlayerUtils.sendModMessage("Turning %.2f after fish".formatted(turn));
                    return 1;
                }).then(argument("turn", ClientAngleArgument.angle()).executes(c -> {
                    turn = ClientAngleArgument.getAngle(c, "turn");
                    PlayerUtils.sendModMessage("Turn after fish changed to " + turn);
                    return 1;
                }))
        );
        register(node, "AutoFish .");
    }

    private void tick(LocalPlayer player) {
        if(!enabled) return;
        if(PlayerUtils.shouldPlayLegit()) return;
        for (InteractionHand hand : InteractionHand.values()) {
            if(checkForHand(player, hand)) return;
        }
    }

    private boolean checkForHand(LocalPlayer player, InteractionHand hand) {
        if (!(player.getItemInHand(hand).getItem() instanceof FishingRodItem)) return false;
        FishingHook fishing = player.fishing;
        if(fishing == null) return false;
        if(fishing.getHookedIn() != null || ((FishingHookMixin) fishing).edenclient$isFishBiting()) {
            useRod(player, hand);
            return true;
        }
        return false;
    }

    private void useRod(LocalPlayer player,  InteractionHand hand) {
        MultiPlayerGameMode interactionManager = Minecraft.getInstance().gameMode;
        if(interactionManager == null) return;
        interactionManager.useItem(player, hand);
        interactionManager.useItem(player, hand);
        player.setYRot(player.getYRot() + turn);
    }
}
