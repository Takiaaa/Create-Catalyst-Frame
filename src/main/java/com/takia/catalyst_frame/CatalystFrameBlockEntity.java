package com.takia.catalyst_frame;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.api.schematic.nbt.PartialSafeNBT;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 触媒框架方块实体：保存框架中放入的方块或流体，并据此解析出对应的鼓风机处理类型。
 */
public class CatalystFrameBlockEntity extends BlockEntity implements PartialSafeNBT {
    /** Create 的触媒标签统一前缀，形如 fan_processing_catalysts/smoking */
    public static final String CATALYST_TAG_PREFIX = "fan_processing_catalysts/";

    /** 通用染料标签前缀，形如 c:dyes/red；命中后按染料名匹配染色处理类型 */
    public static final String DYE_TAG_PREFIX = "dyes/";

    /** 染色处理类型在注册表中的路径前缀，形如 coloring_red */
    public static final String COLORING_TYPE_PREFIX = "coloring_";

    /** 冷冻方块标签路径，形如 namespace:passive_block_freezers */
    public static final String FREEZER_TAG_PATH = "passive_block_freezers";

    /** 冷冻处理类型在注册表中的路径，形如 freezing */
    public static final String FREEZING_TYPE_PATH = "freezing";

    /** 内含物变化时向上/下游搜索鼓风机的最大距离，覆盖 Create 默认的鼓风距离 */
    private static final int FAN_SEARCH_RANGE = 20;

    private static final String TAG_BLOCK = "CatalystBlock";
    private static final String TAG_FLUID = "CatalystFluid";

    @Nullable
    private BlockState catalystBlock;
    private FluidStack catalystFluid = FluidStack.EMPTY;
    /** 内含物命中的全部处理类型，按优先级从高到低排列 */
    private List<FanProcessingType> processingTypes = List.of();
    /** 交给气流使用的类型：单个命中时就是它本身，多个命中时是打包后的合成类型 */
    @Nullable
    private FanProcessingType processingType;
    /** 解析处理类型时所用的标签代次，标签重载后据此重新解析 */
    private int resolvedGeneration = -1;

    public CatalystFrameBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static CatalystFrameBlockEntity create(BlockPos pos, BlockState state) {
        return new CatalystFrameBlockEntity(CatalystFrame.CATALYST_FRAME_BLOCK_ENTITY.get(), pos, state);
    }

    // ------------------------------------------------------------------ 内容

    public boolean hasContent() {
        return this.catalystBlock != null || !this.catalystFluid.isEmpty();
    }

    public boolean hasBlockContent() {
        return this.catalystBlock != null;
    }

    @Nullable
    public BlockState getBlockContent() {
        return this.catalystBlock;
    }

    public FluidStack getFluidContent() {
        return this.catalystFluid.copy();
    }

    /**
     * 渲染专用的流体内含物读取：直接返回内部实例，不拷贝。
     * 渲染每帧都要读一次，而 {@link #getFluidContent()} 每次都新建一个 {@link FluidStack}，
     * 在大量框架方块可见时是纯浪费。调用方只可读取，不得修改返回的实例。
     */
    public FluidStack getFluidContentForRender() {
        return this.catalystFluid;
    }

    /** 当前内含物所对应的鼓风机处理类型，没有有效内含物时为 null */
    @Nullable
    public FanProcessingType getProcessingType() {
        if (this.level != null && this.resolvedGeneration != FanCatalystTags.generation()) {
            this.refreshProcessingType();
        }
        return this.processingType;
    }

    /** 当前内含物命中的全部处理类型，按优先级从高到低排列，没有有效内含物时为空列表 */
    public List<FanProcessingType> getProcessingTypes() {
        if (this.level != null && this.resolvedGeneration != FanCatalystTags.generation()) {
            this.refreshProcessingType();
        }
        return this.processingTypes;
    }

    /** 内含物的显示名称，没有内含物时为 null */
    @Nullable
    public Component getContentName() {
        return contentName(this.catalystBlock, this.catalystFluid);
    }

    @Nullable
    private static Component contentName(@Nullable BlockState block, FluidStack fluid) {
        if (block != null && !block.isAir()) {
            ItemStack item = itemForContent(block);
            return item.isEmpty() ? block.getBlock().getName() : item.getHoverName();
        }
        if (!fluid.isEmpty()) {
            return fluid.getHoverName();
        }
        return null;
    }

