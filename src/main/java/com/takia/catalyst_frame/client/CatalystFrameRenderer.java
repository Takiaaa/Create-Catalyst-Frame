package com.takia.catalyst_frame.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerRenderer;
import com.takia.catalyst_frame.CatalystFrame;
import com.takia.catalyst_frame.CatalystFrameBlockEntity;
import com.takia.catalyst_frame.FanCatalystFrameDuctBlock;
import com.takia.catalyst_frame.FanCatalystFramePanelBlock;

import net.createmod.catnip.platform.ForgeCatnipServices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.fluids.FluidStack;

/**
 * 触媒框架的内含物渲染：内含物按空腔在三个轴上的尺寸分别缩放后绘制在框架内部的空腔中。
 * 一个框架可以有多个空腔（例如管的四面薄壁各有一片空腔），内含物会在每个空腔中各画一份。
 * 空腔尺寸取自各模型的空腔边界，坐标系为方块内部 0~1 相对坐标。
 * 内含物的绘制逻辑同时供方块实体渲染与物品（物品栏中的触媒框架）渲染复用。
 */
public class CatalystFrameRenderer implements BlockEntityRenderer<CatalystFrameBlockEntity> {
    /** 触媒框架空腔：[2,2,2]~[14,14,14] */
    private static final float[][] FRAME_CAVITY = { box(2.0F, 2.0F, 2.0F, 14.0F, 14.0F, 14.0F) };

    /** 小型触媒框架空腔：[3,3,3]~[13,13,13] */
    private static final float[][] SMALL_FRAME_CAVITY = { box(3.0F, 3.0F, 3.0F, 13.0F, 13.0F, 13.0F) };

    /**
     * 触媒框架板空腔：[2,2,0.9]~[14,14,1.1]。
     * 板体只有 2 像素厚，空腔是夹在板体正中的薄片，内含物需要沿 Z 轴压扁才能填满。
     */
    private static final float[] PANEL_BOX = box(2.0F, 2.0F, 0.9F, 14.0F, 14.0F, 1.1F);

    private static final float[][] PANEL_CAVITY = { PANEL_BOX };

    /**
     * 触媒框架管由四面 2 像素厚的薄壁围成方管，因此它的空腔相当于 4 块触媒框架板的空腔：
     * 每一面薄壁各取一片与板相同的薄片空腔，贴在各自薄壁的中层，内含物在四面分别按各自方向压扁。
     */
    private static final float[][] DUCT_CAVITY = {
            PANEL_BOX,
            box(2.0F, 2.0F, 14.9F, 14.0F, 14.0F, 15.1F),
            box(0.9F, 2.0F, 2.0F, 1.1F, 14.0F, 14.0F),
            box(14.9F, 2.0F, 2.0F, 15.1F, 14.0F, 14.0F),
    };

    /** 方块 → 方块实体类型缓存（值可为 null，用 {@code containsKey} 区分“未查过”与“查过但没有”） */
    private static final Map<Block, BlockEntityType<?>> BLOCK_ENTITY_TYPES = new HashMap<>();

    /** 内含方块状态 → 临时方块实体缓存，见 {@link #contentBlockEntityOf}；值为 null 表示该方块没有可用的方块实体 */
    private static final Map<BlockState, BlockEntity> CONTENT_BLOCK_ENTITIES = new HashMap<>();

    /** 方块实体渲染失败的方块状态：记录后不再重试，避免每帧抛异常 */
    private static final Set<BlockState> CONTENT_RENDER_FAILURES = new HashSet<>();

    /**
     * 内含方块状态 → 模型、渲染类型与逐面处理后的面列表缓存。取值绑定当时的 {@link BakedModel} 实例，
     * 资源包/模型重载后模型实例会变，校验失败即重新计算，因此无需额外注册重载回调。
     * 缓存的意义是避免每个空腔每帧都调用 {@code getRenderTypes}/{@code getQuads} 并重复复制面。
     */
    private static final Map<BlockState, ContentRenderTypes> CONTENT_RENDER_TYPES = new HashMap<>();

