package io.github.gtnhshell.kernel.execution.operator;

import net.minecraft.world.World;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.execution.Operator;

/**
 * 列出某个控制台的全部绑定：一次读表就完事，永远在第一次推进时就结束。
 *
 * <p>
 * 输出带 id 与名字两样：id 是寻址依据，名字是现算给人看与给 AI 认的标签。
 * 名字里带机器类型与当前电压等级，所以机器升级之后这里看到的名字也会跟着变。
 *
 * <p>
 * 它代表「纯读、单 tick 内可完成」这一类操作器，其余操作器（等待机器加工、搬运物品）
 * 按同一接口写，区别只是会多次返回 CONTINUE 或 WAITING。
 */
public final class ListBindingsOperator implements Operator {

    /** 目标控制台令牌，每次推进都按令牌现查，不缓存实例。 */
    private final String consoleId;

    /** 结果文本。 */
    private String payload;

    /** 失败码。 */
    private String failureCode;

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
            if (binding.nameKey() != null && !binding.nameKey()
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

    @Override
    public String payloadJson() {
        return payload;
    }

    @Override
    public String failureCode() {
        return failureCode;
    }
}
