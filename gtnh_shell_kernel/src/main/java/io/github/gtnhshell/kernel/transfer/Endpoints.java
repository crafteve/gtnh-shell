package io.github.gtnhshell.kernel.transfer;

import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 按 id 造端点：保留字 ae 给 ME 网络，其它值去绑定表里找。
 *
 * <p>
 * 只负责「认得出、造得出」，不负责校验移动是否合法——那在规划层做，失败码也更清楚。
 */
public final class Endpoints {

    private Endpoints() {}

    /**
     * 造一个端点。
     *
     * @param id      绑定 id 或 ae
     * @param console 控制台
     * @return 端点；id 既不是 ae 也不在绑定表里时为 null
     */
    public static IEndpoint of(String id, TileConsole console) {
        if (id == null || id.isEmpty() || console == null) {
            return null;
        }
        if (AeEndpoint.ID.equals(id)) {
            return new AeEndpoint(console.grid());
        }
        for (NamedBinding binding : console.namedBindings()) {
            if (binding.id()
                .equals(id)) {
                return new BlockEndpoint(console, binding);
            }
        }
        return null;
    }
}