    /**
     * 内含方块状态对应的物品栈。烈焰人燃烧室不能用 {@code Block#asItem()}：
     * 该方块注册的物品恒为存有烈焰人的版本，空的燃烧室必须映射到 {@code empty_blaze_burner}
     * （正常情况下空的燃烧室无法放入框架，此分支用于兼容已保存的数据）。
     *
     * <p>这里只认 Create 自己的燃烧室方块：{@code BlazeBurnerBlock} 是公开的父类，
     * 别的模组（如 Fluid Logistics 的雪傀儡冷冻室）会继承它并复用热量属性，
     * 但物品与热量含义各不相同，不能用燃烧室的映射规则。
     */
    public static ItemStack itemForContent(BlockState state) {
        if (AllBlocks.BLAZE_BURNER.has(state)) {
            if (BlazeBurnerBlock.getHeatLevelOf(state) == BlazeBurnerBlock.HeatLevel.NONE) {
                return AllItems.EMPTY_BLAZE_BURNER.asStack();
            }
            return AllBlocks.BLAZE_BURNER.asStack();
        }
        // 细雪这类方块没有方块物品形式，只存在“装方块的桶”（SolidBucketItem），而 SolidBucketItem
        // 继承自 BlockItem，注册时会把该方块映射到这个桶，asItem 因而返回桶。此时内容物仍是方块本身，
        // 返回空栈让调用方回退到方块名称，避免把“细雪”显示成“细雪桶”。
        Item item = state.getBlock().asItem();
        return item instanceof SolidBucketItem ? ItemStack.EMPTY : new ItemStack(item);
    }

