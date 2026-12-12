package at.haha007.edenclient.mixin;

import at.haha007.edenclient.EdenClient;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "submitFeatures", at = @At("RETURN"))
    private void edenclient$collectSubmits(LevelRenderState levelRenderState,
                                           SubmitNodeCollector submitNodeCollector,
                                           boolean renderOutline,
                                           CallbackInfo ci) {
        EdenClient.onCollectSubmits(submitNodeCollector);
    }
}
