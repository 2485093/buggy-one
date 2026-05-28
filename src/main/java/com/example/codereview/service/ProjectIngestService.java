package com.example.codereview.service;

import com.example.codereview.util.LanguageDetector;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.HttpTransport;
import org.eclipse.jgit.transport.http.HttpConnection;
import org.eclipse.jgit.transport.http.HttpConnectionFactory;
import org.eclipse.jgit.transport.http.JDKHttpConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.io.InputStream;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Resolves a project review input (local folder, git URL, or zip upload) into
 * a working directory on disk and then walks it to produce a curated list of
 * {@link SourceFile}s for the LLM.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectIngestService {

    /** Directories to skip entirely (build output, VCS, vendored deps, IDE state). */
    private static final Set<String> SKIP_DIRS = Set.of(
            ".git", ".hg", ".svn",
            "target", "build", "out", "bin", "dist", "obj",
            "node_modules", "bower_components", "vendor", "venv", ".venv", "env",
            "__pycache__", ".mypy_cache", ".pytest_cache", ".tox",
            ".idea", ".vscode", ".gradle", ".mvn", ".cache",
            "coverage", ".nyc_output"
    );

    /** Extensions we will send to the model. Everything else is ignored. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(
            "java", "kt", "kts", "scala", "groovy",
            "py", "rb", "php",
            "js", "jsx", "ts", "tsx", "mjs", "cjs", "vue", "svelte",
            "go", "rs", "swift",
            "c", "h", "cpp", "hpp", "cc", "cs",
            "sql", "sh", "ps1",
            "html", "css", "scss",
            "yml", "yaml", "json", "xml", "toml", "properties",
            "md", "gradle"
    );

    /** Files whose presence we surface explicitly even if not strictly source. */
    private static final Set<String> NOTABLE_FILES = Set.of(
            "pom.xml", "build.gradle", "build.gradle.kts", "settings.gradle",
            "package.json", "requirements.txt", "pyproject.toml", "Pipfile",
            "go.mod", "Cargo.toml", "Gemfile", "composer.json",
            "Dockerfile", "docker-compose.yml", "docker-compose.yaml",
            "README.md", "readme.md"
    );

    /** Files >= this many bytes are skipped to keep the prompt bounded. */
    private static final long MAX_FILE_SIZE_BYTES = 200_000L;

    @Value("${project-review.workspace-dir:}")
    private String workspaceDirOverride;

    @Value("${project-review.git.insecure-ssl:false}")
    private boolean insecureGitSsl;

    private final LanguageDetector languageDetector;

    /**
     * If insecure-ssl is enabled, replace JGit's HTTP connection factory with one
     * that wraps each connection in a trust-all SSLContext. Scoped to JGit — does
     * not affect the WebClient used to call Gemini.
     */
    @PostConstruct
    void configureGitSsl() {
        if (!insecureGitSsl) return;
        log.warn("JGit TLS verification disabled (project-review.git.insecure-ssl=true). " +
                "This affects only git clones, not Gemini calls.");
        HttpTransport.setConnectionFactory(new TrustAllHttpConnectionFactory());
    }

    // ------------------------------------------------------------------
    // Resolution: folder / git / zip → Path
    // ------------------------------------------------------------------

    public IngestResult fromFolder(String folderPath) throws IOException {
        if (folderPath == null || folderPath.isBlank()) {
            throw new IllegalArgumentException("sourcePath must not be blank");
        }
        Path root = Paths.get(folderPath).toAbsolutePath().normalize();
        if (!Files.exists(root) || !Files.isDirectory(root)) {
            throw new IllegalArgumentException("sourcePath is not an existing directory: " + root);
        }
        log.info("Project ingest: using local folder {}", root);
        return new IngestResult(root, "PATH", root.getFileName() == null ? "project" : root.getFileName().toString(), false);
    }

    public IngestResult fromGit(String gitUrl, String gitRef) throws IOException {
        if (gitUrl == null || gitUrl.isBlank()) {
            throw new IllegalArgumentException("sourceUrl must not be blank");
        }
        Path tempRoot = newWorkspace("git-");
        log.info("Project ingest: cloning {} (ref={}) into {}", gitUrl, gitRef, tempRoot);
        try {
            var clone = Git.cloneRepository()
                    .setURI(gitUrl)
                    .setDirectory(tempRoot.toFile())
                    .setDepth(1)
                    .setCloneAllBranches(false);
            if (gitRef != null && !gitRef.isBlank()) {
                clone.setBranch(gitRef);
            }
            try (Git ignored = clone.call()) {
                // close immediately after clone — we just need the working tree
            }
        } catch (Exception ex) {
            FileSystemUtils.deleteRecursively(tempRoot);
            throw new IOException("git clone failed: " + ex.getMessage(), ex);
        }
        String name = deriveRepoName(gitUrl);
        return new IngestResult(tempRoot, "GIT", name, true);
    }

    public IngestResult fromZip(MultipartFile zipFile) throws IOException {
        if (zipFile == null || zipFile.isEmpty()) {
            throw new IllegalArgumentException("zip file must not be empty");
        }
        Path tempRoot = newWorkspace("zip-");
        log.info("Project ingest: extracting zip {} ({} bytes) into {}",
                zipFile.getOriginalFilename(), zipFile.getSize(), tempRoot);
        try (InputStream in = zipFile.getInputStream();
             ZipInputStream zin = new ZipInputStream(in, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zin.getNextEntry()) != null) {
                Path target = tempRoot.resolve(entry.getName()).normalize();
                if (!target.startsWith(tempRoot)) {
                    throw new IOException("Zip entry escapes target dir: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    if (target.getParent() != null) {
                        Files.createDirectories(target.getParent());
                    }
                    Files.copy(zin, target, StandardCopyOption.REPLACE_EXISTING);
                }
                zin.closeEntry();
            }
        } catch (IOException ex) {
            FileSystemUtils.deleteRecursively(tempRoot);
            throw ex;
        }
        Path effective = collapseSingleRoot(tempRoot);
        String name = stripExtension(zipFile.getOriginalFilename(), "uploaded-project");
        return new IngestResult(effective, "ZIP", name, true);
    }

    /** Delete temp working dir if we created one. Safe to call for any IngestResult. */
    public void cleanup(IngestResult ingest) {
        if (ingest == null || !ingest.cleanup()) return;
        try {
            FileSystemUtils.deleteRecursively(ingest.root());
        } catch (IOException ex) {
            log.warn("Failed to clean up temp workspace {}: {}", ingest.root(), ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Source file collection
    // ------------------------------------------------------------------

    /**
     * Walk the project root and pick up to {@code maxFiles} files most worth
     * sending to the model. Notable build/config files come first, then real
     * source files sorted by size descending. Each file's content is read into
     * memory and truncated to {@code maxFileChars} characters.
     *
     * @param totalCharBudget when summed file content exceeds this, stop adding
     *                        more files. Set to {@code Integer.MAX_VALUE} for no
     *                        budget.
     */
    public CollectResult collect(Path root, int maxFiles, int maxFileChars, int totalCharBudget) throws IOException {
        return collect(root, null, maxFiles, maxFileChars, totalCharBudget);
    }

    /**
     * Same as {@link #collect(Path, int, int, int)} but lets the caller supply a
     * logical project label that will be used in the directory tree shown to the
     * LLM. Without this override the tree uses the on-disk dir name — which for
     * GIT/ZIP sources is a temp-dir name like {@code git-1131683753131903674}.
     * That leaks into the model's file paths in its JSON response.
     */
    public CollectResult collect(Path root, String projectLabel,
                                 int maxFiles, int maxFileChars, int totalCharBudget) throws IOException {
        List<DiscoveredFile> discovered = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(root)) {
            stream.forEach(p -> {
                if (Files.isDirectory(p)) return;
                if (isUnderSkippedDir(root, p)) return;
                if (!isSourceFile(p)) return;
                try {
                    long size = Files.size(p);
                    if (size > MAX_FILE_SIZE_BYTES) return;
                    discovered.add(new DiscoveredFile(p, size));
                } catch (IOException ignored) {}
            });
        }

        // Rank: notable files first, then by size descending (bigger ~ more
        // substantive, modulo our per-file cap).
        discovered.sort(Comparator
                .comparingInt((DiscoveredFile d) -> NOTABLE_FILES.contains(d.path().getFileName().toString()) ? 0 : 1)
                .thenComparing(Comparator.comparingLong(DiscoveredFile::size).reversed()));

        List<SourceFile> picked = new ArrayList<>();
        int charsUsed = 0;
        int totalLines = 0;
        java.util.HashMap<String, Integer> langCounts = new java.util.LinkedHashMap<>();

        for (DiscoveredFile df : discovered) {
            String rel = root.relativize(df.path()).toString().replace('\\', '/');
            String text;
            try {
                text = Files.readString(df.path(), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                continue; // binary or undecodable
            }
            int lines = text.isEmpty() ? 0 : text.split("\n", -1).length;
            totalLines += lines;

            String lang = languageDetector.resolve(null, df.path().getFileName().toString(), text);
            if (lang != null) {
                langCounts.merge(lang, 1, Integer::sum);
            }

            if (picked.size() >= maxFiles) continue;

            String trimmed = text.length() > maxFileChars
                    ? text.substring(0, maxFileChars) + "\n... [truncated, original " + text.length() + " chars]"
                    : text;
            if (charsUsed + trimmed.length() > totalCharBudget) continue;

            picked.add(new SourceFile(rel, lang, trimmed, lines, text.length() > maxFileChars));
            charsUsed += trimmed.length();
        }

        // Also build a compact directory tree (capped at ~200 entries).
        String tree = buildTree(projectLabel, root, discovered, 200);
        return new CollectResult(discovered.size(), totalLines, langCounts, picked, tree);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private boolean isUnderSkippedDir(Path root, Path file) {
        Path rel = root.relativize(file);
        for (Path part : rel) {
            if (SKIP_DIRS.contains(part.toString())) return true;
        }
        return false;
    }

    private boolean isSourceFile(Path file) {
        String name = file.getFileName().toString();
        if (NOTABLE_FILES.contains(name)) return true;
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return false;
        String ext = name.substring(dot + 1).toLowerCase();
        return SOURCE_EXTENSIONS.contains(ext);
    }

    private Path newWorkspace(String prefix) throws IOException {
        if (workspaceDirOverride != null && !workspaceDirOverride.isBlank()) {
            Path base = Paths.get(workspaceDirOverride);
            Files.createDirectories(base);
            return Files.createTempDirectory(base, prefix);
        }
        return Files.createTempDirectory(prefix);
    }

    /** If the zip contained a single top-level directory, dive into it. */
    private Path collapseSingleRoot(Path extracted) throws IOException {
        try (Stream<Path> stream = Files.list(extracted)) {
            List<Path> entries = stream.toList();
            if (entries.size() == 1 && Files.isDirectory(entries.get(0))) {
                return entries.get(0);
            }
        }
        return extracted;
    }

    private String deriveRepoName(String gitUrl) {
        String trimmed = gitUrl.endsWith("/") ? gitUrl.substring(0, gitUrl.length() - 1) : gitUrl;
        int slash = trimmed.lastIndexOf('/');
        String last = slash >= 0 ? trimmed.substring(slash + 1) : trimmed;
        return last.endsWith(".git") ? last.substring(0, last.length() - 4) : last;
    }

    private String stripExtension(String filename, String fallback) {
        if (filename == null || filename.isBlank()) return fallback;
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    private String buildTree(String projectLabel, Path root, List<DiscoveredFile> files, int maxEntries) {
        StringBuilder sb = new StringBuilder();
        String label = (projectLabel != null && !projectLabel.isBlank())
                ? projectLabel
                : (root.getFileName() == null ? "project" : root.getFileName().toString());
        sb.append(label).append("/\n");
        int count = 0;
        for (DiscoveredFile df : files) {
            String rel = root.relativize(df.path()).toString().replace('\\', '/');
            sb.append("  ").append(rel).append("\n");
            if (++count >= maxEntries) {
                sb.append("  ... (").append(files.size() - count).append(" more files omitted)\n");
                break;
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // value types
    // ------------------------------------------------------------------

    /** Result of resolving a project source to a root directory. */
    public record IngestResult(Path root, String sourceType, String projectName, boolean cleanup) {}

    /** Internal: a file we found on the filesystem (before content load). */
    private record DiscoveredFile(Path path, long size) {}

    /** A file we packed into the LLM prompt. */
    public record SourceFile(String relativePath, String language, String content, int totalLines, boolean truncated) {}

    /** Result of walking + sampling a project. */
    public record CollectResult(
            int totalDiscoveredFiles,
            int totalLines,
            Map<String, Integer> languageBreakdown,
            List<SourceFile> sampledFiles,
            String fileTree
    ) {}

    /**
     * JGit {@link HttpConnectionFactory} that disables TLS certificate validation.
     * Used only when {@code project-review.git.insecure-ssl=true} for corporate
     * networks where outbound HTTPS is intercepted by a proxy with a private CA.
     */
    private static final class TrustAllHttpConnectionFactory implements HttpConnectionFactory {
        private final HttpConnectionFactory delegate = new JDKHttpConnectionFactory();
        private static final TrustManager[] TRUST_ALL = new TrustManager[]{
                new X509TrustManager() {
                    @Override public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                    @Override public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                    @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                }
        };
        private static final HostnameVerifier TRUST_ALL_HOSTS = new HostnameVerifier() {
            @Override public boolean verify(String hostname, SSLSession session) { return true; }
        };

        @Override public HttpConnection create(URL url) throws IOException {
            return harden(delegate.create(url));
        }

        @Override public HttpConnection create(URL url, Proxy proxy) throws IOException {
            return harden(delegate.create(url, proxy));
        }

        private HttpConnection harden(HttpConnection conn) {
            try {
                conn.configure(null, TRUST_ALL, new SecureRandom());
                conn.setHostnameVerifier(TRUST_ALL_HOSTS);
            } catch (Exception ex) {
                // For non-HTTPS connections configure() will throw; that's fine.
            }
            return conn;
        }
    }
}
