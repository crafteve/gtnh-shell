package io.github.gtnhshell.kernel.identity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.logic.ProcessingLogic;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

/**
 * 只读地重算一台多方块在配方侧的供电档位。
 *
 * <p>
 * 不直接调 GT 的 {@code getAverageInputVoltage}、{@code getMaxInputAmps} 或
 * {@code getExoticAndNormalEnergyHatchList}：它们会通过 {@code validMTEList} /
 * {@code filterValidMTEs} 把失效仓从机器列表里删掉。探针和绑定列表只该看，不许改机器，
 * 所以这里按字节码复算同一套口径：
 *
 * <ul>
 * <li>{@code MTEMultiBlockBase} 只算普通能源仓 {@code mEnergyHatches}；</li>
 * <li>{@code MTEExtendedPowerMultiBlockBase} 才把特殊仓 {@code mExoticEnergyHatches} 一起算进来；</li>
 * <li>只有一个普通能源仓且没有特殊仓、也不是调试供电时，电流按 1A 特例；
 * 其余按每个计入仓的 {@code maxWorkingAmperesIn()} 求和；</li>
 * <li>电压按计入仓的输入电压算术平均（GT 自己的口径，不是升压）；</li>
 * <li>有效档位见 {@link RecipeVoltage}：可用电压乘电流，再受每配方档位上限约束。</li>
 * </ul>
 *
 * <p>
 * 子类若重写了供电汇总或处理逻辑供电方法，不在已知口径内，档位一律报 unknown，绝不硬套。
 */
public final class MachinePower {

    /** 没有可用的能源输入仓。 */
    public static final String NONE = "none";

    /** 读不到或口径未知。 */
    public static final String UNKNOWN = "unknown";

    private MachinePower() {}

    /**
     * 供电读数。
     *
     * @param tier             有效配方供电档位名，如 EV；没有可计入的仓时为 none，口径未知时为 unknown
     * @param energyHatchTiers 原始能源输入仓档位名列表，按仓逐个列出
     */
    public record Reading(String tier, List<String> energyHatchTiers) {

        /** 固化列表，读侧共享。 */
        public Reading {
            energyHatchTiers = energyHatchTiers == null ? List.of() : List.copyOf(energyHatchTiers);
        }
    }

    /** 已读出的一个有效仓。 */
    private record Supply(long voltage, long amperes) {}

    /** 机器类实际走的供电口径。 */
    private enum Path {
        /** 只算普通能源仓。 */
        MULTI,
        /** 普通仓加特殊仓。 */
        EXTENDED,
        /** 被未知子类重写了供电方法。 */
        UNKNOWN
    }

    /**
     * 读一台多方块的供电档位。
     *
     * @param machine 多方块控制器
     * @return 读数；绝不修改机器列表
     */
    public static Reading of(MTEMultiBlockBase machine) {
        List<String> rawTiers = new ArrayList<>();
        List<MTEHatch> normal = validNormalHatches(machine, rawTiers);
        List<MTEHatch> exotic = validExoticHatches(machine, rawTiers);
        Path path = pathOf(machine.getClass());
        if (path == Path.UNKNOWN) {
            return new Reading(UNKNOWN, rawTiers);
        }
        List<MTEHatch> counted = new ArrayList<>();
        if (path == Path.EXTENDED) {
            counted.addAll(exotic);
        }
        counted.addAll(normal);
        if (counted.isEmpty()) {
            return new Reading(NONE, rawTiers);
        }
        long voltageSum = 0L;
        long amperageSum = 0L;
        for (MTEHatch hatch : counted) {
            Long voltage = voltageOf(hatch);
            Long amperes = amperageOf(hatch);
            Supply supply = voltage == null || amperes == null ? null : new Supply(voltage, amperes);
            if (supply == null) {
                return new Reading(UNKNOWN, rawTiers);
            }
            voltageSum += supply.voltage();
            amperageSum += supply.amperes();
        }
        Integer maxTierSkips = maxTierSkipsOf(machine);
        if (maxTierSkips == null) {
            return new Reading(UNKNOWN, rawTiers);
        }
        long averageVoltage = voltageSum / counted.size();
        boolean oneOrdinaryHatch = !machine.isDebugEnergyPresent() && rawSize(machine.mEnergyHatches) == 1
            && rawSize(machine.getExoticEnergyHatches()) == 0;
        long amperage = oneOrdinaryHatch ? 1L : amperageSum;
        String tier = RecipeVoltage.effectiveTier(averageVoltage, amperage, maxTierSkips);
        return new Reading(tier, rawTiers);
    }

