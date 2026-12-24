package me.eigenraven.lwjgl3ify.bootstrap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ArchiveIdentity {

    private final Map<Long, Boolean> localDevices = new HashMap<>();
    private final long stableBefore = System.currentTimeMillis() - 1000;

    public String read(Path path) {
        if (!path.getFileSystem().supportedFileAttributeViews().contains("unix")) return null;
        try {
            Map<String, Object> attrs = Files.readAttributes(path,
                "unix:isRegularFile,dev,ino,size,lastModifiedTime,ctime", LinkOption.NOFOLLOW_LINKS);
            if (!Boolean.TRUE.equals(attrs.get("isRegularFile"))) return null;
            Long device = (Long) attrs.get("dev");
            Long inode = (Long) attrs.get("ino");
            FileTime changed = (FileTime) attrs.get("ctime");
            FileTime modified = (FileTime) attrs.get("lastModifiedTime");
            if (device == null || inode == null || inode == 0 || modified == null || changed == null
                || changed.toMillis() <= 0 || changed.toMillis() >= stableBefore) return null;
            Boolean local = localDevices.get(device);
            if (local == null) {
                local = supportsChangeTime(Files.getFileStore(path).type());
                localDevices.put(device, local);
            }
            if (!local) return null;
            return device + ":" + inode + ":" + attrs.get("size") + ":" + modified.to(TimeUnit.NANOSECONDS)
                + ":" + changed.to(TimeUnit.NANOSECONDS);
        } catch (IOException | IllegalArgumentException | SecurityException | UnsupportedOperationException ignored) {
            return null;
        }
    }

    private static boolean supportsChangeTime(String type) {
        switch (type) {
            case "ext4":
            case "xfs":
            case "btrfs":
            case "tmpfs":
            case "overlay":
            case "zfs":
            case "apfs":
                return true;
            default:
                return false;
        }
    }
}
