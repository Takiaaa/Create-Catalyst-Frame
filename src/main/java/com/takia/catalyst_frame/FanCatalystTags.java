package com.takia.catalyst_frame;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import javax.annotation.Nullable;

import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingTypeRegistry;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * 鼓风机触媒探测：直接运行各个已注册 {@link FanProcessingType} 的 {@code isValidAt}，
 * 记录判定过程中实际查询过的标签与方块，从而不再依赖 {@code fan_processing_catalysts/xxx} 的命名约定。
 *
 * <p>探测位置固定在世界外（{@link Level#getMinBuildHeight()} 之下），并通过 {@code Level} 的 Mixin
 * 把该位置“伪装”成待判定的方块：判定逻辑读到的方块状态、流体状态就是框架内含物，
 * 方块实体则为空。因此像雪傀儡冷冻室这种直接按方块比对、完全不查标签的处理类型，
 * 判定会返回真，框架内含物只要与之一致即视为命中。
 *
 * <p>探测期间 {@code Holder.Reference#is} 的 Mixin 会记录被查询的标签，
 * {@code BlockEntry#has} 的 Mixin 会记录被成功比对的方块。
 */
public final class FanCatalystTags {
    private static final Object LOCK = new Object();
    private static final AtomicInteger PROBING = new AtomicInteger();
    private static final ThreadLocal<Set<TagKey<?>>> CAPTURE = new ThreadLocal<>();
    private static final ThreadLocal<Set<Block>> CAPTURE_BLOCKS = new ThreadLocal<>();
    private static final ThreadLocal<Probe> PROBE = new ThreadLocal<>();

    private static volatile boolean discovered;
    private static volatile Map<FanProcessingType, Set<TagKey<?>>> tagsByType = Map.of();

    /**
     * 方块状态到命中类型的缓存，只在标签重载（{@link #invalidate()}）时清空。
     * 键只有方块状态，不区分维度：探测是在某个维度里首次遇到该方块时执行的，
     * 之后的结果会被其它维度直接复用。标签与配方本身与维度无关，因此对绝大多数类型没有影响；
     * 但若某个处理类型的 {@code isValidAt} 依赖维度相关状态（生物群系、维度类型、世界种子等），
     * 它在别的维度里可能得到与首次探测不同的结论。这属于已知边界，出现时需要把维度并入缓存键。
     */
    private static volatile Map<BlockState, List<FanProcessingType>> typesByState = Map.of();
    private static volatile int generation;

    private FanCatalystTags() {
    }

    /** 探测期间用于替换探测位置方块/流体状态的数据 */
    public record Probe(BlockState state, FluidState fluidState, BlockPos pos) {
    }

    /** 标签代次：每次标签重载后递增，用于让已缓存的框架重新解析处理类型 */
    public static int generation() {
        return generation;
    }

    /** 标签重载后调用：丢弃探测结果，下次解析时重新探测 */
    public static void invalidate() {
        synchronized (LOCK) {
            tagsByType = Map.of();
            typesByState = Map.of();
            discovered = false;
            generation++;
        }
    }

    /** 当前是否有线程正在探测，供 Mixin 与判定逻辑做低成本判断 */
    public static boolean isProbing() {
        return PROBING.get() > 0;
    }

    /** 当前线程正在使用的探测伪装，供 {@code Level} 的 Mixin 读取 */
    @Nullable
    public static Probe probe() {
        return PROBE.get();
    }

    /** 由 {@code Holder.Reference#is} 的 Mixin 调用：探测期间记录被查询的标签 */
    public static void record(TagKey<?> tag) {
        if (!isProbing()) {
            return;
        }
        Set<TagKey<?>> capture = CAPTURE.get();
        if (capture != null) {
            capture.add(tag);
        }
    }

    /** 由 {@code BlockEntry#has} 的 Mixin 调用：探测期间记录被成功比对的方块 */
    public static void recordBlock(Block block) {
        if (!isProbing()) {
            return;
        }
        Set<Block> capture = CAPTURE_BLOCKS.get();
        if (capture != null) {
            capture.add(block);
        }
    }

    /** 一次性探测所有处理类型的触媒标签，重复调用无额外开销 */
    public static void discover(Level level, BlockPos near) {
        // 已处于探测中说明判定逻辑反过来触发了本方法，直接跳过避免递归
        if (discovered || isProbing()) {
            return;
        }
        synchronized (LOCK) {
            if (discovered) {
                return;
            }
            Map<FanProcessingType, Set<TagKey<?>>> foundTags = new IdentityHashMap<>();
            BlockPos probePos = new BlockPos(near.getX(), level.getMinBuildHeight() - 1, near.getZ());
            PROBING.incrementAndGet();
            try {
                for (FanProcessingType type : FanProcessingTypeRegistry.getSortedTypesView()) {
                    Set<TagKey<?>> tags = new HashSet<>();
                    CAPTURE.set(tags);
                    try {
                        type.isValidAt(level, probePos);
                    } catch (Throwable ignored) {
                        // 第三方实现的判定逻辑可能依赖真实方块，探测失败时按“无标签”处理。
                        // 这里必须兜住 Throwable：模组版本不匹配时最常见的是 LinkageError/NoSuchMethodError，
                        // 它们不是 Exception，漏掉会直接把游戏带崩
                    } finally {
                        CAPTURE.remove();
                    }
                    foundTags.put(type, tags);
                }
            } finally {
                PROBING.decrementAndGet();
            }
            tagsByType = Map.copyOf(foundTags);
            discovered = true;
        }
    }

    /**
     * 以“探测位置就是该方块”为条件运行每个处理类型的判定，返回全部命中的类型。
     * 命中包括判定返回真，以及判定逻辑内部通过 {@code BlockEntry#has} 成功比对了该方块
     * （后者对应雪傀儡冷冻室这类还额外要求方块实体的特殊触媒）。
     *
     * <p>后一种判定是保守的近似：探测位置既没有方块实体，也没有容器内容与朝向等真实信息，
     * 只要判定逻辑比对到该方块，就认为它在真实世界里也成立。因此这里存在两类已知的假阳性：
     * <ul>
     *   <li>类型在比对到方块后还要求某个“真实方块未必满足”的附加条件（容器为空、方块实体缺失、
     *       能量或朝向不匹配），这些条件在探测中无法成立，却仍被计为命中；</li>
     *   <li>类型把方块比对写在排除分支里（比对成功反而返回 false），此时比对记录同样会被当作命中。</li>
     * </ul>
     * 已知的“带热量属性但未激活”的方块（空的烈焰人燃烧室变体）由 {@code inert} 单独排除。
     * 第三方类型如果出现误判，需要在这里补充对应的排除条件，而不是放宽整段近似。
     */
    public static List<FanProcessingType> probeBlock(Level level, BlockPos near, BlockState state) {
        List<FanProcessingType> cached = typesByState.get(state);
        if (cached != null) {
            return cached;
        }
        if (isProbing()) {
            return List.of();
        }
        BlockPos probePos = new BlockPos(near.getX(), level.getMinBuildHeight() - 1, near.getZ());
        // 带热量属性且处于 NONE 的方块（如空的雪傀儡冷冻室）在真实世界里没有方块实体，
        // 判定逻辑的方块比对能过、方块实体检查却会失败；探测拿不到方块实体，
        // 因此这里直接用热量属性判定“未激活”，避免把空的冷冻室当成触媒
        boolean inert = state.hasProperty(BlazeBurnerBlock.HEAT_LEVEL)
                && state.getValue(BlazeBurnerBlock.HEAT_LEVEL) == BlazeBurnerBlock.HeatLevel.NONE;
        List<FanProcessingType> result = new ArrayList<>();
        for (FanProcessingType type : FanProcessingTypeRegistry.getSortedTypesView()) {
            Set<Block> blocks = new HashSet<>();
            boolean valid;
            PROBING.incrementAndGet();
            PROBE.set(new Probe(state, state.getFluidState(), probePos));
            CAPTURE_BLOCKS.set(blocks);
            try {
                valid = type.isValidAt(level, probePos);
            } catch (Throwable ignored) {
                // 同 discover：兜住 Throwable，避免第三方判定逻辑抛 LinkageError 等非 Exception 时崩溃
                valid = false;
            } finally {
                PROBE.remove();
                CAPTURE_BLOCKS.remove();
                PROBING.decrementAndGet();
            }
            if (valid || (!inert && !blocks.isEmpty())) {
                result.add(type);
            }
        }
        List<FanProcessingType> types = List.copyOf(result);
        synchronized (LOCK) {
            Map<BlockState, List<FanProcessingType>> copy = new IdentityHashMap<>(typesByState);
            copy.put(state, types);
            typesByState = Map.copyOf(copy);
        }
        return types;
    }

    /**
     * 按处理类型优先级（与 Create 的 {@code FanProcessingType.getAt} 一致）列出所有命中标签的类型，
     * 因此同时具备多个触媒标签的方块会得到全部对应的处理类型。
     */
    public static List<FanProcessingType> findTypes(List<? extends TagKey<?>> tags) {
        Map<FanProcessingType, Set<TagKey<?>>> map = tagsByType;
        if (map.isEmpty() || tags.isEmpty()) {
            return List.of();
        }
        List<FanProcessingType> result = new ArrayList<>();
        for (FanProcessingType type : FanProcessingTypeRegistry.getSortedTypesView()) {
            Set<TagKey<?>> typeTags = map.get(type);
            if (typeTags == null || typeTags.isEmpty()) {
                continue;
            }
            for (TagKey<?> tag : tags) {
                if (typeTags.contains(tag)) {
                    result.add(type);
                    break;
                }
            }
        }
        return result;
    }

    /** 单个处理类型的便捷查询：取优先级最高的命中类型 */
    @Nullable
    public static FanProcessingType findType(List<? extends TagKey<?>> tags) {
        List<FanProcessingType> types = findTypes(tags);
        return types.isEmpty() ? null : types.get(0);
    }
}