package com.takia.catalyst_frame;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockItem;

import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.createmod.catnip.placement.PlacementOffset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

/**
 * 触媒框架的交互逻辑：把能解析出鼓风机处理类型的方块或流体装入框架（原生触媒标签、
 * 染料流体标签与冷冻方块标签均可），并允许手持空桶取出内含物。
 */
public final class CatalystFrameInteractions {
    private CatalystFrameInteractions() {
    }

    public static ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof CatalystFrameBlockEntity frame)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (frame.hasContent()) {
            return extractWithItem(stack, level, pos, player, hand, frame);
        }
        return insertWithItem(stack, level, pos, player, hand, hitResult, frame);
    }

    /**
     * 类似机械动力伪装板的快捷延伸搭建：不潜行、手持同类触媒框架并对着已放置的框架右键时，
     * 直接在紧邻的可替换位置再放一节同样的框架（板沿板面方向延伸、管沿管轴向延伸）。
     * 潜行时保持原版行为，把方块放到玩家瞄准的那个面上，方便精确摆放。
     */
    public static boolean tryExtendPlace(int helperId, ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (player.isShiftKeyDown() || !player.mayBuild()) {
            return false;
        }
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return false;
        }
        IPlacementHelper helper = PlacementHelpers.get(helperId);
        if (!helper.matchesItem(stack) || !helper.matchesState(state)) {
            return false;
        }
        PlacementOffset offset = helper.getOffset(player, level, state, pos, hitResult);
        if (!offset.isSuccessful()) {
            return false;
        }
        // 物品里的内含物必须在放置前读取：生存模式放置会消耗物品，之后再读就读不到内容物了
        BlockState itemBlockContent = CatalystFrameBlockEntity.getBlockContent(stack, level.registryAccess());
        FluidStack itemFluidContent = CatalystFrameBlockEntity.getFluidContent(stack, level.registryAccess());
        // 创造模式下物品不会被消耗，空框架可以像“复制”一样沿用目标框架的内含物；
        // 生存模式必须严格按手中物品实际携带的内含物放置，空框架就该放下一个空框架
        boolean copyFromSource = player.hasInfiniteMaterials();
        if (offset.placeInWorld(level, blockItem, player, hand, hitResult) != ItemInteractionResult.SUCCESS) {
            return false;
        }
        if (!level.isClientSide) {
            copyContent(level, pos, offset.getBlockPos(), itemBlockContent, itemFluidContent, copyFromSource);
        }
        return true;
    }

    /**
     * 让延伸放置出来的框架拥有正确的内含物。原版 {@link BlockItem} 放置时会把物品上的
     * {@code BLOCK_ENTITY_DATA} 写回方块实体，而 Catnip 的 {@code playerPlaceSingleBlock}
     * 只做 {@code setBlockAndUpdate}，因此这里要手动补上：
     * 手中物品自带内含物时一律沿用物品的内含物（与普通放置一致）；
     * 物品是空框架时，创造模式沿用被延伸的那节框架的内含物（相当于复制），生存模式保持空框架。
     */
    private static void copyContent(Level level, BlockPos sourcePos, BlockPos targetPos, BlockState itemBlockContent,
            FluidStack itemFluidContent, boolean copyFromSource) {
        if (!(level.getBlockEntity(targetPos) instanceof CatalystFrameBlockEntity target)) {
            return;
        }
        if (itemBlockContent != null) {
            target.setBlockContent(itemBlockContent);
            return;
        }
        if (!itemFluidContent.isEmpty()) {
            target.setFluidContent(itemFluidContent);
            return;
        }
        if (!copyFromSource) {
            return;
        }
        if (!(level.getBlockEntity(sourcePos) instanceof CatalystFrameBlockEntity source) || !source.hasContent()) {
            return;
        }
        BlockState sourceBlock = source.getBlockContent();
        if (sourceBlock != null) {
            target.setBlockContent(sourceBlock);
        } else {
            target.setFluidContent(source.getFluidContent());
        }
    }

    private static ItemInteractionResult insertWithItem(ItemStack stack, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hitResult, CatalystFrameBlockEntity frame) {
        // 细雪桶这类“装方块”的桶：SolidBucketItem 继承自 BlockItem，必须先判断
        if (stack.getItem() instanceof SolidBucketItem solidBucket) {
            BlockState content = solidBucket.getBlock().defaultBlockState();
            if (!content.isAir() && CatalystFrameBlockEntity.resolveBlockType(content, level, pos) != null) {
                if (!level.isClientSide) {
                    frame.setBlockContent(content);
                    if (!player.hasInfiniteMaterials()) {
                        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // 普通流体桶
        if (stack.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY) {
            Fluid fluid = bucket.content;
            if (CatalystFrameBlockEntity.resolveFluidType(fluid, level, pos) != null) {
                if (!level.isClientSide) {
                    frame.setFluidContent(new FluidStack(fluid, FluidType.BUCKET_VOLUME));
                    if (!player.hasInfiniteMaterials()) {
                        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // 普通方块物品
        if (stack.getItem() instanceof BlockItem blockItem) {
            BlockState content = blockStateFor(blockItem, stack, new BlockPlaceContext(player, hand, stack, hitResult));
            if (!content.isAir() && CatalystFrameBlockEntity.resolveBlockType(content, level, pos) != null) {
                if (!level.isClientSide) {
                    frame.setBlockContent(content);
                    if (!player.hasInfiniteMaterials()) {
                        stack.shrink(1);
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /**
     * 用空桶取走内含物：流体转化为对应的桶，能装进桶的方块（如细雪）转化为对应的桶，
     * 其余方块直接以物品形式返还。创造模式下只清空框架，不返还也不替换物品；
     * 生存模式下桶类经由 {@link ItemUtils#createFilledResult} 处理。
     */
    private static ItemInteractionResult extractWithItem(ItemStack stack, Level level, BlockPos pos, Player player,
            InteractionHand hand, CatalystFrameBlockEntity frame) {
        if (!stack.is(Items.BUCKET)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        FluidStack fluidContent = frame.getFluidContent();
        if (!fluidContent.isEmpty() && fluidContent.getAmount() >= FluidType.BUCKET_VOLUME) {
            Item filledBucket = fluidContent.getFluid().getBucket();
            if (filledBucket == Items.AIR) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) {
                frame.clearContent();
                if (!player.hasInfiniteMaterials()) {
                    player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(filledBucket)));
                }
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            return ItemInteractionResult.SUCCESS;
        }
        BlockState blockContent = frame.getBlockContent();
        if (blockContent == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        Item solidBucket = findSolidBucket(blockContent.getBlock());
        ItemStack extracted = solidBucket == Items.AIR
                ? CatalystFrameBlockEntity.itemForContent(blockContent)
                : new ItemStack(solidBucket);
        if (extracted.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            frame.clearContent();
            if (!player.hasInfiniteMaterials()) {
                if (solidBucket == Items.AIR) {
                    if (!player.getInventory().add(extracted)) {
                        player.drop(extracted, false);
                    }
                } else {
                    player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, extracted));
                }
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return ItemInteractionResult.SUCCESS;
    }

    /**
     * 放入框架时保存的方块状态。烈焰人燃烧室的默认状态恒为 {@code HEAT_LEVEL=NONE}，
     * 若直接使用默认状态，含烈焰人的燃烧室会被当成空燃烧室而无法提供加工效果，
     * 因此这里按物品是否存有烈焰人显式赋值：有烈焰人 → {@code SMOULDERING}（烟熏），
     * 空的燃烧室 → {@code NONE}，此时解析不到处理类型，因而无法放入。
     *
     * <p>复用热量属性的其它方块（如 Fluid Logistics 的雪傀儡冷冻室）物品并不带烈焰人，
     * 而是由物品自己的 {@code getStateForPlacement} 决定放置状态（存有雪傀儡时同为
     * {@code SMOULDERING}）。这里用右键放置的上下文向物品索取放置状态，
     * 拿不到时退回默认状态，避免把有内容的冷冻室当成空的。
     */
    private static BlockState blockStateFor(BlockItem blockItem, ItemStack stack, BlockPlaceContext context) {
        BlockState content = blockItem.getBlock().defaultBlockState();
        if (!content.hasProperty(BlazeBurnerBlock.HEAT_LEVEL)) {
            return content;
        }
        if (stack.getItem() instanceof BlazeBurnerBlockItem burner) {
            return content.setValue(BlazeBurnerBlock.HEAT_LEVEL,
                    burner.hasCapturedBlaze() ? BlazeBurnerBlock.HeatLevel.SMOULDERING
                            : BlazeBurnerBlock.HeatLevel.NONE);
        }
        BlockState placed = blockItem.getBlock().getStateForPlacement(context);
        if (placed == null || placed.isAir() || !placed.hasProperty(BlazeBurnerBlock.HEAT_LEVEL)) {
            return content;
        }
        return placed;
    }

    /** 查找能把该方块装进桶的物品（例如细雪桶），没有则返回空气 */
    static Item findSolidBucket(Block block) {
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof SolidBucketItem solidBucket && solidBucket.getBlock() == block) {
                return item;
            }
        }
        return Items.AIR;
    }
}