    /**
     * 物品渲染（无世界上下文）时的默认染色缓存。颜色只取决于方块状态，可以安全复用；
     * 世界渲染的染色取决于生物群系（草、树叶随位置变化），不走这个缓存。
     */
    private static final Map<BlockState, Integer> DEFAULT_TINTS = new HashMap<>();

    /** 复用的随机源：取渲染类型要求传入随机源，固定种子保证结果稳定，复用则省掉每帧一次分配 */
    private static final RandomSource RENDER_TYPE_RANDOM = RandomSource.create(42L);

    /** 某个方块状态的模型、对应的方块渲染类型集合，以及各渲染类型下已经处理好的面列表 */
    private record ContentRenderTypes(BakedModel model, ChunkRenderTypeSet types,
            Map<RenderType, List<BakedQuad>> quads) {
    }

    /** 以 1/16 方块为单位给出空腔范围，返回 [minX,minY,minZ,maxX,maxY,maxZ] 的 0~1 相对坐标 */
    private static float[] box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return new float[] { minX / 16.0F, minY / 16.0F, minZ / 16.0F, maxX / 16.0F, maxY / 16.0F, maxZ / 16.0F };
    }

    public CatalystFrameRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(CatalystFrameBlockEntity blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float[][] cavities = cavityOf(blockEntity.getBlockState());
        if (cavities == null) {
            return;
        }
        poseStack.pushPose();
        // 板与管在 blockstate 中按朝向/轴向旋转，方块实体渲染器不感知该旋转，需要在此补上
        rotateToModel(blockEntity.getBlockState(), poseStack);
        renderContent(blockEntity.getFluidContentForRender(), blockEntity.getBlockContent(), cavities,
                blockEntity.getLevel(), blockEntity.getBlockPos(), poseStack, bufferSource, packedLight,
                blockEntity.hashCode());
        poseStack.popPose();
    }

    /**
     * 框架空腔的范围，每个元素是 [minX,minY,minZ,maxX,maxY,maxZ] 的 0~1 相对坐标（模型默认朝向下的坐标）。
     * 返回的数组为共享常量，调用方不可修改；物品渲染与方块实体渲染共用该尺寸。
     */
    @Nullable
    public static float[][] cavityOf(BlockState frameState) {
        if (frameState.is(CatalystFrame.FAN_CATALYST_FRAME.get())
                || frameState.is(CatalystFrame.BODILESS_FAN_CATALYST_FRAME.get())) {
            return FRAME_CAVITY;
        }
        if (frameState.is(CatalystFrame.SMALL_FAN_CATALYST_FRAME.get())) {
            return SMALL_FRAME_CAVITY;
        }
        if (frameState.is(CatalystFrame.FAN_CATALYST_FRAME_PANEL.get())) {
            return PANEL_CAVITY;
        }
        if (frameState.is(CatalystFrame.FAN_CATALYST_FRAME_DUCT.get())) {
            return DUCT_CAVITY;
        }
        return null;
    }

    /**
     * 让渲染坐标系与模型对齐。板在 blockstate 中通过 facing 对应的 x/y 旋转对齐朝向（默认模型朝南），
     * 管通过 axis 对应的 x/y 旋转对齐轴向（默认模型沿 Y 轴），这里用同一组旋转绕方块中心转一次，
     * 空腔才会落在薄壁内部。旋转直接复用原版的 {@link BlockModelRotation}，与模型烘焙时的变换完全一致。
     */
    private static void rotateToModel(BlockState frameState, PoseStack poseStack) {
        int xDegrees = 0;
        int yDegrees = 0;
        if (frameState.getBlock() instanceof FanCatalystFramePanelBlock) {
            switch (frameState.getValue(FanCatalystFramePanelBlock.FACING)) {
                case NORTH -> yDegrees = 180;
                case EAST -> yDegrees = 270;
                case WEST -> yDegrees = 90;
                case UP -> xDegrees = 90;
                case DOWN -> xDegrees = 270;
                default -> {
                }
            }
        } else if (frameState.getBlock() instanceof FanCatalystFrameDuctBlock) {
            switch (frameState.getValue(RotatedPillarBlock.AXIS)) {
                case X -> {
                    xDegrees = 90;
                    yDegrees = 90;
                }
                case Z -> xDegrees = 90;
                default -> {
                }
            }
        }
        if (xDegrees == 0 && yDegrees == 0) {
            return;
        }
        BlockModelRotation rotation = BlockModelRotation.by(xDegrees, yDegrees);
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(rotation.getRotation().getLeftRotation());
        poseStack.translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * 在每个空腔中绘制一份内含物。
     * level 为世界上下文，pos 为方块位置；pos 为 null 表示物品渲染（例如物品栏），
     * 此时没有世界上下文可供逐面光照计算，内含方块退化为物品式的统一光照。
     */
    public static void renderContent(FluidStack fluid, @Nullable BlockState content, float[][] cavities,
            @Nullable Level level, @Nullable BlockPos pos, PoseStack poseStack, MultiBufferSource bufferSource,
            int packedLight, int seed) {
        if (!fluid.isEmpty()) {
            // 流体按静止流体的贴图绘制成与各空腔等大的方块，自带亮度与着色处理
            int light = lightOfFluid(fluid, level, pos, packedLight);
            for (float[] cavity : cavities) {
                ForgeCatnipServices.FLUID_RENDERER.renderFluidBox(fluid, cavity[0], cavity[1], cavity[2], cavity[3], cavity[4], cavity[5], bufferSource, poseStack, light, true, true);
            }
            return;
        }
        if (content == null || content.isAir()) {
            return;
        }
        content = constantOrientation(content);
        int light = lightOfContent(content, level, pos, packedLight);
        for (float[] cavity : cavities) {
            poseStack.pushPose();
            // 内含方块按空腔在三个轴上的尺寸分别缩放（板的薄片空腔因此被压扁），再平移到空腔中心
            poseStack.translate((cavity[0] + cavity[3]) / 2.0F, (cavity[1] + cavity[4]) / 2.0F,
                    (cavity[2] + cavity[5]) / 2.0F);
            poseStack.scale(cavity[3] - cavity[0], cavity[4] - cavity[1], cavity[5] - cavity[2]);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            renderContentBlock(content, level, pos, poseStack, bufferSource, light);
            renderBurnerContent(content, level, poseStack, bufferSource, light, seed);
            poseStack.popPose();
        }
    }

    /**
     * 内含方块自身的亮度。直接复用原版的 {@link LevelRenderer#getLightColor}：
     * 它会把方块自身的发光等级并入方块光，营火、荧石这类自发光内容物才不会跟着框架所在位置的亮度一起变暗，
     * 否则在夜里看起来就像整块内容物都被罩在阴影里。物品渲染没有世界上下文，沿用物品统一光照。
     */
    private static int lightOfContent(BlockState content, @Nullable Level level, @Nullable BlockPos pos,
            int packedLight) {
        if (level == null || pos == null) {
            return packedLight;
        }
        return LevelRenderer.getLightColor(level, content, pos);
    }

    /** 流体内容物的亮度，同样要把流体自身的光照等级（例如岩浆 15）并入方块光 */
    private static int lightOfFluid(FluidStack fluid, @Nullable Level level, @Nullable BlockPos pos,
            int packedLight) {
        if (level == null || pos == null) {
            return packedLight;
        }
        int sky = level.getBrightness(LightLayer.SKY, pos);
        int block = Math.max(level.getBrightness(LightLayer.BLOCK, pos), fluid.getFluid().getFluidType().getLightLevel(fluid));
        return LightTexture.pack(block, sky);
    }

    /**
     * 绘制内含方块。世界与物品都逐面自己提交顶点，走方块自身的渲染通道（{@code rendertype_solid}/{@code cutout} 等），
     * 不用实体类渲染通道。原因是实体类通道的着色器会用 {@code minecraft_mix_light} 按顶点法线做方向性明暗，
     * 朝下的面被压到 0.4 亮度，看起来就是一层阴影；这套明暗只认顶点法线，完全不看模型里的 {@code shade} 标记。
     * 更不能靠改 {@link BakedQuad#getDirection()} 来换法线：NeoForge 在烘焙时已把真实几何法线写进顶点数据，
     * {@code putBulkData} 会用它覆盖掉由朝向推导出的法线，改了也不生效。
     * 方块通道的着色器只乘光贴图、不做方向性明暗，因此这里按原版 {@code ModelBlockRenderer} 的做法，
     * 把明暗系数 {@code level.getShade} 直接乘进顶点颜色：{@code shade=false} 的面系数恒为 1，阴影彻底消失，
     * {@code shade=true} 的面与放在世界里的方块观感一致。物品渲染没有世界上下文，沿用物品的统一光照。
     */
    private static void renderContentBlock(BlockState content, @Nullable Level level, @Nullable BlockPos pos,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        if (content.getRenderShape() != RenderShape.MODEL) {
            renderBlockEntityContent(content, level, poseStack, bufferSource, packedLight);
            return;
        }
        // 与 renderSingleBlock 一致地取方块染色，让草方块这类带 tint 的内容物颜色正确。
        // 有世界上下文时颜色取决于生物群系，必须逐次计算；没有世界上下文（物品栏）时颜色只由方块状态决定，可缓存
        int tint;
        if (level == null || pos == null) {
            Integer cachedTint = DEFAULT_TINTS.get(content);
            if (cachedTint == null) {
                cachedTint = Minecraft.getInstance().getBlockColors().getColor(content, null, null, 0);
                DEFAULT_TINTS.put(content, cachedTint);
            }
            tint = cachedTint;
        } else {
            tint = Minecraft.getInstance().getBlockColors().getColor(content, level, pos, 0);
        }
        float red = (tint >> 16 & 0xFF) / 255.0F;
        float green = (tint >> 8 & 0xFF) / 255.0F;
        float blue = (tint & 0xFF) / 255.0F;
        ContentRenderTypes cached = contentRenderTypesOf(content, dispatcher.getBlockModel(content));
        PoseStack.Pose pose = poseStack.last();
        for (RenderType renderType : cached.types()) {
            VertexConsumer consumer = bufferSource.getBuffer(renderType);
            for (BakedQuad quad : cached.quads().get(renderType)) {
                // 与 renderModel 的 renderQuadList 一致：只有带 tint 的面才乘方块染色，其余面颜色为纯白。
                // 再乘上原版的明暗系数：shade=false 时为 1.0，shade=true 时按朝向取 0.5/0.6/0.8/1.0
                float shade = level == null ? 1.0F : level.getShade(quad.getDirection(), quad.isShade());
                float quadRed = (quad.isTinted() ? Mth.clamp(red, 0.0F, 1.0F) : 1.0F) * shade;
                float quadGreen = (quad.isTinted() ? Mth.clamp(green, 0.0F, 1.0F) : 1.0F) * shade;
                float quadBlue = (quad.isTinted() ? Mth.clamp(blue, 0.0F, 1.0F) : 1.0F) * shade;
                consumer.putBulkData(pose, quad, quadRed, quadGreen, quadBlue, 1.0F, packedLight, OverlayTexture.NO_OVERLAY, false);
            }
        }
    }

    /**
     * 内含方块的模型、渲染类型集合与逐面处理后的面列表：按方块状态缓存，并校验模型实例是否仍是当前模型。
     * 资源包或模型重载后 {@link BakedModel} 会被替换，此时校验失败、重新计算，缓存自然失效。
     */
    private static ContentRenderTypes contentRenderTypesOf(BlockState content, BakedModel model) {
        ContentRenderTypes cached = CONTENT_RENDER_TYPES.get(content);
        if (cached != null && cached.model() == model) {
            return cached;
        }
        // 固定种子，使带权重/多部件的模型每次选出的渲染类型一致
        RENDER_TYPE_RANDOM.setSeed(42L);
        ChunkRenderTypeSet types = model.getRenderTypes(content, RENDER_TYPE_RANDOM, ModelData.EMPTY);
        Map<RenderType, List<BakedQuad>> quads = new HashMap<>();
        for (RenderType renderType : types) {
            quads.put(renderType, collectQuads(content, model, renderType));
        }
        ContentRenderTypes computed = new ContentRenderTypes(model, types, Map.copyOf(quads));
        CONTENT_RENDER_TYPES.put(content, computed);
        return computed;
    }

    /**
     * 取该渲染类型下某个方块状态的全部面，顺序与 {@link ModelBlockRenderer#renderModel} 一致：
     * 先六个朝向，再无朝向。
     */
    private static List<BakedQuad> collectQuads(BlockState content, BakedModel model, RenderType renderType) {
        List<BakedQuad> quads = new ArrayList<>();
        RandomSource random = RandomSource.create(42L);
        for (Direction direction : Direction.values()) {
            random.setSeed(42L);
            quads.addAll(model.getQuads(content, direction, random, ModelData.EMPTY, renderType));
        }
        random.setSeed(42L);
        quads.addAll(model.getQuads(content, null, random, ModelData.EMPTY, renderType));
        return List.copyOf(quads);
    }

    /**
     * 头颅、箱子、告示牌、床这类方块没有方块模型，外观完全由方块实体渲染器绘制
     * （渲染形状为 {@link RenderShape#INVISIBLE} 或 {@link RenderShape#ENTITYBLOCK_ANIMATED}）。
     * 这里按内含方块状态临时构造一个方块实体，交给原版渲染器绘制，内含物才不会是一片空白。
     * 只处理非 MODEL 形状：MODEL 形状的方块已有模型，再叠加方块实体渲染器会重复绘制，
     * 甚至把信标光束这类跨方块的效果画进框架里。
     */
    private static void renderBlockEntityContent(BlockState content, @Nullable Level level,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (CONTENT_RENDER_FAILURES.contains(content)) {
            return;
        }
        BlockEntity blockEntity = contentBlockEntityOf(content);
        if (blockEntity == null) {
            return;
        }
        BlockEntityRenderer<BlockEntity> renderer;
        try {
            renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
        } catch (Throwable ignored) {
            CONTENT_RENDER_FAILURES.add(content);
            return;
        }
        if (renderer == null) {
            return;
        }
        // 渲染器需要世界上下文（燃烧室系渲染器还会拿方块实体的哈希做动画相位），
        // 但缓存的临时方块实体不能长期持有世界引用，否则退出存档后整个客户端世界无法释放，
        // 因此只在绘制期间挂上世界，画完立即摘掉
        blockEntity.setLevel(level);
        try {
            // 内含物没有真正的动画状态，部分进度统一取 0
            renderer.render(blockEntity, 0.0F, poseStack, bufferSource, packedLight, OverlayTexture.NO_OVERLAY);
        } catch (Throwable ignored) {
            // 部分方块实体渲染器会直接访问 blockEntity.getLevel()，物品渲染（level 为 null）时可能抛空指针；
            // 第三方渲染器也可能因版本不匹配抛 LinkageError。这里兜住并记为失败，避免每帧刷异常或反复半截绘制
            CONTENT_RENDER_FAILURES.add(content);
        } finally {
            blockEntity.setLevel(null);
        }
    }

    /**
     * 内含方块对应的临时方块实体，按方块状态复用同一个实例。
     *
     * <p>每次绘制都新建实例的话，它的 identity hash 每帧都不一样，而 Create 的燃烧室系渲染器
     * （烈焰人、雪傀儡冷冻室）把该哈希当作动画的相位偏移，逐帧变化的相位会让浮动变成高频抖动，
     * 看起来就像动画被加速。复用实例后相位与普通方块一样固定，动画回到正常速度。
     */
    @Nullable
    private static BlockEntity contentBlockEntityOf(BlockState content) {
        if (CONTENT_BLOCK_ENTITIES.containsKey(content)) {
            return CONTENT_BLOCK_ENTITIES.get(content);
        }
        BlockEntity blockEntity = null;
        try {
            BlockEntityType<?> type = blockEntityTypeOf(content);
            if (type != null) {
                // 方块实体构造函数来自第三方模组，可能在构造时注册渲染资源或写静态表，存在抛异常的可能；
                // 兜住后按“无方块实体”缓存，避免每帧重复构造、也避免把客户端带崩
                blockEntity = type.create(BlockPos.ZERO, content);
            }
        } catch (Throwable ignored) {
            blockEntity = null;
        }
        CONTENT_BLOCK_ENTITIES.put(content, blockEntity);
        return blockEntity;
    }

    /** 查找方块对应的方块实体类型，结果按方块缓存，避免每帧遍历注册表 */
    @Nullable
    private static BlockEntityType<?> blockEntityTypeOf(BlockState content) {
        Block block = content.getBlock();
        if (BLOCK_ENTITY_TYPES.containsKey(block)) {
            return BLOCK_ENTITY_TYPES.get(block);
        }
        BlockEntityType<?> found = null;
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            if (type.isValid(content)) {
                found = type;
                break;
            }
        }
        BLOCK_ENTITY_TYPES.put(block, found);
        return found;
    }

    /**
     * 烈焰人燃烧室的方块模型（blaze_cage.obj）只包含铁笼本体，其中的烈焰人由方块实体渲染器单独绘制。
     * 因此作为内容物时也要补上这一层，否则只会看到一个空笼子。
     *
     * <p>复用燃烧室方块形状的其它方块（如 Fluid Logistics 的雪傀儡冷冻室）也是同样的结构：
     * 铁笼来自方块模型，里面的生物由它自己的方块实体渲染器绘制。这类方块不能套用烈焰人的绘制，
     * 否则会把雪傀儡画成烈焰人，改为交给通用方块实体渲染处理。
     */
    private static void renderBurnerContent(BlockState content, @Nullable Level level,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int seed) {
        if (!(content.getBlock() instanceof BlazeBurnerBlock)) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(content.getBlock());
        boolean isCreateBurner = id != null && id.getNamespace().equals("create")
                && id.getPath().equals("blaze_burner");
        if (!isCreateBurner) {
            // 没有方块模型的同类方块已经在 renderContentBlock 里走过方块实体渲染，避免重复绘制
            if (content.getRenderShape() == RenderShape.MODEL) {
                renderBlockEntityContent(content, level, poseStack, bufferSource, packedLight);
            }
            return;
        }
        BlazeBurnerBlock.HeatLevel heatLevel = BlazeBurnerBlock.getHeatLevelOf(content);
        if (heatLevel == BlazeBurnerBlock.HeatLevel.NONE) {
            return;
        }
        // 直接复用 Create 自己的绘制逻辑，SMOULDERING 对应 BLAZE_INERT（蜷缩的烈焰人）模型
        BlazeBurnerRenderer.renderShared(poseStack, null, bufferSource, level, content, heatLevel, 0.0F, 0.0F,
                heatLevel.isAtLeast(BlazeBurnerBlock.HeatLevel.FADING), false, null, seed);
    }

    /**
     * 把燃烧室系内含物的朝向归到方块默认朝向，使外观相对框架恒定。
     *
     * <p>烈焰人燃烧室在这里固定按角度 0 绘制（{@code renderShared} 的水平角参数写死为 0），
     * 与状态无关；而雪傀儡冷冻室这类子类走方块实体渲染，其头部角度在方块实体构造时取自
     * 方块状态的 {@code FACING}（{@code (horizontalAngle(FACING) + 180) % 360}）。
     * 物品插入框架时状态里带着玩家当时的朝向，冷冻室因此会“记住”插入方向、相对框架的朝向不固定。
     * 这里统一改回默认朝向：默认 NORTH 对应的角度恰好是 0，与烈焰人的固定角度一致，
     * 两类内容物都以同一角度相对框架固定。默认朝向对冷冻室这种没有 facing 变体模型的方块
     * 不会改变铁笼本身的外观，只影响内部生物的朝向。
     *
     * <p>只在渲染时归一，不改写存档里的状态，因此旧存档中已经存下朝向的内含物也能立即纠正。
     */
    private static BlockState constantOrientation(BlockState content) {
        if (!(content.getBlock() instanceof BlazeBurnerBlock)
                || !content.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return content;
        }
        Direction defaultFacing = content.getBlock().defaultBlockState()
                .getValue(HorizontalDirectionalBlock.FACING);
        if (content.getValue(HorizontalDirectionalBlock.FACING) == defaultFacing) {
            return content;
        }
        return content.setValue(HorizontalDirectionalBlock.FACING, defaultFacing);
    }
}