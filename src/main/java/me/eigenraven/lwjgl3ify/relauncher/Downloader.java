package me.eigenraven.lwjgl3ify.relauncher;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.launchwrapper.Launch;

import org.apache.commons.codec.DecoderException;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.lang3.SystemUtils;
import org.jetbrains.annotations.NotNull;

import com.google.common.base.Throwables;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class Downloader {

    public final @NotNull Path mavenCachePath;
    private final AtomicInteger remainingTasks = new AtomicInteger(0);
    private final List<Path> jarPaths = new ArrayList<>();
    private final List<Path> nativePaths = new ArrayList<>();
    private final List<DownloadTask> tasks = new ArrayList<>();
    public final Set<String> busyDownloads = Collections.newSetFromMap(new ConcurrentHashMap<>(8));
    private Process helperProcess;
    private boolean cancelled;

    public Downloader(@NotNull Path mavenCachePath) {
        this.mavenCachePath = Objects.requireNonNull(mavenCachePath);
    }

    public int remainingTasks() {
        return remainingTasks.get() + tasks.size();
    }

    public List<Path> jarPaths() {
        return jarPaths;
    }

    public List<Path> nativePaths() {
        return nativePaths;
    }

    @SuppressWarnings("deprecated") // Need to use deprecated Gson methods for compatibility
    public void loadTasks() {
        try {
            String osFull = "";
            String os = "";
            String archBits = SystemUtils.OS_ARCH.contains("64") ? "64" : "32";
            final boolean isArm = SystemUtils.OS_ARCH.equalsIgnoreCase("aarch64")
                || SystemUtils.OS_ARCH.toLowerCase(Locale.ROOT)
                    .startsWith("arm");
            if (SystemUtils.IS_OS_WINDOWS) {
                osFull = isArm ? "windows-arm64" : "windows";
                os = "windows";
            } else if (SystemUtils.IS_OS_MAC) {
                osFull = isArm ? "osx-arm64" : "osx";
                os = "osx";
            } else if (SystemUtils.IS_OS_LINUX) {
                // There is also linux-arm32, but does anyone care?
                osFull = isArm ? "linux-arm64" : "linux";
                os = "linux";
            } else {
                throw new UnsupportedOperationException(
                    "Unknown operating system " + SystemUtils.OS_NAME + ":" + SystemUtils.OS_ARCH);
            }
            final JsonElement versionRoot;
            try (final InputStream is = Downloader.class.getResourceAsStream("version.json");
                final BufferedInputStream bis = new BufferedInputStream(is);
                final InputStreamReader rdr = new InputStreamReader(bis, StandardCharsets.UTF_8)) {
                versionRoot = new JsonParser().parse(rdr);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            final JsonArray libraries = versionRoot.getAsJsonObject()
                .getAsJsonArray("libraries");
            for (final JsonElement libraryR : libraries) {
                final JsonObject elLibrary = libraryR.getAsJsonObject();
                if (!passesRules(elLibrary, osFull, os, SystemUtils.OS_ARCH)) {
                    continue;
                }
                final String elGav = elLibrary.getAsJsonPrimitive("name")
                    .getAsString();
                if (elLibrary.has("downloads")) {
                    final JsonObject elDownloads = elLibrary.getAsJsonObject("downloads");
                    // URL artifact
                    if (elDownloads.has("artifact")) {
                        // No classifiers
                        final JsonObject elArtifact = elDownloads.getAsJsonObject("artifact");
                        addArtifactDownload(elGav, elArtifact, tasks);
                    } else {
                        // Classifiers
                        final JsonObject elNatives = elLibrary.getAsJsonObject("natives");
                        if (!elNatives.has(os)) {
                            continue;
                        }
                        final String classifier = elNatives.getAsJsonPrimitive(os)
                            .getAsString()
                            .replace("${arch}", archBits);
                        final JsonObject elClassifiers = elDownloads.getAsJsonObject("classifiers");
                        if (!elClassifiers.has(classifier)) {
                            throw new IllegalStateException(
                                "Missing download for " + elGav + " classifier " + classifier);
                        }
                        final JsonObject elArtifact = elClassifiers.getAsJsonObject(classifier);
                        final DownloadTask task = addArtifactDownload(elGav + ":" + classifier, elArtifact, tasks);
                        nativePaths.add(task.targetLocation);
                    }
                } else {
                    // Maven artifact
                    final String elMavenUrl = elLibrary.getAsJsonPrimitive("url")
                        .getAsString();
                    final GavCoords gav = new GavCoords(elGav);
                    if (gav.mArtifact.equals("lwjgl3ify")) {
                        continue;
                    }

                    final String mURL = elMavenUrl + gav.mPath;
                    final Path path = mavenCachePath.resolve(gav.mPath);
                    final URL url = new URL(mURL);
                    jarPaths.add(path);
                    tasks.add(new DownloadTask(url, null, path));
                }
            }

            // Add the minecraft client download
            final JsonObject elClientDownload = versionRoot.getAsJsonObject()
                .getAsJsonObject("downloads")
                .getAsJsonObject("client");
            final DownloadTask clientTask = addArtifactDownload("net.minecraft:client:1.12.2", elClientDownload, tasks);
            clientTask.localSources = Launch.classLoader.getSources();
            clientTask.localSize = elClientDownload.getAsJsonPrimitive("size")
                .getAsLong();

            final Set<Path> downloadTargets = new HashSet<>();
            for (Iterator<DownloadTask> it = tasks.iterator(); it.hasNext();) {
                final DownloadTask task = it.next();
                if (!downloadTargets.add(task.targetLocation.toAbsolutePath().normalize()) || task.isCached()) {
                    it.remove();
                }
            }
        } catch (Exception e) {
            throw Throwables.propagate(e);
        }
    }

    public void runDownloads(String javaPath) throws IOException {
        final List<DownloadTask> downloads = new ArrayList<>(tasks);
        if (downloads.isEmpty()) return;
        final Path directory = Files.createTempDirectory("lwjgl3ify-downloads-");
        Process helper = null;
        try {
            final Path helperJar = directory.resolve("helper.jar");
            try (InputStream input = Downloader.class
                .getResourceAsStream("/me/eigenraven/lwjgl3ify/startupdialog/startup-dialog.zip")) {
                if (input == null) throw new IOException("Missing bundled download helper");
                Files.copy(input, helperJar);
            }
            final Properties request = new Properties();
            request.setProperty("cache", mavenCachePath.toAbsolutePath().toString());
            request.setProperty("count", Integer.toString(downloads.size()));
            for (int i = 0; i < downloads.size(); i++) downloads.get(i).store(request, "task." + i + ".");
            try (OutputStream output = Files.newOutputStream(directory.resolve("request"))) {
                request.store(output, null);
            }
            final Path log = Paths.get("logs", "relauncher-downloads.log").toAbsolutePath();
            Files.createDirectories(log.getParent());
            final ProcessBuilder builder = new ProcessBuilder(
                javaPath,
                "-Xms16M",
                "-Xmx256M",
                "-cp",
                helperJar.toString(),
                "me.eigenraven.lwjgl3ify.relauncher.DownloadWorkerMain",
                directory.toString()).redirectError(ProcessBuilder.Redirect.appendTo(log.toFile()));
            final List<String> networkArguments = new ArrayList<>();
            for (String name : System.getProperties().stringPropertyNames()) {
                if (name.startsWith("http.") || name.startsWith("https.")
                    || name.startsWith("javax.net.ssl.")
                    || name.startsWith("jdk.tls.")
                    || name.startsWith("socksProxy")
                    || name.equals("socksNonProxyHosts")
                    || name.startsWith("java.net.socks.")
                    || name.equals("java.net.useSystemProxies")
                    || name.equals("java.net.preferIPv4Stack")
                    || name.equals("java.net.preferIPv6Addresses")
                    || name.equals("jdk.http.auth.tunneling.disabledSchemes")
                    || name.equals("jdk.http.auth.proxying.disabledSchemes")) {
                    networkArguments.add(Relauncher.quoteArgFileEntry("-D" + name + "=" + System.getProperty(name)));
                }
            }
            if (!networkArguments.isEmpty()) {
                final Path networkArgs = directory.resolve("network.arg");
                Files.write(networkArgs, networkArguments, Relauncher.argFileCharset());
                builder.command().add(1, "@" + networkArgs);
            }
            synchronized (this) {
                if (cancelled || Thread.currentThread().isInterrupted()) throw new IOException("Download cancelled");
                Relauncher.logger.info("Downloading libraries using Java {}", javaPath);
                helperProcess = helper = builder.start();
            }
            remainingTasks.addAndGet(downloads.size());
            tasks.clear();
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(helper.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    final boolean started = line.startsWith("start ");
                    if (!started && !line.startsWith("done ")) {
                        Relauncher.logger.info("Download helper: {}", line);
                        continue;
                    }
                    final int index = Integer.parseInt(line.substring(started ? 6 : 5));
                    final DownloadTask task = downloads.get(index);
                    final String name = task.targetLocation.getFileName().toString();
                    if (started) {
                        busyDownloads.add(name);
                        Relauncher.logger.info("Downloading {} from {}", task.targetLocation, task.sourceUrl);
                    } else {
                        busyDownloads.remove(name);
                        remainingTasks.decrementAndGet();
                    }
                }
            }
            final int exit = helper.waitFor();
            if (exit != 0) {
                final Path failure = directory.resolve("failure");
                final String message = Files.isRegularFile(failure)
                    ? new String(Files.readAllBytes(failure), StandardCharsets.UTF_8)
                    : "Download helper exited with code " + exit;
                throw new IOException(message + "\nDetails: " + log);
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while downloading required libraries", failure);
        } finally {
            if (helper != null) {
                helper.destroyForcibly();
                boolean interrupted = false;
                while (true) {
                    try {
                        helper.waitFor();
                        break;
                    } catch (InterruptedException failure) {
                        interrupted = true;
                    }
                }
                if (interrupted) Thread.currentThread().interrupt();
            }
            synchronized (this) {
                helperProcess = null;
            }
            busyDownloads.clear();
            for (String file : new String[] { "request", "failure", "helper.jar", "network.arg", "" }) {
                try {
                    Files.deleteIfExists(directory.resolve(file));
                } catch (IOException failure) {
                    Relauncher.logger.warn("Could not remove download helper file {}", directory.resolve(file), failure);
                }
            }
        }
    }

    public synchronized void cancelDownloads() {
        cancelled = true;
        if (helperProcess != null) helperProcess.destroyForcibly();
    }

    private DownloadTask addArtifactDownload(String name, JsonObject elArtifact, List<DownloadTask> tasks)
        throws MalformedURLException, DecoderException {
        final String elPath;
        if (elArtifact.has("path")) {
            elPath = elArtifact.getAsJsonPrimitive("path")
                .getAsString();
        } else {
            final GavCoords gav = new GavCoords(name);
            elPath = gav.mPath;
        }
        final String elUrl = elArtifact.getAsJsonPrimitive("url")
            .getAsString();
        final String elSha1 = elArtifact.getAsJsonPrimitive("sha1")
            .getAsString();
        final URL url = new URL(elUrl);
        final Path path = mavenCachePath.resolve(elPath);
        final byte[] sha1 = Hex.decodeHex(elSha1.toCharArray());
        jarPaths.add(path);
        final DownloadTask task = new DownloadTask(url, sha1, path);
        tasks.add(task);
        return task;
    }

    private static boolean passesRules(final JsonObject library, final String osFull, final String os,
        final String arch) {
        if (library.has("rules")) {
            final JsonArray elRules = library.getAsJsonArray("rules");
            boolean allowed = false;
            for (final JsonElement ruleR : elRules) {
                final JsonObject elRule = ruleR.getAsJsonObject();
                if (elRule.has("os")) {
                    final JsonObject elOs = elRule.getAsJsonObject("os");
                    final boolean hasArch = elOs.has("arch");
                    if (hasArch && !arch.matches(elOs.get("arch").getAsString())) continue;
                    if (elOs.has("name")) {
                        final String elOsName = elOs.get("name")
                            .getAsString();
                        if (!(hasArch ? os : osFull).equals(elOsName)) {
                            continue;
                        }
                    }
                }
                if (elRule.has("action")) {
                    final String elAction = elRule.get("action")
                        .getAsString();
                    switch (elAction) {
                        case "allow" -> allowed = true;
                        case "disallow" -> allowed = false;
                        default -> throw new IllegalStateException("Illegal rule action: " + elAction);
                    }
                }
            }
            return allowed;
        } else {
            return true;
        }
    }

    public static final class GavCoords {

        public final String[] gav;
        final String mGroup;
        final String mArtifact;
        final String mVersion;
        final String mClassifier;
        final String mGroupPath;
        final String mFilename;

        final String mPath;

        public GavCoords(final String elGav) {
            gav = elGav.split(":");
            mGroup = (gav.length > 2) ? gav[0] : "";
            mArtifact = (gav.length > 2) ? gav[1] : gav[0];
            mVersion = (gav.length > 2) ? gav[2] : gav[1];
            mClassifier = (gav.length > 3) ? gav[3] : "";
            mGroupPath = mGroup.replace('.', '/');

            String mFilename = mArtifact;
            if (!mVersion.isEmpty()) {
                mFilename += '-' + mVersion;
            }
            if (!mClassifier.isEmpty()) {
                mFilename += '-' + mClassifier;
            }
            mFilename += ".jar";
            this.mFilename = mFilename;

            mPath = mGroupPath + '/' + mArtifact + '/' + mVersion + '/' + mFilename;
        }
    }

}
