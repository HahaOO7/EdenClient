package at.haha007.edenclient.utils.area;

import at.haha007.edenclient.command.CommandManager;
import at.haha007.edenclient.render.Renderer;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import at.haha007.edenclient.command.argument.ClientBlockPosArgument;
import at.haha007.edenclient.command.argument.ClientCoordinates;
import lombok.Getter;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class CylinderArea implements BlockArea {

    @Getter
    private final BlockPos bottomCenter;
    @Getter
    private final int height;
    private final double radiusSquared;
    @Getter
    private final double radius;

    public CylinderArea(BlockPos bottomCenter, int height, double radius) {
        this.bottomCenter = bottomCenter;
        this.height = height;
        this.radius = radius;
        this.radiusSquared = radius * radius;
    }

    public CylinderArea(int x, int z, int minY, int maxY, double radius) {
        this(new BlockPos(x, minY, z), maxY - minY, radius);
    }

    @Override
    public boolean contains(BlockPos pos) {
        int y = pos.getY();
        if (y < bottomCenter.getY() || y > bottomCenter.getY() + height) {
            return false;
        }

        int dx = pos.getX() - bottomCenter.getX();
        int dz = pos.getZ() - bottomCenter.getZ();
        return dx * dx + dz * dz <= radiusSquared;
    }

    @Override
    public Stream<BlockPos> stream() {
        int delta = (int) Math.ceil(radius) + 2;
        Vec3i min = new Vec3i(bottomCenter.getX() - delta, bottomCenter.getY(), bottomCenter.getZ() - delta);
        Vec3i max = new Vec3i(bottomCenter.getX() + delta, bottomCenter.getY() + height, bottomCenter.getZ() + delta);
        BoundingBox bb = new BoundingBox(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        return streamArea(bb).filter(this::contains);
    }

    @Override
    public Stream<BlockPos> wallStream() {
        int delta = (int) Math.ceil(radius) + 3;
        Vec3i min = new Vec3i(bottomCenter.getX() - delta, bottomCenter.getY(), bottomCenter.getZ() - delta);
        Vec3i max = new Vec3i(bottomCenter.getX() + delta, bottomCenter.getY() + height, bottomCenter.getZ() + delta);
        BoundingBox bb = new BoundingBox(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        return streamArea(bb).filter(this::isWall);
    }

    @Override
    public Stream<BlockPos> floorStream() {
        int y = bottomCenter.getY() - 1;
        int delta = (int) Math.ceil(radius) + 2;
        Vec3i min = new Vec3i(bottomCenter.getX() - delta, y, bottomCenter.getZ() - delta);
        Vec3i max = new Vec3i(bottomCenter.getX() + delta, y, bottomCenter.getZ() + delta);
        BoundingBox bb = new BoundingBox(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        return streamArea(bb).filter(this::isFloor);
    }

    @Override
    public Stream<BlockPos> ceilingStream() {
        int y = bottomCenter.getY() + height;
        int delta = (int) Math.ceil(radius) + 2;
        Vec3i min = new Vec3i(bottomCenter.getX() - delta, y, bottomCenter.getZ() - delta);
        Vec3i max = new Vec3i(bottomCenter.getX() + delta, y, bottomCenter.getZ() + delta);
        BoundingBox bb = new BoundingBox(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        return streamArea(bb).filter(this::isCeiling);
    }

    @Override
    public BlockPos center() {
        return bottomCenter.offset(0, height / 2, 0);
    }

    @Override
    public Renderer renderer() {
        return new CylinderAreaRenderer(Vec3.atBottomCenterOf(bottomCenter),
                height,
                radius + .5,
                (int) Math.clamp(radius * 3, 8, 20),
                height + 1);
    }

    private Stream<BlockPos> streamArea(BoundingBox box) {
        Vec3i min = new Vec3i(box.minX(), box.minY(), box.minZ());
        Vec3i max = new Vec3i(box.maxX(), box.maxY(), box.maxZ());
        Vec3i size = max.subtract(min).offset(1, 1, 1);

        Stream<BlockPos> stream = Stream.generate(new Supplier<>() {
            private long i = 0;

            public BlockPos get() {
                int x = (int) (i % size.getX());
                int y = (int) ((i / size.getX()) % size.getY());
                int z = (int) ((i / size.getX() / size.getY()) % size.getZ());
                if (z > size.getZ())
                    return null;
                BlockPos pos = new BlockPos(x, y, z).offset(min);
                i++;
                return pos;
            }
        });
        return stream.limit((long) box.getXSpan() * box.getYSpan() * box.getZSpan()).filter(Objects::nonNull);
    }

    private static CylinderArea fromCommand(CommandContext<ClientSuggestionProvider> context, String keyCenter, String keyRadius, String keyHeight) {
        double radius = DoubleArgumentType.getDouble(context, keyRadius);
        BlockPos center = ClientBlockPosArgument.getBlockPos(context, keyCenter);
        int height = IntegerArgumentType.getInteger(context, keyHeight);
        return new CylinderArea(center, height, radius);
    }

    public static RequiredArgumentBuilder<ClientSuggestionProvider, ClientCoordinates> command(
            String keyCenter,
            String keyRadius,
            String keyHeight,
            BiConsumer<CommandContext<ClientSuggestionProvider>, CylinderArea> executor) {
        RequiredArgumentBuilder<ClientSuggestionProvider, ClientCoordinates> center = CommandManager.argument(keyCenter, ClientBlockPosArgument.blockPos());
        RequiredArgumentBuilder<ClientSuggestionProvider, Double> radius = CommandManager.argument(keyRadius, DoubleArgumentType.doubleArg(1));
        RequiredArgumentBuilder<ClientSuggestionProvider, Integer> height = CommandManager.argument(keyHeight, IntegerArgumentType.integer(1));

        height.executes(c -> {
            CylinderArea area = fromCommand(c, keyCenter, keyRadius, keyHeight);
            executor.accept(c, area);
            return 1;
        });
        radius.then(height);
        center.then(radius);
        return center;
    }

    @Override
    public String toString() {
        return "CylinderArea{" +
                "bottomCenter=" + bottomCenter +
                ", height=" + height +
                ", radius=" + radius +
                '}';
    }
}
