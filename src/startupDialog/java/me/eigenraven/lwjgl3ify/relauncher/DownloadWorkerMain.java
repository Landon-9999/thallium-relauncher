package me.eigenraven.lwjgl3ify.relauncher;

import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class DownloadWorkerMain {

    public static void main(String[] args) throws Exception {
        Path directory = Paths.get(args[0]);
        try {
            Properties request = new Properties();
            try (InputStream input = Files.newInputStream(directory.resolve("request"))) {
                request.load(input);
            }
            int count = Integer.parseInt(request.getProperty("count"));
            List<DownloadTask> tasks = new ArrayList<>(count);
            for (int i = 0; i < count; i++) tasks.add(DownloadTask.load(request, "task." + i + "."));
            Path lock = Paths.get(request.getProperty("cache")).resolve("cache.lock");
            try (FileChannel channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                FileLock ignored = channel.lock()) {
                ExecutorService executor = Executors.newFixedThreadPool(4);
                ConcurrentLinkedQueue<Throwable> failures = new ConcurrentLinkedQueue<>();
                try {
                    for (int i = 0; i < tasks.size(); i++) {
                        final int index = i;
                        executor.submit(() -> {
                            System.out.println("start " + index);
                            try {
                                tasks.get(index).download();
                            } catch (Throwable failure) {
                                failure.printStackTrace(System.err);
                                failures.add(failure);
                            } finally {
                                System.out.println("done " + index);
                            }
                        });
                    }
                    executor.shutdown();
                    if (!executor.awaitTermination(1, TimeUnit.DAYS))
                        throw new IllegalStateException("Download workers did not terminate");
                    if (!failures.isEmpty()) throw failures.peek();
                } finally {
                    executor.shutdownNow();
                }
            }
        } catch (Throwable failure) {
            failure.printStackTrace(System.err);
            Files.write(directory.resolve("failure"), failure.toString().getBytes(StandardCharsets.UTF_8));
            System.exit(1);
        }
    }
}
