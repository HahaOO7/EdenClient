package at.haha007.edenclient.command.argument;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public interface ClientCoordinates {
    Vec3 getPosition();

    Vec2 getRotation();

    default BlockPos getBlockPos() {
        return BlockPos.containing(getPosition());
    }

    boolean isXRelative();

    boolean isYRelative();

    boolean isZRelative();
}
