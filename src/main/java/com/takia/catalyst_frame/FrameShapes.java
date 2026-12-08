package com.takia.catalyst_frame;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 四个方块碰撞箱与轮廓箱的统一定义。
 * 尺寸取自各模型 "outside" 模型块边界的总和，坐标系为方块内部 0~1 相对坐标。
 */
public final class FrameShapes {
    private static final double EDGE = 1.0 / 16.0;
    private static final double THICKNESS = 2.0 / 16.0;

    /** 触媒框架：outside 为 [0,0,0]~[16,16,16]，即整个方块。 */
    public static final VoxelShape FRAME = Shapes.block();

    /** 小型触媒框架：outside 为 [1,1,1]~[15,15,15]。 */
    public static final VoxelShape SMALL_FRAME = Shapes.create(new AABB(EDGE, EDGE, EDGE, 1.0 - EDGE, 1.0 - EDGE, 1.0 - EDGE));

    /** 触媒框架板：outside 为 [0,0,0]~[16,16,2]，模型默认即南向（正面朝南、板体贴在方块北侧），随 FACING 旋转。 */
    public static final Map<Direction, VoxelShape> PANEL;

    /** 触媒框架管：outside 为管壁四块，模型默认沿 Y 轴，随 AXIS 旋转。 */
    public static final Map<Direction.Axis, VoxelShape> DUCT;

    static {
        AABB panel = new AABB(0.0, 0.0, 0.0, 1.0, 1.0, THICKNESS);
        EnumMap<Direction, VoxelShape> panelShapes = new EnumMap<>(Direction.class);
        panelShapes.put(Direction.SOUTH, Shapes.create(panel));
        panelShapes.put(Direction.WEST, Shapes.create(rotateY(panel, 1)));
        panelShapes.put(Direction.NORTH, Shapes.create(rotateY(panel, 2)));
        panelShapes.put(Direction.EAST, Shapes.create(rotateY(panel, 3)));
        panelShapes.put(Direction.UP, Shapes.create(rotateX(panel, 3)));
        panelShapes.put(Direction.DOWN, Shapes.create(rotateX(panel, 1)));
        PANEL = Map.copyOf(panelShapes);

        List<AABB> duct = List.of(
                new AABB(0.0, 0.0, 0.0, 1.0, 1.0, THICKNESS),
                new AABB(0.0, 0.0, THICKNESS, THICKNESS, 1.0, 1.0 - THICKNESS),
                new AABB(1.0 - THICKNESS, 0.0, THICKNESS, 1.0, 1.0, 1.0 - THICKNESS),
                new AABB(0.0, 0.0, 1.0 - THICKNESS, 1.0, 1.0, 1.0));
        EnumMap<Direction.Axis, VoxelShape> ductShapes = new EnumMap<>(Direction.Axis.class);
        ductShapes.put(Direction.Axis.Y, union(duct));
        ductShapes.put(Direction.Axis.Z, union(rotateAll(duct, box -> rotateX(box, 3))));
        ductShapes.put(Direction.Axis.X, union(rotateAll(duct, box -> rotateY(rotateX(box, 3), 1))));
        DUCT = Map.copyOf(ductShapes);
    }

    private FrameShapes() {
    }

    private static VoxelShape union(List<AABB> boxes) {
        VoxelShape shape = Shapes.empty();
        for (AABB box : boxes) {
            shape = Shapes.or(shape, Shapes.create(box));
        }
        return shape;
    }

    private static List<AABB> rotateAll(List<AABB> boxes, UnaryOperator<AABB> rotation) {
        return boxes.stream().map(rotation).toList();
    }

    /** 绕 Y 轴顺时针旋转若干次 90 度（自上方俯视）。 */
    private static AABB rotateY(AABB box, int turns) {
        return switch (turns & 3) {
            case 1 -> new AABB(1.0 - box.maxZ, box.minY, box.minX, 1.0 - box.minZ, box.maxY, box.maxX);
            case 2 -> new AABB(1.0 - box.maxX, box.minY, 1.0 - box.maxZ, 1.0 - box.minX, box.maxY, 1.0 - box.minZ);
            case 3 -> new AABB(box.minZ, box.minY, 1.0 - box.maxX, box.maxZ, box.maxY, 1.0 - box.minX);
            default -> box;
        };
    }

    /** 绕 X 轴顺时针旋转若干次 90 度（自东侧向西看）。 */
    private static AABB rotateX(AABB box, int turns) {
        return switch (turns & 3) {
            case 1 -> new AABB(box.minX, 1.0 - box.maxZ, box.minY, box.maxX, 1.0 - box.minZ, box.maxY);
            case 2 -> new AABB(box.minX, 1.0 - box.maxY, 1.0 - box.maxZ, box.maxX, 1.0 - box.minY, 1.0 - box.minZ);
            case 3 -> new AABB(box.minX, box.minZ, 1.0 - box.maxY, box.maxX, box.maxZ, 1.0 - box.minY);
            default -> box;
        };
    }
}