    /** 读取普通能源仓里的有效仓，并把每个有效仓的原始档位追加到列表。 */
    private static List<MTEHatch> validNormalHatches(MTEMultiBlockBase machine, List<String> rawTiers) {
        List<MTEHatch> valid = new ArrayList<>();
        if (machine.mEnergyHatches == null) {
            return valid;
        }
        for (MTEHatchEnergy hatch : machine.mEnergyHatches) {
            if (hatch != null && hatch.isValid()) {
                valid.add(hatch);
                rawTiers.add(tierOf(hatch));
            }
        }
        return valid;
    }

    /** 读取特殊能源仓里的有效仓，并把每个有效仓的原始档位追加到列表。 */
    private static List<MTEHatch> validExoticHatches(MTEMultiBlockBase machine, List<String> rawTiers) {
        List<MTEHatch> valid = new ArrayList<>();
        List<MTEHatch> exotic = machine.getExoticEnergyHatches();
        if (exotic == null) {
            return valid;
        }
        for (MTEHatch hatch : exotic) {
            if (hatch != null && hatch.isValid()) {
                valid.add(hatch);
                rawTiers.add(tierOf(hatch));
            }
        }
        return valid;
    }

    /** 单个有效仓的输入电压与输入档位名，读不到就给 unknown。 */
    private static String tierOf(MTEHatch hatch) {
        Long voltage = voltageOf(hatch);
        if (voltage == null || voltage <= 0) {
            return UNKNOWN;
        }
        return Tiers.of(RecipeVoltage.tierIndex(voltage));
    }

    /** 读一个仓的输入电压；读不到或不为正返回 null。 */
    private static Long voltageOf(MTEHatch hatch) {
        try {
            IGregTechTileEntity base = hatch.getBaseMetaTileEntity();
            if (base == null) {
                return null;
            }
            long voltage = base.getInputVoltage();
            return voltage <= 0 ? null : voltage;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 读一个仓的最大工作电流；读不到或不为正返回 null。 */
    private static Long amperageOf(MTEHatch hatch) {
        try {
            long amperes = hatch.maxWorkingAmperesIn();
            return amperes <= 0 ? null : amperes;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 原始列表长度，用来复现单仓 1A 特例的判定条件。 */
    private static int rawSize(List<?> list) {
        return list == null ? 0 : list.size();
    }

    /** 看机器类实际用的供电口径；重写了未知实现的归为 UNKNOWN。 */
    private static Path pathOf(Class<?> machineClass) {
        Class<?> setter = declaringClass(machineClass, "setProcessingLogicPower", ProcessingLogic.class);
        if (setter != MTEMultiBlockBase.class) {
            return Path.UNKNOWN;
        }
        Class<?> voltage = declaringClass(machineClass, "getAverageInputVoltage");
        Class<?> amperage = declaringClass(machineClass, "getMaxInputAmps");
        if (voltage == MTEMultiBlockBase.class && amperage == MTEMultiBlockBase.class) {
            return Path.MULTI;
        }
        if (voltage == MTEExtendedPowerMultiBlockBase.class && amperage == MTEExtendedPowerMultiBlockBase.class) {
            return Path.EXTENDED;
        }
        return Path.UNKNOWN;
    }

    /** 找无参方法实际声明在哪个类；找不到给 null。 */
    private static Class<?> declaringClass(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                Method method = current.getDeclaredMethod(name);
                return method.getDeclaringClass();
            } catch (NoSuchMethodException e) {
                current = current.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    /** 找带一个参数的方法实际声明在哪个类；找不到给 null。 */
    private static Class<?> declaringClass(Class<?> type, String name, Class<?> parameterType) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                Method method = current.getDeclaredMethod(name, parameterType);
                return method.getDeclaringClass();
            } catch (NoSuchMethodException e) {
                current = current.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    /** 读机器的 ProcessingLogic 实际配置的跨档位数；读不到给 null。 */
    private static Integer maxTierSkipsOf(MTEMultiBlockBase machine) {
        Object logic = fieldOf(machine, "processingLogic");
        Object skips = fieldOf(logic, "maxTierSkips");
        return skips instanceof Integer ? (Integer) skips : null;
    }

    /** 沿父类链读一个字段；读不到给 null。 */
    private static Object fieldOf(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}
