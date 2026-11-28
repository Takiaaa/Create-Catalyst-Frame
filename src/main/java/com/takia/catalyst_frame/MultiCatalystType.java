package com.takia.catalyst_frame;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 由同一个触媒方块同时命中的多个处理类型组合成的合成类型。
 *
 * <p>Create 的气流每处只保存一个 {@link FanProcessingType}，无法表达“一个方块兼具多种触媒”。
 * 这里把命中类型打包成一个仍满足接口约定的对象，气流段依旧只持有它：
 * 加工物品时按优先级依次尝试各个类型，谁有对应配方就用谁；影响实体时则全部生效，
 * 因此框架里的方块会同时具备它命中的全部触媒功能。
 */
public final class MultiCatalystType implements FanProcessingType {
    /**
     * 最多同时生效的触媒数量。多触媒会让每件物品的判定与配方查询按数量成倍增加
     * （{@code canProcess} 内部是一次配方表查询），因此只保留优先级最高的前若干个，
     * 其余命中类型直接忽略。
     */
    public static final int MAX_TYPES = 4;

    /**
     * 选择结果的缓存有效期（tick）。配方表被替换（数据包重载）时会立刻失效，
     * 这里只兜住“配方没变但判定结果可能随世界状态变化”的情况。
     */
    private static final int CACHE_TTL_TICKS = 20;

    /** 单个合成类型的缓存条目上限，按最久未用淘汰，避免不同物品无限累积 */
    private static final int CACHE_MAX_ENTRIES = 32;

    private final List<FanProcessingType> types;

    /**
     * 物品到选择结果的短期缓存。
     * 键只用 {@link Item}（不可变、可安全作为哈希键），命中时再逐次比对组件，
     * 因此同一物品的带组件变体不会被错误地当成同一个。
     *
     * <p>配方表校验用的是实例身份而非内容：服务端的 {@code getRecipeManager()} 返回整台服务器共享的
     * 同一个实例（{@code ServerLevel} 直接转发给 {@code MinecraftServer}），所以它只能识别数据包重载，
     * 并不能区分维度。缓存之所以不会跨维度串味，是因为本类实例由单个框架方块实体在
     * {@code refreshProcessingType} 里创建并持有，永远只在它所属的那个 {@link Level} 上被判定；
     * 方块实体不会换维度，缓存自然也不会。若以后出现跨维度复用的用法，需要在这里补维度校验。
     */
    private final Map<Item, CachedSelection> selectionCache =
            new LinkedHashMap<>(CACHE_MAX_ENTRIES, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Item, CachedSelection> eldest) {
                    return size() > CACHE_MAX_ENTRIES;
                }
            };

    /**
     * @param stack        判定时用的物品快照，仅用于比对组件，不会被修改
     * @param recipeManager 计算时的配方表实例，实例被替换即说明配方已重载
     * @param expiresAt    失效的 tick
     * @param type         选中的类型，null 表示当前没有任何类型能加工它
     */
    private record CachedSelection(ItemStack stack, Object recipeManager, long expiresAt,
            @Nullable FanProcessingType type) {
    }

    public MultiCatalystType(List<FanProcessingType> types) {
        this.types = limit(types);
    }

    /** 截取优先级最高的前 {@link #MAX_TYPES} 个类型，超出的部分忽略 */
    public static List<FanProcessingType> limit(List<FanProcessingType> types) {
        if (types.size() <= MAX_TYPES) {
            return List.copyOf(types);
        }
        return List.copyOf(types.subList(0, MAX_TYPES));
    }

    public List<FanProcessingType> types() {
        return this.types;
    }

    /** 优先级最高的类型，用于粒子等只能表现一种效果的场景 */
    public FanProcessingType primary() {
        return this.types.get(0);
    }

    /**
     * 第一个能加工该物品的类型，都不行时返回 null。
     *
     * <p>气流对悬浮的物品实体每个 tick 都会调用一次 {@link #canProcess}，
     * 而每个类型的 {@code canProcess} 内部都是一次配方表遍历，多触媒时开销按数量成倍放大。
     * 因此按物品缓存短期结果：命中时只做一次哈希查找与组件比对，配方重载后自动失效。
     */
    @Nullable
    public FanProcessingType select(ItemStack stack, Level level) {
        Object recipeManager = level.getRecipeManager();
        long now = level.getGameTime();
        CachedSelection cached = this.selectionCache.get(stack.getItem());
        if (cached != null && cached.recipeManager() == recipeManager && now < cached.expiresAt()
                && ItemStack.isSameItemSameComponents(cached.stack(), stack)) {
            return cached.type();
        }
        FanProcessingType selected = null;
        for (FanProcessingType type : this.types) {
            if (type.canProcess(stack, level)) {
                selected = type;
                break;
            }
        }
        this.selectionCache.put(stack.getItem(),
                new CachedSelection(stack.copyWithCount(1), recipeManager, now + CACHE_TTL_TICKS, selected));
        return selected;
    }

    /** 合成类型只由框架主动返回，不会被放到世界位置上判定 */
    @Override
    public boolean isValidAt(Level level, BlockPos pos) {
        return false;
    }

    @Override
    public int getPriority() {
        return primary().getPriority();
    }

    @Override
    public boolean canProcess(ItemStack stack, Level level) {
        return select(stack, level) != null;
    }

    @Override
    @Nullable
    public List<ItemStack> process(ItemStack stack, Level level) {
        FanProcessingType type = select(stack, level);
        return type == null ? null : type.process(stack, level);
    }

    /**
     * 粒子与气流外观只能表现一种触媒，统一取优先级最高的 {@link #primary()}，
     * 与实体效果的多重生效不一致：视觉上是单色，实际作用是叠加的。
     */
    @Override
    public void spawnProcessingParticles(Level level, Vec3 pos) {
        primary().spawnProcessingParticles(level, pos);
    }

    @Override
    public void morphAirFlow(AirFlowParticleAccess particleAccess, RandomSource random) {
        primary().morphAirFlow(particleAccess, random);
    }

    /**
     * 气流对范围内的每个实体每个 tick 都会调用一次，这里把全部命中类型逐个作用一遍，
     * 因此实体效果按命中数量叠加，而不是只取优先级最高的那个：
     * 两种触媒都作用于实体时（例如都点燃、都施加某种状态），实体会同时吃到多份。
     *
     * <p>叠加与“能否加工”是两条独立路径：Create 对非物品实体不做配方判定，
     * 因此即便某个类型没有对应物品配方，它对实体的效果依然生效。
     * 这也意味着叠加次数直接等于 {@link #types} 的长度（已由 {@link #MAX_TYPES} 封顶），
     * 不会因为物品不同而改变。
     */
    @Override
    public void affectEntity(Entity entity, Level level) {
        for (FanProcessingType type : this.types) {
            type.affectEntity(entity, level);
        }
    }

    @Override
    public String toString() {
        return "MultiCatalystType" + this.types;
    }
}