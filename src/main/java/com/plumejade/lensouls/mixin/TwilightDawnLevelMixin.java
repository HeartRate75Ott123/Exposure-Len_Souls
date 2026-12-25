package com.plumejade.lensouls.mixin;

import com.plumejade.lensouls.jicanggui.arena.TwilightDawnSavedData;
import com.plumejade.lensouls.wenjing.mirage.Mirage;
import com.plumejade.lensouls.wenjing.mirage.MirageDaylight;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 暮色森林「黎明重燃」昼夜解封 Mixin：
 * <ul>
 *   <li>当暮色维度已重燃黎明（或处于 OUTRO 升空日出演出期）时，覆写 {@code getTimeOfDay(float)} 使用标准
 *       24000 tick 日周期公式，摆脱 {@code twilight_forest_type.json} 中 {@code fixed_time: 13000} 的锁死；</li>
 *   <li>原版 {@code Level#updateSkyBrightness()} 直接调用 {@code getTimeOfDay(1.0F)}，自动产出真实
 *       {@code skyDarken}（白天 {@code skyDarken = 0} 阳光明媚不刷普通敌对怪，夜晚正常刷怪）；</li>
 *   <li>同步解除 {@code isDay()} / {@code isNight()} 中对 {@code hasFixedTime()} 的写死拦截。</li>
 * </ul>
 */
@Mixin(Level.class)
public abstract class TwilightDawnLevelMixin {

    @Shadow
    private int skyDarken;

    public float getTimeOfDay(float partialTick) {
        Level self = (Level) (Object) this;
        if (self.isClientSide && Mirage.in(self)) {
            return TwilightDawnSavedData.computeVanillaTimeOfDay(MirageDaylight.CLIENT.time(partialTick));
        }
        float dynamic = TwilightDawnSavedData.resolveDynamicTimeOfDayOrNaN(self, partialTick);
        if (!Float.isNaN(dynamic)) {
            return dynamic;
        }
        return self.dimensionType().timeOfDay(self.dayTime());
    }

    @Inject(method = "isDay", at = @At("HEAD"), cancellable = true)
    private void lensouls$twilightDynamicIsDay(CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        if (TwilightDawnSavedData.isDynamicTimeActive(self)) {
            cir.setReturnValue(this.skyDarken < 4);
        }
    }

    @Inject(method = "isNight", at = @At("HEAD"), cancellable = true)
    private void lensouls$twilightDynamicIsNight(CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        if (TwilightDawnSavedData.isDynamicTimeActive(self)) {
            cir.setReturnValue(this.skyDarken >= 4);
        }
    }
}
