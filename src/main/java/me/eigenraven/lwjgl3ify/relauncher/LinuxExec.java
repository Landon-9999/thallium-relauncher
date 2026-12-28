package me.eigenraven.lwjgl3ify.relauncher;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import com.sun.jna.Function;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;

final class LinuxExec {

    private static final int CLOSE_RANGE_CLOEXEC = 1 << 2;

    private LinuxExec() {}

    static void replace(ProcessBuilder builder, List<String> javaArguments, Charset charset, boolean wrapped)
        throws IOException {
        List<String> command = builder.command();
        String executable = command.get(0);
        if (!Paths.get(executable).isAbsolute()) throw new IOException("Expected an absolute executable path");
        Map<String, String> environment = builder.environment();
        String[] envp = new String[environment.size()];
        int index = 0;
        for (Map.Entry<String, String> entry : environment.entrySet()) {
            envp[index++] = entry.getKey() + "=" + entry.getValue();
        }
        NativeLibrary libc = NativeLibrary.getInstance("c");
        Function execve = libc.getFunction("execve", Function.C_CONVENTION, charset.name());
        if (wrapped && libc.getFunction("getxattr").invokeLong(
            new Object[] { executable, "security.capability", null, 0L }) > 0) {
            throw new IOException("Java cannot read the argument file through a privileged Gamescope process");
        }
        if (libc.getFunction("close_range").invokeInt(new Object[] { 3, -1, CLOSE_RANGE_CLOEXEC }) != 0)
            throw new IOException("close_range failed with errno " + Native.getLastError());

        int fd = libc.getFunction("memfd_create").invokeInt(new Object[] { "thallium-relaunch", 0 });
        if (fd < 0) throw new IOException("memfd_create failed with errno " + Native.getLastError());
        try {
            if (fd < 3) throw new IOException("Missing standard stream");
            String owner = wrapped ? Long.toString(Relauncher.getCurrentPid()) : "self";
            Path path = Paths.get("/proc", owner, "fd", Integer.toString(fd));
            Files.write(path, javaArguments, charset);
            String[] argv = command.toArray(new String[command.size() + 1]);
            argv[command.size()] = "@" + path;
            System.out.flush();
            System.err.flush();
            execve.invokeInt(new Object[] { executable, argv, envp });
            throw new IOException("execve failed with errno " + Native.getLastError());
        } finally {
            libc.getFunction("close").invokeInt(new Object[] { fd });
        }
    }
}
