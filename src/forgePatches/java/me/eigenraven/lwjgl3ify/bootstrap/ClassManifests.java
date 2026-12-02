package me.eigenraven.lwjgl3ify.bootstrap;

import java.io.IOException;
import java.net.JarURLConnection;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

public final class ClassManifests {

    private static final Map<JarFile, Manifest> TEMPLATES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Manifest ABSENT = new Manifest();

    private ClassManifests() {}

    public static Manifest forConnection(JarURLConnection connection) throws IOException {
        if (!isJdkClass(connection, "sun.net.www.protocol.jar.JarURLConnection") || !connection.getUseCaches()) {
            return connection.getManifest();
        }
        JarFile jar = connection.getJarFile();
        if (!isJdkClass(jar, "sun.net.www.protocol.jar.URLJarFile")) {
            return connection.getManifest();
        }
        Manifest template = TEMPLATES.get(jar);
        if (template == null) {
            synchronized (jar) {
                template = TEMPLATES.get(jar);
                if (template == null) {
                    template = jar.getManifest();
                    if (template == null) template = ABSENT;
                    TEMPLATES.put(jar, template);
                }
            }
        }
        if (template == ABSENT) return null;
        return template.getEntries().isEmpty() ? new Manifest(template) : new ClassManifest(template);
    }

    private static boolean isJdkClass(Object object, String name) {
        Class<?> type = object.getClass();
        return type.getClassLoader() == null && type.getName().equals(name);
    }
}
