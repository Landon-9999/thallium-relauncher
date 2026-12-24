package me.eigenraven.lwjgl3ify.bootstrap;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
 import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
 import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringTokenizer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.gtnewhorizons.retrofuturabootstrap.Main;

public final class ClassUrls {

    private static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("thallium.classUrlCache", "true"));
    private static final int MAX_ENTRIES = 300000;
    private static final int MAX_CHARS = 32000000;
    private static volatile ClassUrls instance;

    private final Path file;
    private final URLClassLoader owner;
    private final Map<String, Map<String, Integer>> previous = new HashMap<>();
    private final Map<String, Map<String, Integer>> used = new ConcurrentHashMap<>();
    private final Map<String, Integer> slots = new ConcurrentHashMap<>();
     private final List<String> bases = new ArrayList<>();
    private final Set<Path> hashed = new HashSet<>();
    private final ArchiveIdentity identities = new ArchiveIdentity();
    private byte[] buffer;
    private byte[] fingerprint;
    private volatile Snapshot current;
    private volatile boolean disabled;
    private volatile boolean changed;

    private ClassUrls(URLClassLoader loader, Path root) {
        owner = loader;
        file = root.resolve("cache/thalliumrelauncher/class-urls-v2.gz");
        fingerprint = (System.getProperty("java.runtime.version") + ":" + System.getProperty("jdk.util.jar.version")
            + ":" + System.getProperty("jdk.util.jar.enableMultiRelease")).getBytes(StandardCharsets.UTF_8);
        read();
        Runtime.getRuntime().addShutdownHook(new Thread(this::save, "Thallium class URL cache"));
    }

    private static synchronized ClassUrls start(URLClassLoader loader) {
         if (instance == null) {
             try {
                 instance = new ClassUrls(loader, Main.initialGameDir.toPath());
             } catch (IllegalStateException shuttingDown) {
                 return null;
             }
         }
        return instance;
    }

    public static void invalidate(URLClassLoader loader) {
        ClassUrls cache = instance;
        if (cache != null && cache.owner == loader) {
            synchronized (cache) {
                cache.current = null;
            }
        }
    }

    public static URL find(URLClassLoader loader, String name) {
        if (!ENABLED || !name.endsWith(".class") || name.startsWith("$wrapper/")
            || Main.launchLoader != loader || Main.initialGameDir == null) {
            return loader.findResource(name);
        }
        ClassUrls cache = instance;
        if (cache == null) cache = start(loader);
        if (cache == null || cache.owner != loader || cache.disabled) return loader.findResource(name);
        Snapshot path = cache.current;
        if (path == null) path = cache.refresh();
        if (path == null) return loader.findResource(name);
        Integer slot = path.entries.get(name);
        if (slot != null) {
            if (slot == -1) return null;
            if (slot >= 0 && slot < path.bases.length && path.bases[slot] != null) {
                try {
                    return new URL(path.bases[slot] + name);
                } catch (MalformedURLException invalid) {
                    return loader.findResource(name);
                }
            }
        }
        URL result = loader.findResource(name);
        if (path == cache.current) cache.record(path, name, result);
        return result;
    }

    private void record(Snapshot path, String name, URL result) {
        Integer slot = -1;
        if (result != null) {
            String url = result.toExternalForm();
            if (!url.endsWith(name)) return;
            slot = slots.get(url.substring(0, url.length() - name.length()));
            if (slot == null || slot >= path.bases.length) return;
        }
        path.entries.put(name, slot);
        changed = true;
    }

    private synchronized Snapshot refresh() {
        if (current != null || disabled) return current;
        URL[] urls = owner.getURLs();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (int i = bases.size(); i < urls.length; i++) {
                String url = urls[i].toExternalForm();
                digest.update(fingerprint);
                digest.update(url.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                String base = null;
                if (!"asmgen:/".equals(url) && hashArchive(urls[i], digest, 0)) {
                    base = "jar:" + url + "!/";
                    slots.putIfAbsent(base, i);
                }
                bases.add(base);
                fingerprint = digest.digest();
            }
        } catch (IOException | URISyntaxException | IllegalArgumentException | NoSuchAlgorithmException e) {
            disabled = true;
            previous.clear();
            System.err.println("[Thallium] Using standard class lookup: " + e);
            return null;
        }
        String key = Base64.getEncoder().encodeToString(fingerprint);
        Map<String, Integer> entries = used.get(key);
        if (entries == null) {
            entries = previous.remove(key);
            if (entries == null) entries = new ConcurrentHashMap<>();
            used.put(key, entries);
        }
        return current = new Snapshot(bases.toArray(new String[0]), entries);
    }

    private boolean hashArchive(URL url, MessageDigest digest, int depth) throws IOException, URISyntaxException {
        if (!"file".equals(url.getProtocol()) || depth > 32) throw new IOException("Unsupported class path");
        Path path = Paths.get(url.toURI());
        if (!Files.isRegularFile(path)) {
            if (url.getPath().endsWith("/") || !Files.notExists(path)) {
                throw new IOException("Non-archive class path: " + path);
            }
            digest.update((byte) 0);
            return false;
        }
        if (!hashed.add(path)) return true;
        String identity = identities.read(path);
        if (identity != null) {
            digest.update((byte) 2);
            digest.update(identity.getBytes(StandardCharsets.US_ASCII));
            digest.update((byte) 0);
        } else {
            digest.update((byte) 1);
            long length = Files.size(path);
            for (int shift = 0; shift < 64; shift += 8) digest.update((byte) (length >>> shift));
            if (buffer == null) buffer = new byte[65536];
            try (InputStream in = Files.newInputStream(path)) {
                int count;
                while ((count = in.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
        }
        Manifest manifest;
        try (JarFile jar = new JarFile(path.toFile(), false)) {
            manifest = jar.getManifest();
        }
        if (identity != null && !identity.equals(identities.read(path))) {
            throw new IOException("Class path changed while reading " + path);
        }
        if (manifest != null) {
            String dependencies = manifest.getMainAttributes().getValue(Attributes.Name.CLASS_PATH);
            if (dependencies != null) {
                StringTokenizer tokens = new StringTokenizer(dependencies);
                while (tokens.hasMoreTokens()) hashArchive(new URL(url, tokens.nextToken()), digest, depth + 1);
            }
        }
        return true;
    }

    private void read() {
         try (InputStream input = Files.newInputStream(file);
            DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(input, 65536)))) {
            int remaining = MAX_ENTRIES;
            int chars = MAX_CHARS;
            String key;
            while (!(key = in.readUTF()).isEmpty()) {
                if (key.length() != 44 || previous.size() >= 4096) throw new IOException("Invalid class path key");
                Map<String, Integer> entries = new ConcurrentHashMap<>();
                previous.put(key, entries);
                String name;
                while (!(name = in.readUTF()).isEmpty()) {
                    chars -= name.length();
                    if (--remaining < 0 || chars < 0) throw new IOException("Oversized class URL cache");
                    entries.put(name, in.readInt());
                }
            }
            if (in.read() != -1) throw new IOException("Trailing class URL data");
        } catch (NoSuchFileException absent) {
        } catch (IOException | SecurityException | UnsupportedOperationException e) {
            previous.clear();
            System.err.println("[Thallium] Ignoring class URL cache: " + e);
        }
    }

    private void save() {
        if (!changed) return;
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "class-urls-", ".tmp");
            try {
                 if (used.size() > 4096) return;
                 try (java.io.OutputStream output = Files.newOutputStream(temp);
                    DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(output, 65536)))) {
                    int remaining = MAX_ENTRIES;
                    int chars = MAX_CHARS;
                    for (Map.Entry<String, Map<String, Integer>> group : used.entrySet()) {
                        out.writeUTF(group.getKey());
                        for (Map.Entry<String, Integer> entry : group.getValue().entrySet()) {
                            chars -= entry.getKey().length();
                            if (--remaining < 0 || chars < 0) return;
                            out.writeUTF(entry.getKey());
                            out.writeInt(entry.getValue());
                        }
                        out.writeUTF("");
                    }
                    out.writeUTF("");
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | SecurityException | UnsupportedOperationException e) {
            System.err.println("[Thallium] Could not save class URL cache: " + e);
        }
    }

    private static final class Snapshot {

        final String[] bases;
        final Map<String, Integer> entries;

        Snapshot(String[] bases, Map<String, Integer> entries) {
            this.bases = bases;
            this.entries = entries;
        }
    }
}
