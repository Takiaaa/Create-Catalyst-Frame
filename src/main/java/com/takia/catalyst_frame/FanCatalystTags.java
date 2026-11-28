package com.takia.catalyst_frame;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingTypeRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;

/**
 * 鼓风机触媒标签探测：直接运行各个已注册 {@link FanProcessingType} 的 {@code isValidAt}，
 * 记录判定过程中实际查询过的标签，从而不再依赖 {@code fan_processing_catalysts/xxx} 的命名约定。
 *
 * <p>探测在 {@link Level#getMinBuildHeight()} 之下（世界外的空位置）执行，此时读到的方块是
 * {@code void_air}、流体是空流体，因此不会命中任何真实触媒；判定逻辑中一旦查询某个标签，
 * 该标签就会被 {@code Holder.Reference#is} 的 Mixin 捕获并归到对应处理类型名下。
 */
public final class FanCatalystTags {
    private static final Object LOCK = new Object();
    private static final ThreadLocal<Set<TagKey<?>>> CAPTURE = new ThreadLocal<>();

    private static volatile boolean capturing;
    private static volatile boolean discovered;
    private static volatile Map<FanProcessingType, Set<TagKey<?>>> tagsByType = Map.of();
    private static volatile int generation;

    private FanCatalystTags() {
    }

    /** 标签代次：每次标签重载后递增，用于让已缓存的框架重新解析处理类型 */
    public static int generation() {
        return generation;
    }

    /** 标签重载后调用：丢弃探测结果，下次解析时重新探测 */
    public static void invalidate() {
        synchronized (LOCK) {
            tagsByType = Map.of();
            discovered = false;
            generation++;
        }
    }

    /** 由 {@code Holder.Reference#is} 的 Mixin 调用：探测期间记录被查询的标签 */
    public static void record(TagKey<?> tag) {
        if (!capturing) {
            return;
        }
        Set<TagKey<?>> capture = CAPTURE.get();
        if (capture != null) {
            capture.add(tag);
        }
    }

    /** 一次性探测所有处理类型的触媒标签，重复调用无额外开销 */
    public static void discover(Level level, BlockPos near) {
        // CAPTURE 非空说明当前线程正处于探测中，避免判定逻辑反过来触发解析导致递归
        if (discovered || CAPTURE.get() != null) {
            return;
        }
        synchronized (LOCK) {
            if (discovered) {
                return;
            }
            Map<FanProcessingType, Set<TagKey<?>>> found = new IdentityHashMap<>();
            // 世界外坐标：方块状态恒为 void_air，流体状态恒为空流体
            BlockPos probe = new BlockPos(near.getX(), level.getMinBuildHeight() - 1, near.getZ());
            capturing = true;
            try {
                for (FanProcessingType type : FanProcessingTypeRegistry.SORTED_TYPES_VIEW) {
                    Set<TagKey<?>> tags = new HashSet<>();
                    CAPTURE.set(tags);
                    try {
                        type.isValidAt(level, probe);
                    } catch (Exception ignored) {
                        // 第三方实现的判定逻辑可能依赖真实方块，探测失败时按“无标签”处理
                    } finally {
                        CAPTURE.remove();
                    }
                    found.put(type, tags);
                }
            } finally {
                capturing = false;
            }
            tagsByType = Map.copyOf(found);
            discovered = true;
        }
    }

    /**
     * 按处理类型优先级（与 Create 的 {@code FanProcessingType.getAt} 一致）查找命中标签的类型。
     */
    @Nullable
    public static FanProcessingType findType(List<? extends TagKey<?>> tags) {
        Map<FanProcessingType, Set<TagKey<?>>> map = tagsByType;
        if (map.isEmpty() || tags.isEmpty()) {
            return null;
        }
        for (FanProcessingType type : FanProcessingTypeRegistry.SORTED_TYPES_VIEW) {
            Set<TagKey<?>> typeTags = map.get(type);
            if (typeTags == null || typeTags.isEmpty()) {
                continue;
            }
            for (TagKey<?> tag : tags) {
                if (typeTags.contains(tag)) {
                    return type;
                }
            }
        }
        return null;
    }
}