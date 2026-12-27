package net.kiko.wireless;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Outline of a small device stuck on a wall, floor or ceiling. a = half width, b = half height (along the surface), d = how far it sticks out. */
final class WirelessShapes {
    private WirelessShapes() {}

    /** facing = the side the device faces (away from the surface it is stuck on). */
    static VoxelShape of(Direction facing, double a, double b, double d) {
        return switch (facing) {
            case UP -> Block.box(8 - a, 0, 8 - b, 8 + a, d, 8 + b);
            case DOWN -> Block.box(8 - a, 16 - d, 8 - b, 8 + a, 16, 8 + b);
            case NORTH -> Block.box(8 - a, 8 - b, 16 - d, 8 + a, 8 + b, 16);
            case SOUTH -> Block.box(8 - a, 8 - b, 0, 8 + a, 8 + b, d);
            case EAST -> Block.box(0, 8 - b, 8 - a, d, 8 + b, 8 + a);
            default -> Block.box(16 - d, 8 - b, 8 - a, 16, 8 + b, 8 + a);
        };
    }
}
