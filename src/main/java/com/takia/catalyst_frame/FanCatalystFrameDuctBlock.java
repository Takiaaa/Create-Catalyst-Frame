package com.takia.catalyst_frame;

import java.util.List;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.api.schematic.requirement.SpecialBlockItemRequirement;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;

import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.createmod.catnip.placement.PlacementOffset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 触媒框架管：沿 X/Y/Z 轴延伸，模型默认为 Y 轴方向。
 */
public class FanCatalystFrameDuctBlock extends RotatedPillarBlock implements EntityBlock, SpecialBlockItemRequirement {
    public static final MapCodec<FanCatalystFrameDuctBlock> CODEC = simpleCodec(FanCatalystFrameDuctBlock::new);

    private static final int PLACEMENT_HELPER_ID = PlacementHelpers.register(new PlacementHelper());

    public FanCatalystFrameDuctBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<FanCatalystFrameDuctBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FrameShapes.DUCT.get(state.getValue(AXIS));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FrameShapes.DUCT.get(state.getValue(AXIS));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return CatalystFrameBlockEntity.create(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (CatalystFrameInteractions.tryExtendPlace(PLACEMENT_HELPER_ID, stack, state, level, pos, player, hand,
                hitResult)) {
            return ItemInteractionResult.SUCCESS;
        }
        return CatalystFrameInteractions.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return CatalystFrameBlockEntity.addContentToDrops(super.getDrops(state, params), params);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos,
            Player player) {
        return CatalystFrameBlockItem.cloneStack(super.getCloneItemStack(state, target, level, pos, player), level,
                pos, player);
    }

    @Override
    public ItemRequirement getRequiredItems(BlockState state, @Nullable BlockEntity blockEntity) {
        return CatalystFrameBlockEntity.schematicRequirement(state, blockEntity);
    }

    /**
     * 快捷延伸搭建：沿管的轴向取离视线最近的一端，跳过这一方向上已经连成一排的同轴管，
     * 在最末端再放一节同轴向的管，与机械动力钢梁的延伸行为一致；延伸长度受玩家方块交互距离限制。
     */
    private static class PlacementHelper implements IPlacementHelper {
        @Override
        public Predicate<ItemStack> getItemPredicate() {
            return stack -> stack.is(CatalystFrame.FAN_CATALYST_FRAME_DUCT_ITEM.get());
        }

        @Override
        public Predicate<BlockState> getStatePredicate() {
            return state -> state.is(CatalystFrame.FAN_CATALYST_FRAME_DUCT.get());
        }

        @Override
        public PlacementOffset getOffset(Player player, Level level, BlockState state, BlockPos pos,
                BlockHitResult ray) {
            Direction.Axis axis = state.getValue(AXIS);
            int range = player == null ? Integer.MAX_VALUE : (int) player.blockInteractionRange();
            List<Direction> directions = IPlacementHelper.orderedByDistanceOnlyAxis(pos, ray.getLocation(), axis);
            for (Direction direction : directions) {
                int attached = attachedDucts(level, pos, direction, axis);
                if (attached >= range) {
                    continue;
                }
                BlockPos newPos = pos.relative(direction, attached + 1);
                if (!level.getBlockState(newPos).canBeReplaced()) {
                    continue;
                }
                return PlacementOffset.success(newPos, s -> s.setValue(AXIS, axis));
            }
            return PlacementOffset.fail();
        }

        private static int attachedDucts(Level level, BlockPos pos, Direction direction, Direction.Axis axis) {
            int attached = 0;
            BlockPos cursor = pos.relative(direction);
            while (true) {
                BlockState neighbor = level.getBlockState(cursor);
                if (!neighbor.is(CatalystFrame.FAN_CATALYST_FRAME_DUCT.get()) || neighbor.getValue(AXIS) != axis) {
                    return attached;
                }
                attached++;
                cursor = cursor.relative(direction);
            }
        }
    }
}