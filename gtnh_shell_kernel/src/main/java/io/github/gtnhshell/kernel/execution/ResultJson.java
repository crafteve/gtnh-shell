package io.github.gtnhshell.kernel.execution;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 结果 JSON 的标准写法，保证所有终态都带 {@code state}。
 *
 * <p>
 * 集中在唯一一处，避免每个调用点各拼一个形状。
 */
public final class ResultJson {

    /** 完成。 */
    public static final String DONE = "done";

    /** 失败。 */
    public static final String FAILED = "failed";

    /** 已完成，但我方仍在跑。 */
    public static final String RUNNING = "running";

    /** 已取消。 */
    public static final String CANCELLED = "cancelled";

    private ResultJson() {}

    /**
     * 构造一个失败结果。
     *
     * @param code 错误码
     * @return JSON 文本
     */
    public static String failure(String code) {
        JsonObject root = new JsonObject();
        root.addProperty("state", FAILED);
        root.addProperty("code", code == null ? "internal_error" : code);
        return root.toString();
    }

    /**
     * 构造一个带明细的失败结果。
     *
     * <p>
     * 明细是操作器自己拼的 JSON 对象，字段会并进信封；{@code state} 与 {@code code} 以本方法为准，
     * 明细里的同名字段会被覆盖。明细不合法时退回只有错误码的形状。
     *
     * @param code  错误码
     * @param extra 明细 JSON 文本，可为空
     * @return JSON 文本
     */
    public static String failure(String code, String extra) {
        JsonObject root = merge(extra);
        if (root == null) {
            return failure(code);
        }
        root.addProperty("state", FAILED);
        root.addProperty("code", code == null ? "internal_error" : code);
        return root.toString();
    }

    /**
     * 把操作器给的明细解析成信封底稿；明细为空或不是 JSON 对象时返回 null。
     *
     * <p>
     * 三个带明细的构造共用这一处，保证「明细不合法就退回单参数形状」只有一种写法。
     *
     * @param extra 明细 JSON 文本，可为空
     * @return 底稿；不可用时为 null
     */
    private static JsonObject merge(String extra) {
        if (extra == null || extra.isEmpty()) {
            return null;
        }
        try {
            return new JsonParser().parse(extra)
                .getAsJsonObject();
        } catch (RuntimeException error) {
            return null;
        }
    }

    /**
     * 构造一个「还在跑」的结果。
     *
     * @param jobId 工单号
     * @return JSON 文本
     */
    public static String running(String jobId) {
        JsonObject root = new JsonObject();
        root.addProperty("state", RUNNING);
        root.addProperty("job", jobId);
        return root.toString();
    }

    /**
     * 构造一个带明细的「还在跑」的结果。
     *
     * <p>
     * 明细是操作器自己拼的 JSON 对象，字段会并进信封；{@code state} 与 {@code job} 以本方法为准，
     * 明细里的同名字段会被覆盖。明细为空或不合法时退回只有工单号的形状。
     *
     * @param jobId 工单号
     * @param extra 明细 JSON 文本，可为空
     * @return JSON 文本
     */
    public static String running(String jobId, String extra) {
        JsonObject root = merge(extra);
        if (root == null) {
            return running(jobId);
        }
        root.addProperty("state", RUNNING);
        root.addProperty("job", jobId);
        return root.toString();
    }

    /**
     * 构造一个「已取消」的结果。
     *
     * @param jobId 工单号
     * @return JSON 文本
     */
    public static String cancelled(String jobId) {
        JsonObject root = new JsonObject();
        root.addProperty("state", CANCELLED);
        root.addProperty("job", jobId);
        return root.toString();
    }

    /**
     * 构造一个带明细的「已取消」的结果。
     *
     * <p>
     * 明细是操作器自己拼的 JSON 对象，字段会并进信封；{@code state} 与 {@code job} 以本方法为准，
     * 明细里的同名字段会被覆盖。明细为空或不合法时退回只有工单号的形状。
     *
     * @param jobId 工单号
     * @param extra 明细 JSON 文本，可为空
     * @return JSON 文本
     */
    public static String cancelled(String jobId, String extra) {
        JsonObject root = merge(extra);
        if (root == null) {
            return cancelled(jobId);
        }
        root.addProperty("state", CANCELLED);
        root.addProperty("job", jobId);
        return root.toString();
    }

    /**
     * 构造一个「查无此单」的结果。
     *
     * <p>
     * 附带提醒：结果不存在不代表动作没执行过，AI 必须先看现状再决定是否重试。
     *
     * @param jobId 工单号
     * @return JSON 文本
     */
    public static String unknownJob(String jobId) {
        JsonObject root = new JsonObject();
        root.addProperty("state", FAILED);
        root.addProperty("code", "job_unknown");
        root.addProperty("job", jobId);
        root.addProperty(
            "hint",
            "This job has no stored result (never existed or expired after 30 minutes). "
                + "Its actions may already have run; inspect the world before retrying.");
        return root.toString();
    }
}
