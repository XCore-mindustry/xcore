package org.xcore.plugin.permission.role;

import arc.files.Fi;
import jakarta.inject.Singleton;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlXcoreConfig;

import java.time.Clock;

/**
 * The role model this server runs with and the switch around it.
 * <p>
 * {@code permissions.toml} lives next to {@code secrets.toml} and is shared by every server. It
 * is changed by deploying it, not by commands; {@link #reload()} only reads it again.
 */
@Singleton
public class PermissionRoles {

    public static final String FILE_NAME = "permissions.toml";

    private final boolean trustNativeAdmins;
    private final String serverName;
    private final Fi file;
    private final Clock clock;
    private volatile PermissionModel model;

    public PermissionRoles(TomlXcoreConfig config, Clock clock) {
        this.trustNativeAdmins = config.permissions.trustNativeAdmins;
        this.serverName = config.server.name;
        this.file = Fi.get(config.paths.globalConfigDirectory == null || config.paths.globalConfigDirectory.isBlank()
                ? System.getProperty("user.home")
                : config.paths.globalConfigDirectory).child(FILE_NAME);
        this.clock = clock;

        // No usable role file would leave the server with no staff at all, or with whatever
        // was half-read. Refuse to start instead.
        this.model = read();
        PLog.infoTag("Permissions", "@ roles from @", model.roles().size(), file.absolutePath());
    }

    public boolean trustNativeAdmins() {
        return trustNativeAdmins;
    }

    public String serverName() {
        return serverName;
    }

    public Clock clock() {
        return clock;
    }

    public PermissionModel model() {
        return model;
    }

    public Fi file() {
        return file;
    }

    /**
     * Reads the file again. On any error the model in use stays as it was.
     *
     * @throws PermissionConfigException with what is wrong with the file
     */
    public PermissionModel reload() {
        PermissionModel loaded = read();
        this.model = loaded;
        return loaded;
    }

    private PermissionModel read() {
        if (!file.exists()) {
            throw new PermissionConfigException(file.absolutePath() + " does not exist");
        }
        return PermissionModelLoader.parse(file.readString("UTF-8"));
    }
}
