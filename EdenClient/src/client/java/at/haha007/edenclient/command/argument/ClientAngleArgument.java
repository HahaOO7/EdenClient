package at.haha007.edenclient.command.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.coordinates.WorldCoordinate;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Collection;
import java.util.List;

public class ClientAngleArgument implements ArgumentType<ClientAngleArgument.Angle> {
    private static final Collection<String> EXAMPLES = List.of("0", "~", "~-5");
    public static final SimpleCommandExceptionType INCOMPLETE_ANGLE_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.angle.incomplete"));
    public static final SimpleCommandExceptionType INVALID_ANGLE_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.angle.invalid"));

    public static ClientAngleArgument angle() {
        return new ClientAngleArgument();
    }

    public static float getAngle(CommandContext<ClientSuggestionProvider> context, String name) {
        return context.getArgument(name, Angle.class).getAngle();
    }

    @Override
    public Angle parse(StringReader reader) throws CommandSyntaxException {
        if (!reader.canRead()) {
            throw INCOMPLETE_ANGLE_EXCEPTION.createWithContext(reader);
        }
        boolean relative = WorldCoordinate.isRelative(reader);
        float angle = reader.canRead() && reader.peek() != ' ' ? reader.readFloat() : 0.0F;
        if (Float.isNaN(angle) || Float.isInfinite(angle)) {
            throw INVALID_ANGLE_EXCEPTION.createWithContext(reader);
        }
        return new Angle(angle, relative);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    public static final class Angle {
        private final float angle;
        private final boolean relative;

        Angle(float angle, boolean relative) {
            this.angle = angle;
            this.relative = relative;
        }

        public float getAngle() {
            LocalPlayer player = Minecraft.getInstance().player;
            float base = player == null ? 0.0F : player.getRotationVector().y;
            return Mth.wrapDegrees(relative ? angle + base : angle);
        }
    }
}
