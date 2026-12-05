package io.github.gtnhshell.mcp;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;

/**
 * 本机配置：开关、端口、私有令牌各一份，绝不打进日志与工具输出。
 *
 * <p>
 * 联调时可用系统属性临时指定令牌，正式用配置文件里的。
 * </p>
 */
public final class LocalConfig {

    /** 开发期临时令牌的属性名，正式环境不要设置。 */
    public static final String TOKEN_PROPERTY = "gtnhshell.token";

    /** 是否启用。 */
    public final boolean enabled;

    /** 监听端口。 */
    public final int port;

    /** 令牌。 */
    public final String token;

    /** 配置文件路径。 */
    public final Path path;

    /**
     * 构造配置。
     *
     * @param enabled 是否启用。
     * @param port    监听端口。
     * @param token   令牌。
     * @param path    配置文件路径。
     */
    private LocalConfig(boolean enabled, int port, String token, Path path) {
        this.enabled = enabled;
        this.port = port;
        this.token = token;
        this.path = path;
    }

    /**
     * 加载配置，没有就生成一份带随机令牌的。
     *
     * @param directory 配置目录。
     * @return 配置。
     * @throws IOException 读写失败。
     */
    public static LocalConfig load(Path directory) throws IOException {
        Files.createDirectories(directory);
        Path path = directory.resolve("gtnhshell.properties");
        Properties properties = new Properties();
        boolean fresh = !Files.exists(path);
        if (!fresh) {
            try (InputStream input = Files.newInputStream(path)) {
                properties.load(input);
            }
        }
        if (fresh) {
            byte[] secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            properties.setProperty("enabled", "true");
            properties.setProperty("port", "29711");
            properties.setProperty(
                "token",
                Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(secret));
            Files.createFile(path);
            restrictPermissions(path);
            try (OutputStream output = Files.newOutputStream(path)) {
                properties.store(output, "GTNH Shell MCP local read-only server. Keep token private.");
            }
        }
        restrictPermissions(path);
        int port;
        try {
            port = Integer.parseInt(properties.getProperty("port", "29711"));
        } catch (NumberFormatException e) {
            throw new IOException("gtnhshell.properties port must be a number", e);
        }
        if (port < 1024 || port > 65535) {
            throw new IOException("gtnhshell.properties port must be 1024..65535");
        }
        String token = System.getProperty(TOKEN_PROPERTY, "")
            .trim();
        if (token.isEmpty()) {
            token = properties.getProperty("token", "")
                .trim();
        }
        if (token.length() < 32) {
            throw new IOException("gtnhshell.properties token must contain at least 32 characters");
        }
        String enabled = properties.getProperty("enabled", "true");
        if (!"true".equalsIgnoreCase(enabled) && !"false".equalsIgnoreCase(enabled)) {
            throw new IOException("gtnhshell.properties enabled must be true or false");
        }
        return new LocalConfig(Boolean.parseBoolean(enabled), port, token, path);
    }

    /**
     * 收紧配置文件权限。
     *
     * @param path 配置文件路径。
     * @throws IOException 读写失败。
     */
    private static void restrictPermissions(Path path) throws IOException {
        if (Files.getFileStore(path)
            .supportsFileAttributeView("posix")) {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        }
    }
}