    /**
     * 蓝图打印该框架所需的物品：框架本体，加上内含物对应的物品。内含流体时使用对应的桶，
     * 内含细雪这类没有方块物品的方块时使用装该方块的桶（如细雪桶），空框架只需要框架本体。
     */
    public static ItemRequirement schematicRequirement(BlockState state, @Nullable BlockEntity blockEntity) {
        ItemRequirement requirement = new ItemRequirement(ItemRequirement.ItemUseType.CONSUME,
                state.getBlock().asItem());
        if (!(blockEntity instanceof CatalystFrameBlockEntity frame)) {
            return requirement;
        }
        ItemStack content = schematicItemForContent(frame.catalystBlock, frame.catalystFluid);
        if (content.isEmpty()) {
            return requirement;
        }
        return requirement.union(new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, content));
    }

    /** 蓝图打印时需要消耗的内含物物品，没有可消耗的物品时返回空栈 */
    private static ItemStack schematicItemForContent(@Nullable BlockState block, FluidStack fluid) {
        if (block != null && !block.isAir()) {
            ItemStack item = itemForContent(block);
            if (!item.isEmpty()) {
                return item;
            }
            Item bucket = CatalystFrameInteractions.findSolidBucket(block.getBlock());
            return bucket == Items.AIR ? ItemStack.EMPTY : new ItemStack(bucket);
        }
        if (!fluid.isEmpty()) {
            Item bucket = fluid.getFluid().getBucket();
            return bucket == Items.AIR ? ItemStack.EMPTY : new ItemStack(bucket);
        }
        return ItemStack.EMPTY;
    }

    public void setBlockContent(BlockState state) {
        this.catalystBlock = state;
        this.catalystFluid = FluidStack.EMPTY;
        this.refreshProcessingType();
        this.sync();
    }

    public void setFluidContent(FluidStack stack) {
        this.catalystBlock = null;
        this.catalystFluid = stack.isEmpty() ? FluidStack.EMPTY : stack.copy();
        this.refreshProcessingType();
        this.sync();
    }

    public void clearContent() {
        this.catalystBlock = null;
        this.catalystFluid = FluidStack.EMPTY;
        this.refreshProcessingType();
        this.sync();
    }

    private void refreshProcessingType() {
        List<FanProcessingType> resolved;
        if (!this.catalystFluid.isEmpty()) {
            resolved = resolveFluidTypes(this.catalystFluid.getFluid(), this.level, this.worldPosition);
        } else if (this.catalystBlock != null) {
            resolved = resolveBlockTypes(this.catalystBlock, this.level, this.worldPosition);
        } else {
            resolved = List.of();
        }
        // 只保留优先级最高的前若干个类型：命中数量越多，每件物品的判定与配方查询越贵
        this.processingTypes = MultiCatalystType.limit(resolved);
        this.processingType = combine(this.processingTypes);
        if (this.level != null) {
            this.resolvedGeneration = FanCatalystTags.generation();
        }
    }

    // ------------------------------------------------------------ 处理类型解析

    /**
     * 把命中类型打包成气流可用的单个类型：无命中为 null，单命中直接返回，
     * 多命中时返回 {@link MultiCatalystType}，使方块同时具备全部触媒功能。
     */
    @Nullable
    public static FanProcessingType combine(List<FanProcessingType> types) {
        if (types.isEmpty()) {
            return null;
        }
        if (types.size() == 1) {
            return types.get(0);
        }
        return new MultiCatalystType(types);
    }

    /**
     * 解析方块内含物命中的全部处理类型，按优先级从高到低排列。
     * {@code level}/{@code pos} 用于首次探测鼓风机的触媒判定，为空时退化为按标签名推断。
     */
    public static List<FanProcessingType> resolveBlockTypes(BlockState state, @Nullable Level level, BlockPos pos) {
        // 烈焰人燃烧室的处理类型取决于热量等级：空的（NONE）不构成触媒，
        // 闷烧（SMOULDERING）对应烟熏，更高温度对应熔炼（与 Create 的判定一致）。
        // 只认 Create 自己的燃烧室方块，其它继承 BlazeBurnerBlock 的方块（如雪傀儡冷冻室）
        // 热量含义不同，必须继续走标签/判定探测，否则会被错误地解析成烟熏或熔炼
        if (AllBlocks.BLAZE_BURNER.has(state)) {
            FanProcessingType type = switch (BlazeBurnerBlock.getHeatLevelOf(state)) {
                case NONE -> null;
                case SMOULDERING -> AllFanProcessingTypes.SMOKING;
                default -> AllFanProcessingTypes.BLASTING;
            };
            return type == null ? List.of() : List.of(type);
        }
        List<TagKey<Block>> tags = state.getTags().toList();
        List<FanProcessingType> result = new ArrayList<>();
        // 冷冻触媒（如细雪、冰）通常只写在 passive_block_freezers 方块标签下，
        // 并不在 Create 原生的 fan_processing_catalysts 标签中，因此优先单独匹配
        addIfAbsent(result, resolveFreezerType(tags));
        addAllIfAbsent(result, resolveTypes(tags, level, pos));
        // 完全没有标签、只在判定逻辑里按方块（或方块状态）判定的触媒（如雪傀儡冷冻室）：
        // 把探测位置伪装成该方块后跑一遍判定，命中即视为该方块是该类型的触媒
        if (level != null) {
            addAllIfAbsent(result, FanCatalystTags.probeBlock(level, pos, state));
        }
        sortByPriority(result);
        return result;
    }

    /**
     * 解析流体内含物命中的全部处理类型，按优先级从高到低排列。
     */
    public static List<FanProcessingType> resolveFluidTypes(Fluid fluid, @Nullable Level level, BlockPos pos) {
        List<TagKey<Fluid>> tags = fluid.defaultFluidState().getTags().toList();
        List<FanProcessingType> result = new ArrayList<>();
        // 染料流体（c:dyes/xx）只用于染色，不与其它触媒标签混用，因此优先匹配
        addIfAbsent(result, resolveDyeType(tags));
        addIfAbsent(result, resolveFreezerType(tags));
        if (result.isEmpty()) {
            // 流体方块（如细雪）的冷冻标签写在方块上，因此还要检查流体对应的方块状态
            addIfAbsent(result, resolveFreezerType(fluid.defaultFluidState().createLegacyBlock().getTags().toList()));
        }
        addAllIfAbsent(result, resolveTypes(tags, level, pos));
        sortByPriority(result);
        return result;
    }

    /** 统一按优先级从高到低排列，保证合成类型的主类型与 Create 的判定顺序一致 */
    private static void sortByPriority(List<FanProcessingType> types) {
        types.sort(Comparator.comparingInt(FanProcessingType::getPriority)
                .reversed());
    }

    /**
     * 解析处理类型：优先使用鼓风机判定逻辑实际查询过的标签（见 {@link FanCatalystTags}），
     * 因此第三方模组即使不按 {@code fan_processing_catalysts/xx} 命名标签也能被识别；
     * 标签尚未探测时退化为按标签名推断。
     */
    public static List<FanProcessingType> resolveTypes(List<? extends TagKey<?>> tags, @Nullable Level level,
            BlockPos pos) {
        if (level != null) {
            FanCatalystTags.discover(level, pos);
        }
        List<FanProcessingType> fromFanLogic = FanCatalystTags.findTypes(tags);
        if (!fromFanLogic.isEmpty()) {
            return fromFanLogic;
        }
        FanProcessingType byTagName = resolveTypeByTagName(tags);
        return byTagName == null ? List.of() : List.of(byTagName);
    }

    /** 单个处理类型的便捷解析：取优先级最高的命中类型 */
    @Nullable
    public static FanProcessingType resolveBlockType(BlockState state, @Nullable Level level, BlockPos pos) {
        return combine(resolveBlockTypes(state, level, pos));
    }

    /** 单个处理类型的便捷解析：取优先级最高的命中类型 */
    @Nullable
    public static FanProcessingType resolveFluidType(Fluid fluid, @Nullable Level level, BlockPos pos) {
        return combine(resolveFluidTypes(fluid, level, pos));
    }

    /** 单个处理类型的便捷解析：取优先级最高的命中类型 */
    @Nullable
    public static FanProcessingType resolveType(List<? extends TagKey<?>> tags, @Nullable Level level, BlockPos pos) {
        return combine(resolveTypes(tags, level, pos));
    }

    private static void addIfAbsent(List<FanProcessingType> types, @Nullable FanProcessingType type) {
        if (type != null && !types.contains(type)) {
            types.add(type);
        }
    }

    private static void addAllIfAbsent(List<FanProcessingType> types, List<FanProcessingType> others) {
        for (FanProcessingType type : others) {
            addIfAbsent(types, type);
        }
    }

    /**
     * 按命名约定解析处理类型：任意 {@code namespace:fan_processing_catalysts/xx} 标签都会映射到
     * 注册表中 id 为 {@code namespace:xx} 的处理类型，多个标签命中时取优先级最高者（与 Create 一致）。
     */
    @Nullable
    public static FanProcessingType resolveTypeByTagName(List<? extends TagKey<?>> tags) {
        return tags.stream()
                .map(TagKey::location)
                .filter(location -> location.getPath().startsWith(CATALYST_TAG_PREFIX))
                .map(location -> {
                    ResourceLocation typeId = ResourceLocation.fromNamespaceAndPath(location.getNamespace(),
                            location.getPath().substring(CATALYST_TAG_PREFIX.length()));
                    return CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(typeId);
                })
                .filter(Objects::nonNull)
                .max(Comparator.comparingInt(FanProcessingType::getPriority))
                .orElse(null);
    }

    /**
     * 从 {@code c:dyes/xx} 标签解析染色处理类型：标签的染料名（xx）对应注册表中路径为
     * {@code coloring_xx} 的处理类型，例如 {@code c:dyes/red} → {@code create_dragons_plus:coloring_red}。
     * 这样无需依赖具体模组的类，也能适配不把染料写进鼓风机触媒标签的批量染色实现。
     */
    @Nullable
    public static FanProcessingType resolveDyeType(List<? extends TagKey<?>> tags) {
        return tags.stream()
                .map(TagKey::location)
                .filter(location -> location.getPath().startsWith(DYE_TAG_PREFIX))
                .map(location -> COLORING_TYPE_PREFIX + location.getPath().substring(DYE_TAG_PREFIX.length()))
                .map(CatalystFrameBlockEntity::findTypeByPath)
                .filter(Objects::nonNull)
                .max(Comparator.comparingInt(FanProcessingType::getPriority))
                .orElse(null);
    }

    /**
     * 从 {@code namespace:passive_block_freezers} 标签解析冷冻处理类型：只要命中该路径的标签
     * （忽略命名空间），就返回注册表中路径为 {@code freezing} 的处理类型。
     */
    @Nullable
    public static FanProcessingType resolveFreezerType(List<? extends TagKey<?>> tags) {
        boolean tagged = tags.stream().anyMatch(tag -> tag.location().getPath().equals(FREEZER_TAG_PATH));
        return tagged ? findTypeByPath(FREEZING_TYPE_PATH) : null;
    }

    /** 在鼓风机处理类型注册表中按 id 路径查找（忽略命名空间），多个命中时取优先级最高者 */
    @Nullable
    private static FanProcessingType findTypeByPath(String path) {
        FanProcessingType result = null;
        for (FanProcessingType type : CreateBuiltInRegistries.FAN_PROCESSING_TYPE) {
            ResourceLocation id = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.getKey(type);
            if (id == null || !id.getPath().equals(path)) {
                continue;
            }
            if (result == null || type.getPriority() > result.getPriority()) {
                result = type;
            }
        }
        return result;
    }

    // -------------------------------------------------------------- 数据持久化

    private void sync() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
        this.notifyNearbyFans();
    }

    /**
     * 内含物变化后立刻让周围鼓风机重建气流：鼓风机默认每 30 tick 才检查一次前方方块，
     * 若不主动通知，取出/放入触媒后客户端会残留旧的处理粒子、服务端也会继续按旧类型加工物品。
     */
    private void notifyNearbyFans() {
        if (this.level == null) {
            return;
        }
        for (Direction direction : Direction.values()) {
            for (int distance = 1; distance <= FAN_SEARCH_RANGE; distance++) {
                BlockPos pos = this.worldPosition.relative(direction, distance);
                if (this.level.getBlockEntity(pos) instanceof EncasedFanBlockEntity fan) {
                    fan.blockInFrontChanged();
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (this.catalystBlock != null) {
            tag.put(TAG_BLOCK, NbtUtils.writeBlockState(this.catalystBlock));
        }
        if (!this.catalystFluid.isEmpty()) {
            tag.put(TAG_FLUID, this.catalystFluid.save(registries));
        }
    }

    /**
     * 蓝图（蓝图与笔、蓝图大炮）保存方块实体时只接受安全数据：方块需在 {@code create:safe_nbt}
     * 标签内，或方块实体实现了本接口。未满足时整份方块实体数据会被丢弃，蓝图里只剩一个空框架。
     * 这里只写入内含物本身，其余运行时缓存（处理类型等）无需进入蓝图。
     */
    @Override
    public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
        if (this.catalystBlock != null) {
            tag.put(TAG_BLOCK, NbtUtils.writeBlockState(this.catalystBlock));
        }
        if (!this.catalystFluid.isEmpty()) {
            tag.put(TAG_FLUID, this.catalystFluid.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.catalystBlock = tag.contains(TAG_BLOCK)
                ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound(TAG_BLOCK))
                : null;
        this.catalystFluid = tag.contains(TAG_FLUID)
                ? FluidStack.parseOptional(registries, tag.getCompound(TAG_FLUID))
                : FluidStack.EMPTY;
        this.refreshProcessingType();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * 原版 {@link BlockEntity#onDataPacket} 在标签为空时直接跳过，导致清空内含物后客户端仍显示旧内容。
     * 这里与 Create 的 SyncedBlockEntity 保持一致：无论标签是否为空都完整覆盖客户端数据。
     */
    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        CompoundTag tag = packet.getTag();
        this.loadAdditional(tag == null ? new CompoundTag() : tag, registries);
        this.notifyNearbyFans();
    }

    // -------------------------------------------------------- 内含物与物品栈

    /**
     * 方块被破坏时调用：把方块实体的内含物写入每个掉落物，使内含物随物品一起保存。
     */
    public static List<ItemStack> addContentToDrops(List<ItemStack> drops, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (!(blockEntity instanceof CatalystFrameBlockEntity frame) || !frame.hasContent()) {
            return drops;
        }
        List<ItemStack> result = new ArrayList<>(drops.size());
        for (ItemStack drop : drops) {
            frame.saveToItem(drop, params.getLevel().registryAccess());
            result.add(drop);
        }
        return result;
    }

    /**
     * 读取方块物品中保存的内含物的显示名称，物品内没有内含物时返回 null。
     */
    @Nullable
    public static Component getContentName(ItemStack stack, @Nullable HolderLookup.Provider registries) {
        return contentName(getBlockContent(stack, registries), getFluidContent(stack, registries));
    }

    /**
     * 读取方块物品中保存的内含方块，物品内没有内含方块或缺少注册表时返回 null。
     * 物品渲染需要用它取出内含物在物品栏中绘制。
     */
    @Nullable
    public static BlockState getBlockContent(ItemStack stack, @Nullable HolderLookup.Provider registries) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data == null || registries == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(TAG_BLOCK)
                ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound(TAG_BLOCK))
                : null;
    }

    /**
     * 读取方块物品中保存的内含流体，物品内没有内含流体或缺少注册表时返回空栈。
     * 物品渲染需要用它取出内含物在物品栏中绘制。
     */
    public static FluidStack getFluidContent(ItemStack stack, @Nullable HolderLookup.Provider registries) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data == null || registries == null) {
            return FluidStack.EMPTY;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(TAG_FLUID)
                ? FluidStack.parseOptional(registries, tag.getCompound(TAG_FLUID))
                : FluidStack.EMPTY;
    }
}