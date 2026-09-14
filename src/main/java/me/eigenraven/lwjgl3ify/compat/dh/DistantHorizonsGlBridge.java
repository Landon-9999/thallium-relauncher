package me.eigenraven.lwjgl3ify.compat.dh;

import java.io.PrintStream;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GLUtil;
import org.lwjgl.system.Callback;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;
import me.eigenraven.lwjgl3ify.core.Lwjgl3ifyCoremod;

@Lwjgl3Aware
public final class DistantHorizonsGlBridge {

    private DistantHorizonsGlBridge() {}

    public static void glGetFloatv(int parameter, float[] values) {
        GL11C.glGetFloatv(parameter, values);
    }

    public static void glBindVertexArray(int array) {
        GL30C.glBindVertexArray(array);
    }

    public static void glBindBuffer(int target, int buffer) {
        GL15C.glBindBuffer(target, buffer);
    }

    public static void glUseProgram(int program) {
        GL20C.glUseProgram(program);
    }

    public static Callback setupDebugMessageCallback(PrintStream stream) {
        GLCapabilities capabilities = GL.getCapabilities();
        if (!capabilities.OpenGL43 && !capabilities.GL_KHR_debug && !capabilities.GL_ARB_debug_output) {
            return null;
        }
        GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        Callback callback = GLUtil.setupDebugMessageCallback(stream);
        Lwjgl3ifyCoremod.LOGGER.info("Enabled synchronous Distant Horizons OpenGL debug callbacks.");
        return callback;
    }
}
