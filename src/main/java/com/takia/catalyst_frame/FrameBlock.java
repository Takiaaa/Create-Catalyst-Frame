package com.takia.catalyst_frame;

import java.util.List;

import javax.annotation.Nullable;

import com.simibubi.create.api.schematic.requirement.SpecialBlockItemRequirement;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 触媒框架与小型触媒框架：无方向性，碰撞箱与轮廓箱固定。
 * 幽灵触媒框架同样使用本类，只是碰撞箱为空，实体可以自由穿过。
 */
public class FrameBlock extends Block implements EntityBlock, SpecialBlockItemRequirement {
    private final VoxelShape shape;
    private final boolean collidable;

    public FrameBlock(BlockBehaviour.Properties properties, VoxelShape shape) {
        this(properties, shape, true);
    }

    public FrameBlock(BlockBehaviour.Properties properties, VoxelShape shape, boolean collidable) {
        super(properties);
        this.shape = shape;
        this.collidable = collidable;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.shape;
    }

    /**
     * 幽灵触媒框架返回空碰撞箱：实体可以穿过，也不参与方块支撑与碰撞判定。
     * 轮廓箱不受影响，仍然按 {@link #getShape} 返回整个方块，因此可以被正常选中与破坏。
     */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.collidable ? this.shape : Shapes.empty();
    }

    /**
     * 触媒框架的轮廓箱是整个方块，原版据此判定为「完整方块」，从而挡光并在平滑光照下自带压暗。
     * 框架本身是镂空的，这里显式声明为光照透明：不衰减天光、不受方向性明暗影响，与玻璃一致。
     */
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 0;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return CatalystFrameBlockEntity.create(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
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
}