package at.haha007.edenclient.mixin;

import at.haha007.edenclient.network.EdenStoragePayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

@Mixin(ClientboundCustomPayloadPacket.class)
public class ClientboundCustomPayloadPacketMixin {
    @ModifyArg(
            method = "<clinit>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;",
                    ordinal = 0
            ),
            index = 1
    )
    private static List<CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?>> edenclient$addPayloadType(
            List<CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?>> types) {
        types.add(new CustomPacketPayload.TypeAndCodec<>(EdenStoragePayload.TYPE, EdenStoragePayload.CODEC.cast()));
        return types;
    }
}
