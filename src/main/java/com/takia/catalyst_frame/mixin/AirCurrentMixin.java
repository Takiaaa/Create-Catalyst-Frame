package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessing;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.takia.catalyst_frame.CatalystFrameBlockEntity;
import com.takia.catalyst_frame.MultiCatalystType;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

/**
 * 让鼓风机的气流在遇到触媒框架时使用框架内含物对应的处理类型，
 * 而不是直接检测框架方块自身的标签。
 *
 * <p>处理类型的判定入口是 {@code FanProcessingType#getAt}，但该方法属于接口上的静态方法。
 * 当前环境使用的 Mixin 0.8.5 明确不支持在接口上做注入：注解处理器会报
 * {@code Injector in interface is unsupported}，运行期的接口 mixin 处理器也会丢弃全部注入。
 * 因此这里改为拦截该版本 Create 中仅有的两个调用点，覆盖范围与直接注入 {@code getAt} 相同。
 */
@Mixin(AirCurrent.class)
public abstract class AirCurrentMixin {
    @Redirect(method = { "rebuild", "findAffectedHandlers" }, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;getAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;"),
            remap = false)
    private FanProcessingType catalystFrame$getProcessingType(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof CatalystFrameBlockEntity frame) {
            FanProcessingType type = frame.getProcessingType();
            if (type != null) {
                return type;
            }
        }
        return FanProcessingType.getAt(level, pos);
    }

    /**
     * 合成类型不是注册表里的实体类型，原版按 id 记录加工进度时会取不到 id，
     * 因此先挑出真正能加工该物品的子类型再交给原版逻辑。
     */
    @Redirect(method = "tickAffectedEntities", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessing;applyProcessing(Lnet/minecraft/world/entity/item/ItemEntity;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Z"),
            remap = false)
    private boolean catalystFrame$applyProcessing(ItemEntity entity, FanProcessingType type) {
        if (type instanceof MultiCatalystType multi) {
            FanProcessingType selected = multi.select(entity.getItem(), entity.level());
            return selected != null && FanProcessing.applyProcessing(entity, selected);
        }
        return FanProcessing.applyProcessing(entity, type);
    }
}