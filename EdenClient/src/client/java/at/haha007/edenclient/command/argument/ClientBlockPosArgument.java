package at.haha007.edenclient.command.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.LocalCoordinates;
import net.minecraft.commands.arguments.coordinates.WorldCoordinates;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ClientBlockPosArgument implements ArgumentType<ClientCoordinates> {
    private static final Collection<String> EXAMPLES = List.of("0 0 0", "~ ~ ~", "^ ^ ^", "^1 ^ ^-5", "~0.5 ~1 ~-5");

    public static ClientBlockPosArgument blockPos() {
        return new ClientBlockPosArgument();
    }

    public static BlockPos getBlockPos(CommandContext<ClientSuggestionProvider> context, String name) {
        return context.getArgument(name, ClientCoordinates.class).getBlockPos();
    }

    @Override
    public ClientCoordinates parse(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '^') {
            return new LocalCoordinatesAdapter(LocalCoordinates.parse(reader));
        }
        return new WorldCoordinatesAdapter(WorldCoordinates.parseInt(reader));
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        if (!(context.getSource() instanceof SharedSuggestionProvider provider)) {
            return Suggestions.empty();
        }

        String remaining = builder.getRemaining();
        Collection<SharedSuggestionProvider.TextCoordinates> coordinates =
                !remaining.isEmpty() && remaining.charAt(0) == '^'
                        ? Collections.singleton(SharedSuggestionProvider.TextCoordinates.DEFAULT_LOCAL)
                        : provider.getRelevantCoordinates();

        return SharedSuggestionProvider.suggestCoordinates(remaining, coordinates, builder, Commands.createValidator(this::parse));
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    private static Vec3 playerPosition() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? Vec3.ZERO : player.position();
    }

    private static Vec2 playerRotation() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? Vec2.ZERO : player.getRotationVector();
    }

    private record WorldCoordinatesAdapter(WorldCoordinates coordinates) implements ClientCoordinates {
        @Override
        public Vec3 getPosition() {
            Vec3 base = playerPosition();
            return new Vec3(
                    coordinates.x().get(base.x),
                    coordinates.y().get(base.y),
                    coordinates.z().get(base.z)
            );
        }

        @Override
        public Vec2 getRotation() {
            Vec2 base = playerRotation();
            return new Vec2(
                    (float) coordinates.x().get(base.x),
                    (float) coordinates.y().get(base.y)
            );
        }

        @Override
        public boolean isXRelative() {
            return coordinates.isXRelative();
        }

        @Override
        public boolean isYRelative() {
            return coordinates.isYRelative();
        }

        @Override
        public boolean isZRelative() {
            return coordinates.isZRelative();
        }
    }

    private record LocalCoordinatesAdapter(LocalCoordinates coordinates) implements ClientCoordinates {
        @Override
        public Vec3 getPosition() {
            return coordinates.apply(playerPosition(), playerRotation());
        }

        @Override
        public Vec2 getRotation() {
            return Vec2.ZERO;
        }

        @Override
        public boolean isXRelative() {
            return true;
        }

        @Override
        public boolean isYRelative() {
            return true;
        }

        @Override
        public boolean isZRelative() {
            return true;
        }
    }
}
