package io.github.gtnhshell.kernel.execution.operator;

import net.minecraft.world.World;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.identity.MachineJson;

/**
 * 列出某个控制台的全部绑定：一次读表就完事，永远在第一次推进时就结束。
 *
 * <p>
 * 输出带 id 与名字两样：id 是寻址依据，名字是现算给人看与给 AI 认的标签。
 * 名字按当前配方表、结构与有效配方供电档位现算，另外附带原始显示名与原始能源仓档位；
 * 机器升级、换仓或切换模式之后这里看到的字段都会跟着变。
 *
 * <p>
 * 它代表「纯读、单 tick 内可完成」这一类操作器，其余操作器（等待机器加工、搬运物品）
 * 按同一接口写，区别只是会多次返回 CONTINUE 或 WAITING。
 */
public final class ListBindingsOperator extends BaseOperator {

    /** 目标控制台令牌，每次推进都按令牌现查，不缓存实例。 */
    private final String consoleId;

    /**
     * 构造。
     *
     * @param consoleId 控制台令牌
     */
    public ListBindingsOperator(String consoleId) {
        this.consoleId = consoleId;
    }

    @Override
    public Outcome step() {
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            failureCode = "console_not_loaded";
            return Outcome.FAILED;
        }
        World world = console.getWorldObj();
        if (world == null) {
            failureCode = "console_not_loaded";
            return Outcome.FAILED;
        }
        JsonObject root = new JsonObject();
        root.addProperty("state", "done");
        root.addProperty("console", console.consoleId());
        root.addProperty("dim", world.provider.dimensionId);
        root.addProperty("x", console.xCoord);
        root.addProperty("y", console.yCoord);
        root.addProperty("z", console.zCoord);
        root.addProperty(
            "revision",
            console.bindings()
                .version());
        JsonArray bindings = new JsonArray();
        for (NamedBinding binding : console.namedBindings()) {
            JsonObject item = new JsonObject();
            item.addProperty("id", binding.id());
            item.addProperty("name", binding.name());
            MachineJson.put(item, binding.identity());
            if (legacyNamed(binding.identity()) && binding.nameKey() != null
                && !binding.nameKey()
                    .isEmpty()) {
                item.addProperty("nameKey", binding.nameKey());
            }
            item.addProperty("dim", binding.dim());
            item.addProperty("x", binding.x());
            item.addProperty("y", binding.y());
            item.addProperty("z", binding.z());
            bindings.add(item);
        }
        root.addProperty("count", bindings.size());
        root.add("bindings", bindings);
        payload = root.toString();
        return Outcome.DONE;
    }

    /** 非机器方块仍按原始显示名命名，保留旧翻译键给桥做本地化；按配方表命名的机器不带。 */
    private static boolean legacyNamed(BlockIdentity identity) {
        return identity.recipeMap() == null && !identity.multiblock()
            && "none".equals(identity.tier())
            && identity.machineType() != null
            && identity.machineType()
                .equals(identity.displayName());
    }

}
