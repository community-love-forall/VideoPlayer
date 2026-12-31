package com.github.squi2rel.vp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YtDlpManagerTest {
    @Test
    void loadsPinnedOfficialAssets() {
        NativeDownloadConfig config = new NativeDownloadConfig();
        NativeDownloadConfig.ToolDownload tool = config.tool(YtDlpManager.TOOL_NAME);

        assertEquals("2026.07.04", tool.version);
        assertTrue(YtDlpManager.isSupported(config, NativeDownloadConfig.WINDOWS_X64));
        assertTrue(YtDlpManager.isSupported(config, NativeDownloadConfig.LINUX_ARM64));
        assertTrue(YtDlpManager.isSupported(config, NativeDownloadConfig.MACOS_ARM64));
        assertFalse(YtDlpManager.isSupported(config, NativeDownloadConfig.ANDROID_ARM64));
        assertEquals("52fe3c26dcf71fbdc85b528589020bb0b8e383155cfa81b64dd447bbe35e24b8",
                tool.sources(NativeDownloadConfig.WINDOWS_X64).getFirst().sha256);
    }

    @Test
    void recognizesManagedExecutablePaths() {
        Path managed = YtDlpManager.managedExecutable();

        assertTrue(YtDlpManager.isManagedExecutable(managed.toString()));
        assertFalse(YtDlpManager.isManagedExecutable(Path.of("external", "yt-dlp").toString()));
    }

    @Test
    void expandsGithubMirrorsWithoutProxy() {
        NativeDownloadConfig.DownloadSource source = new NativeDownloadConfig.DownloadSource(
                "https://github.com/yt-dlp/yt-dlp/releases/download/2026.07.04/yt-dlp.exe", "0".repeat(64));

        List<NativeDownloadConfig.DownloadSource> selected = NativePackageManager.selectDownloadSources(List.of(source), "");

        assertEquals(List.of(
                "https://v4.gh-proxy.org/" + source.url,
                "https://gh-proxy.org/" + source.url,
                "https://v6.gh-proxy.org/" + source.url,
                "https://cdn.gh-proxy.org/" + source.url,
                "https://axisnow.gh-proxy.org/" + source.url,
                source.url
        ), selected.stream().map(candidate -> candidate.url).toList());
        assertEquals(List.of(
                "v4.gh-proxy.org", "gh-proxy.org", "v6.gh-proxy.org",
                "cdn.gh-proxy.org", "axisnow.gh-proxy.org", "GitHub"
        ), selected.stream().map(candidate -> candidate.name).toList());
        assertTrue(selected.stream().allMatch(candidate -> source.sha256.equals(candidate.sha256)));
    }

    @Test
    void usesGithubDirectlyWithProxy() {
        NativeDownloadConfig.DownloadSource source = new NativeDownloadConfig.DownloadSource(
                "https://github.com/yt-dlp/yt-dlp/releases/download/2026.07.04/yt-dlp.exe", "0".repeat(64));

        List<NativeDownloadConfig.DownloadSource> selected = NativePackageManager.selectDownloadSources(
                List.of(source), "http://proxy.example:8080");

        assertEquals(1, selected.size());
        assertEquals(source.url, selected.getFirst().url);
    }

    @Test
    void keepsCustomSourcesWithProxy() {
        NativeDownloadConfig.DownloadSource source = new NativeDownloadConfig.DownloadSource(
                "https://downloads.example/yt-dlp.exe", "0".repeat(64));

        List<NativeDownloadConfig.DownloadSource> selected = NativePackageManager.selectDownloadSources(
                List.of(source), "http://proxy.example:8080");

        assertEquals(1, selected.size());
        assertEquals(source.url, selected.getFirst().url);
    }

    @Test
    void cancelledInstallationDoesNotStartDownload() {
        NativePackageManager.DownloadResult result = YtDlpManager.downloadAndInstall(
                new NativeDownloadConfig(), NativeDownloadConfig.WINDOWS_X64, "", null, () -> false
        );

        assertFalse(result.success());
        assertInstanceOf(CancellationException.class, result.error());
    }

    @Test
    void resolvesOsSpecificCandidatesExecutableNamesAndDownloadAssets() throws Exception {
        NativeDownloadConfig config = new NativeDownloadConfig();
        NativeDownloadConfig.ToolDownload tool = config.tool(YtDlpManager.TOOL_NAME);

        withSystemProperties("Windows 11", "amd64", null, () -> {
            assertEquals("windows", NativeDownloadConfig.osKey());
            assertEquals(NativeDownloadConfig.WINDOWS_X64, NativeDownloadConfig.platformKey());
            assertEquals(List.of("yt-dlp.exe", "yt-dlp"), YtDlpManager.pathCandidates());
            assertEquals("yt-dlp.exe", YtDlpManager.executableName(NativeDownloadConfig.platformKey()));
            assertEquals("yt-dlp.exe", YtDlpManager.managedExecutable(config, NativeDownloadConfig.platformKey()).getFileName().toString());
            assertTrue(tool.sources(NativeDownloadConfig.WINDOWS_X64).getFirst().url.endsWith("/yt-dlp.exe"));
        });

        withSystemProperties("Linux", "amd64", null, () -> {
            assertEquals("linux", NativeDownloadConfig.osKey());
            assertEquals(NativeDownloadConfig.LINUX_X64, NativeDownloadConfig.platformKey());
            assertEquals(List.of("yt-dlp"), YtDlpManager.pathCandidates());
            assertEquals("yt-dlp", YtDlpManager.executableName(NativeDownloadConfig.platformKey()));
            assertEquals("yt-dlp", YtDlpManager.managedExecutable(config, NativeDownloadConfig.platformKey()).getFileName().toString());
            assertTrue(tool.sources(NativeDownloadConfig.LINUX_X64).getFirst().url.endsWith("/yt-dlp_linux"));
        });

        withSystemProperties("Linux", "aarch64", null, () -> {
            assertEquals("linux", NativeDownloadConfig.osKey());
            assertEquals(NativeDownloadConfig.LINUX_ARM64, NativeDownloadConfig.platformKey());
            assertEquals(List.of("yt-dlp"), YtDlpManager.pathCandidates());
            assertEquals("yt-dlp", YtDlpManager.executableName(NativeDownloadConfig.platformKey()));
            assertEquals("yt-dlp", YtDlpManager.managedExecutable(config, NativeDownloadConfig.platformKey()).getFileName().toString());
            assertTrue(tool.sources(NativeDownloadConfig.LINUX_ARM64).getFirst().url.endsWith("/yt-dlp_linux_aarch64"));
        });

        withSystemProperties("Mac OS X", "aarch64", null, () -> {
            assertEquals("macos", NativeDownloadConfig.osKey());
            assertEquals(NativeDownloadConfig.MACOS_ARM64, NativeDownloadConfig.platformKey());
            assertEquals(List.of("yt-dlp"), YtDlpManager.pathCandidates());
            assertEquals("yt-dlp", YtDlpManager.executableName(NativeDownloadConfig.platformKey()));
            assertEquals("yt-dlp", YtDlpManager.managedExecutable(config, NativeDownloadConfig.platformKey()).getFileName().toString());
            assertTrue(tool.sources(NativeDownloadConfig.MACOS_ARM64).getFirst().url.endsWith("/yt-dlp_macos"));
        });

        withSystemProperties("Darwin", "x86_64", null, () -> {
            assertEquals("macos", NativeDownloadConfig.osKey());
            assertEquals(NativeDownloadConfig.MACOS_X64, NativeDownloadConfig.platformKey());
            assertEquals(List.of("yt-dlp"), YtDlpManager.pathCandidates());
            assertEquals("yt-dlp", YtDlpManager.executableName(NativeDownloadConfig.platformKey()));
            assertTrue(tool.sources(NativeDownloadConfig.MACOS_X64).getFirst().url.endsWith("/yt-dlp_macos"));
        });
    }

    @Test
    void resolvesCustomManagedAndPathFallbackExecutables(@TempDir Path tempConfigDir) throws Exception {
        withSystemProperties("Linux", "amd64", tempConfigDir.toString(), () -> {
            assertEquals("/opt/tools/yt-dlp", YtDlpManager.effectiveExecutable("/opt/tools/yt-dlp"));
            assertEquals("", YtDlpManager.effectiveExecutable(""));

            Path managed = YtDlpManager.managedExecutable().toAbsolutePath().normalize();
            assertEquals("yt-dlp", managed.getFileName().toString());
            assertTrue(managed.startsWith(tempConfigDir.toAbsolutePath().normalize()));

            Path downloaded = tempConfigDir.resolve("downloaded-yt-dlp.tmp");
            Files.writeString(downloaded, "#!/bin/sh\necho 2026.07.04\n");
            NativePackageManager.installFile(downloaded, managed, true, null, () -> true);

            assertTrue(Files.isRegularFile(managed));
            assertTrue(Files.isExecutable(managed));
            assertEquals(managed.toString(), YtDlpManager.effectiveExecutable(""));
        });

        withSystemProperties("Windows 11", "amd64", tempConfigDir.toString(), () -> {
            assertEquals("C:\\Tools\\yt-dlp.exe", YtDlpManager.effectiveExecutable("C:\\Tools\\yt-dlp.exe"));
            assertEquals("", YtDlpManager.effectiveExecutable(""));

            Path managed = YtDlpManager.managedExecutable().toAbsolutePath().normalize();
            assertEquals("yt-dlp.exe", managed.getFileName().toString());
            Files.createDirectories(managed.getParent());
            Files.writeString(managed, "stub");
            assertEquals(managed.toString(), YtDlpManager.effectiveExecutable(""));
        });
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void withSystemProperties(String osName, String osArch, String configDir, ThrowingRunnable action) throws Exception {
        String previousOs = System.getProperty("os.name");
        String previousArch = System.getProperty("os.arch");
        String previousConfigDir = System.getProperty("videoplayer.configDir");
        System.setProperty("os.name", osName);
        System.setProperty("os.arch", osArch);
        if (configDir != null) System.setProperty("videoplayer.configDir", configDir);
        try {
            action.run();
        } finally {
            restoreProperty("os.name", previousOs);
            restoreProperty("os.arch", previousArch);
            restoreProperty("videoplayer.configDir", previousConfigDir);
        }
    }

    private static void restoreProperty(String key, String previous) {
        if (previous == null) System.clearProperty(key);
        else System.setProperty(key, previous);
    }
}
