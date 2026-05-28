package com.example.codereview.service;

import com.example.codereview.model.dto.CodeFixRequest;
import com.example.codereview.model.dto.CodeFixResponse;
import com.example.codereview.model.dto.FixApplyRequest;
import com.example.codereview.model.dto.FixApplyResponse;
import com.example.codereview.model.dto.ProjectFixRequest;
import com.example.codereview.model.dto.ProjectFixResponse;
import com.example.codereview.model.dto.PushFixRequest;
import com.example.codereview.model.dto.PushFixResponse;
import com.example.codereview.model.dto.ReviewIssue;
import com.example.codereview.util.LanguageDetector;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.RemoteRefUpdate;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Drives the "fix the issues" step of the agent. After a review surfaces
 * issues, callers send the code + issues here and the service returns
 * patched code (snippet) or a list of patched files (project).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CodeFixService {

    /** Per-file char cap for fix prompts (Gemini context budget guard). */
    private static final int MAX_FIX_CHARS = 32_000;

    private static final List<ReviewIssue.Severity> DEFAULT_TARGETS =
            List.of(ReviewIssue.Severity.CRITICAL, ReviewIssue.Severity.HIGH);

    @Value("${project-review.max-output-tokens:16384}")
    private int maxOutputTokens;

    @Value("${project-fix.parallelism:4}")
    private int parallelism;

    private final PromptBuilderService promptBuilder;
    private final GeminiService geminiService;
    private final ProjectIngestService ingestService;
    private final LanguageDetector languageDetector;

    // ------------------------------------------------------------------
    // Snippet fix
    // ------------------------------------------------------------------

    public CodeFixResponse fix(CodeFixRequest request) {
        if (request.getCode() == null || request.getCode().isBlank()) {
            throw new IllegalArgumentException("code must not be blank");
        }
        if (request.getIssues() == null || request.getIssues().isEmpty()) {
            return CodeFixResponse.builder()
                    .fixedCode(request.getCode())
                    .originalCode(request.getCode())
                    .language(request.getLanguage())
                    .filePath(request.getFilePath())
                    .summary("No issues supplied; code returned unchanged.")
                    .appliedFixes(List.of())
                    .notes(List.of())
                    .modified(false)
                    .build();
        }

        List<ReviewIssue.Severity> targets = effectiveTargets(request.getTargetSeverities());
        List<ReviewIssue> targeted = filterIssues(request.getIssues(), targets);
        if (targeted.isEmpty()) {
            return CodeFixResponse.builder()
                    .fixedCode(request.getCode())
                    .originalCode(request.getCode())
                    .language(request.getLanguage())
                    .filePath(request.getFilePath())
                    .summary("No issues matched the targeted severities " + targets + "; code returned unchanged.")
                    .appliedFixes(List.of())
                    .notes(List.of())
                    .modified(false)
                    .build();
        }

        String code = request.getCode();
        boolean truncated = false;
        if (code.length() > MAX_FIX_CHARS) {
            log.warn("Fix input too large ({} chars), truncating to {}.", code.length(), MAX_FIX_CHARS);
            code = code.substring(0, MAX_FIX_CHARS);
            truncated = true;
        }

        String prompt = promptBuilder.buildFixPrompt(
                code, request.getLanguage(), request.getFilePath(), targeted);
        log.info("Fix prompt: file={} lang={} issues={} promptChars={}",
                request.getFilePath(), request.getLanguage(), targeted.size(), prompt.length());

        CodeFixResponse response = geminiService.generate(prompt, CodeFixResponse.class, maxOutputTokens);
        response.setOriginalCode(request.getCode());
        if (response.getLanguage() == null) response.setLanguage(request.getLanguage());
        response.setFilePath(request.getFilePath());

        if (response.getFixedCode() == null || response.getFixedCode().isBlank()) {
            response.setFixedCode(request.getCode());
            response.setModified(false);
            response.setError("Model returned no fixed code.");
        } else {
            response.setModified(!Objects.equals(response.getFixedCode().trim(), request.getCode().trim()));
        }

        if (truncated) {
            List<String> notes = new ArrayList<>(response.getNotes() == null ? List.of() : response.getNotes());
            notes.add(0, "Original file was truncated to " + MAX_FIX_CHARS + " chars before fixing.");
            response.setNotes(notes);
        }
        return response;
    }

    // ------------------------------------------------------------------
    // Project fix
    // ------------------------------------------------------------------

    public ProjectFixResponse fixProject(ProjectFixRequest request) throws IOException {
        if (request.getSourceType() == null) {
            throw new IllegalArgumentException("sourceType is required (PATH, GIT, or INLINE)");
        }
        if (request.getFileIssues() == null || request.getFileIssues().isEmpty()) {
            throw new IllegalArgumentException("fileIssues must not be empty");
        }

        // INLINE: caller already supplied each file's content (e.g. browser
        // pulled them out of a zip in memory). No ingest, no temp dir.
        if (request.getSourceType() == ProjectFixRequest.SourceType.INLINE) {
            return fixProjectInline(request);
        }

        ProjectIngestService.IngestResult ingest = switch (request.getSourceType()) {
            case PATH -> ingestService.fromFolder(request.getSourcePath());
            case GIT  -> ingestService.fromGit(request.getSourceUrl(), request.getGitRef());
            default   -> throw new IllegalStateException("Unhandled source type: " + request.getSourceType());
        };

        try {
            return doFixProject(ingest, request);
        } finally {
            ingestService.cleanup(ingest);
        }
    }

    private ProjectFixResponse fixProjectInline(ProjectFixRequest request) {
        Map<String, String> fileContents = request.getFileContents();
        if (fileContents == null || fileContents.isEmpty()) {
            throw new IllegalArgumentException("fileContents is required when sourceType=INLINE");
        }
        List<ReviewIssue.Severity> targets = effectiveTargets(request.getTargetSeverities());
        Map<String, List<ReviewIssue>> work = request.getFileIssues();

        log.info("Inline project fix: name={} files={} targets={}",
                request.getProjectName(), work.size(), targets);

        int threadCount = Math.max(1, Math.min(parallelism, work.size()));
        ExecutorService exec = Executors.newFixedThreadPool(threadCount, r -> {
            Thread t = new Thread(r, "code-fix-inline-worker");
            t.setDaemon(true);
            return t;
        });

        List<CompletableFuture<CodeFixResponse>> futures = new ArrayList<>(work.size());
        for (Map.Entry<String, List<ReviewIssue>> entry : work.entrySet()) {
            String relPath = entry.getKey();
            List<ReviewIssue> issues = entry.getValue();
            String code = fileContents.get(relPath);
            if (code == null) {
                futures.add(CompletableFuture.completedFuture(
                        CodeFixResponse.builder()
                                .filePath(relPath)
                                .error("File content not provided in fileContents map")
                                .modified(false)
                                .summary("Skipped: no content for " + relPath)
                                .appliedFixes(List.of())
                                .notes(List.of())
                                .build()));
                continue;
            }
            futures.add(CompletableFuture.supplyAsync(
                    () -> fixOneInlineFile(relPath, code, issues, targets), exec));
        }

        List<CodeFixResponse> results = new ArrayList<>(futures.size());
        for (CompletableFuture<CodeFixResponse> f : futures) {
            try {
                results.add(f.get(180, TimeUnit.SECONDS));
            } catch (Exception ex) {
                results.add(CodeFixResponse.builder()
                        .summary("Fix worker failed")
                        .error(ex.getMessage())
                        .modified(false)
                        .build());
            }
        }
        exec.shutdown();

        int modified  = (int) results.stream().filter(r -> Boolean.TRUE.equals(r.getModified())).count();
        int failed    = (int) results.stream().filter(r -> r.getError() != null).count();
        int unchanged = results.size() - modified - failed;

        return ProjectFixResponse.builder()
                .projectName(request.getProjectName())
                .fixedFiles(results)
                .totalFiles(results.size())
                .modifiedCount(modified)
                .unchangedCount(unchanged)
                .failedCount(failed)
                .summary("Processed " + results.size() + " files. "
                        + modified + " modified, " + unchanged + " unchanged, " + failed + " failed.")
                .sourceType("INLINE")
                .build();
    }

    private CodeFixResponse fixOneInlineFile(String relPath, String code,
                                             List<ReviewIssue> issues,
                                             List<ReviewIssue.Severity> targets) {
        try {
            String language = languageDetector.resolve(null, relPath, code);
            CodeFixRequest fr = CodeFixRequest.builder()
                    .code(code)
                    .language(language)
                    .filePath(relPath)
                    .issues(issues)
                    .targetSeverities(targets)
                    .build();
            log.info("Inline fix: {} (lang={}, {} issues, {} chars)",
                    relPath, language, issues == null ? 0 : issues.size(), code.length());
            return fix(fr);
        } catch (Exception ex) {
            log.warn("Inline fix failed for {}: {}", relPath, ex.getMessage());
            return CodeFixResponse.builder()
                    .filePath(relPath)
                    .summary("Fix failed: " + ex.getMessage())
                    .error(ex.getMessage())
                    .modified(false)
                    .appliedFixes(List.of())
                    .notes(List.of())
                    .build();
        }
    }

    private ProjectFixResponse doFixProject(ProjectIngestService.IngestResult ingest, ProjectFixRequest request) {
        Path root = ingest.root();
        List<ReviewIssue.Severity> targets = effectiveTargets(request.getTargetSeverities());

        Map<String, List<ReviewIssue>> work = request.getFileIssues();
        int threadCount = Math.max(1, Math.min(parallelism, work.size()));
        ExecutorService exec = Executors.newFixedThreadPool(threadCount, r -> {
            Thread t = new Thread(r, "code-fix-worker");
            t.setDaemon(true);
            return t;
        });

        List<CompletableFuture<CodeFixResponse>> futures = new ArrayList<>(work.size());
        for (Map.Entry<String, List<ReviewIssue>> entry : work.entrySet()) {
            String relPath = entry.getKey();
            List<ReviewIssue> issues = entry.getValue();
            futures.add(CompletableFuture.supplyAsync(
                    () -> fixOneProjectFile(root, relPath, issues, targets),
                    exec));
        }

        List<CodeFixResponse> results = new ArrayList<>(futures.size());
        for (CompletableFuture<CodeFixResponse> f : futures) {
            try {
                results.add(f.get(180, TimeUnit.SECONDS));
            } catch (Exception ex) {
                log.warn("File fix worker failed: {}", ex.getMessage());
                results.add(CodeFixResponse.builder()
                        .summary("Fix failed")
                        .error(ex.getMessage())
                        .modified(false)
                        .build());
            }
        }
        exec.shutdown();

        int modified  = (int) results.stream().filter(r -> Boolean.TRUE.equals(r.getModified())).count();
        int failed    = (int) results.stream().filter(r -> r.getError() != null).count();
        int unchanged = results.size() - modified - failed;

        return ProjectFixResponse.builder()
                .projectName(request.getProjectName() == null ? ingest.projectName() : request.getProjectName())
                .fixedFiles(results)
                .totalFiles(results.size())
                .modifiedCount(modified)
                .unchangedCount(unchanged)
                .failedCount(failed)
                .summary("Processed " + results.size() + " files. "
                        + modified + " modified, " + unchanged + " unchanged, " + failed + " failed.")
                .sourceType(ingest.sourceType())
                .build();
    }

    private CodeFixResponse fixOneProjectFile(Path root, String relPath, List<ReviewIssue> issues,
                                              List<ReviewIssue.Severity> targets) {
        try {
            ResolvedFile resolved = resolveProjectFile(root, relPath);
            if (resolved == null) {
                throw new IllegalArgumentException("File not found in project: " + relPath);
            }
            String effectiveRel = resolved.relPath;
            Path file = resolved.path;

            if (!effectiveRel.equals(relPath)) {
                log.info("Lenient path match: '{}' -> '{}'", relPath, effectiveRel);
            }

            String code = Files.readString(file, StandardCharsets.UTF_8);
            String language = languageDetector.resolve(null, effectiveRel, code);

            CodeFixRequest fr = CodeFixRequest.builder()
                    .code(code)
                    .language(language)
                    .filePath(effectiveRel)
                    .issues(issues)
                    .targetSeverities(targets)
                    .build();

            log.info("Fixing project file: {} (lang={}, {} issues, {} chars)",
                    effectiveRel, language, issues == null ? 0 : issues.size(), code.length());

            CodeFixResponse resp = fix(fr);
            // Echo back the ORIGINAL path the caller asked for so the UI can match
            // (the path the user clicked / sent us, even if we resolved it leniently).
            resp.setFilePath(relPath);
            return resp;
        } catch (Exception ex) {
            log.warn("Failed to fix {}: {}", relPath, ex.getMessage());
            return CodeFixResponse.builder()
                    .filePath(relPath)
                    .summary("Fix failed: " + ex.getMessage())
                    .error(ex.getMessage())
                    .modified(false)
                    .appliedFixes(List.of())
                    .notes(List.of())
                    .build();
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static List<ReviewIssue.Severity> effectiveTargets(List<ReviewIssue.Severity> requested) {
        if (requested == null || requested.isEmpty()) return DEFAULT_TARGETS;
        return requested;
    }

    private static List<ReviewIssue> filterIssues(List<ReviewIssue> issues, List<ReviewIssue.Severity> targets) {
        if (issues == null) return Collections.emptyList();
        return issues.stream()
                .filter(i -> i != null && i.getSeverity() != null && targets.contains(i.getSeverity()))
                .toList();
    }

    // ------------------------------------------------------------------
    // Apply fixes to disk
    // ------------------------------------------------------------------

    /**
     * Write the fixed code from a previous fix call back to the original files
     * on disk. Each original is backed up first (unless {@code createBackup=false})
     * to {@code <projectRoot>/.buggycode-backup/<timestamp>/...}. Writes are atomic
     * via temp-file-and-rename. Line endings of the original are preserved if the
     * original was CRLF.
     */
    public FixApplyResponse applyToDisk(FixApplyRequest req) throws IOException {
        if (req == null || req.getSourcePath() == null || req.getSourcePath().isBlank()) {
            throw new IllegalArgumentException("sourcePath is required");
        }
        if (req.getFiles() == null || req.getFiles().isEmpty()) {
            throw new IllegalArgumentException("files must not be empty");
        }

        Path root = Paths.get(req.getSourcePath()).toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            throw new IllegalArgumentException("sourcePath is not a directory: " + root);
        }

        boolean createBackup = !Boolean.FALSE.equals(req.getCreateBackup());
        Path backupRoot = null;
        if (createBackup) {
            String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            backupRoot = root.resolve(".buggycode-backup").resolve(ts);
            Files.createDirectories(backupRoot);
        }

        log.info("Applying fixes to disk: root={} files={} backup={}",
                root, req.getFiles().size(), backupRoot);

        List<FixApplyResponse.FixApplyOutcome> outcomes = new ArrayList<>(req.getFiles().size());
        int written = 0;
        int failed = 0;
        for (FixApplyRequest.FixFileApply f : req.getFiles()) {
            FixApplyResponse.FixApplyOutcome o = writeOneFile(root, backupRoot, f);
            outcomes.add(o);
            if (Boolean.TRUE.equals(o.getWritten())) written++;
            else if (o.getWriteError() != null) failed++;
        }

        String backupDirRel = backupRoot == null ? null
                : root.relativize(backupRoot).toString().replace('\\', '/');

        return FixApplyResponse.builder()
                .totalFiles(outcomes.size())
                .writtenCount(written)
                .failedCount(failed)
                .backupDir(backupDirRel)
                .outcomes(outcomes)
                .build();
    }

    private FixApplyResponse.FixApplyOutcome writeOneFile(Path root, Path backupRoot,
                                                          FixApplyRequest.FixFileApply f) {
        try {
            if (f.getFilePath() == null || f.getFilePath().isBlank()) {
                throw new IllegalArgumentException("filePath is blank");
            }
            if (f.getFixedCode() == null) {
                throw new IllegalArgumentException("fixedCode is null");
            }
            String normalizedRel = f.getFilePath().replace('\\', '/');
            Path target = root.resolve(normalizedRel).normalize();
            if (!target.startsWith(root)) {
                throw new IllegalArgumentException("File path escapes project root: " + f.getFilePath());
            }
            if (!Files.isRegularFile(target)) {
                throw new IllegalArgumentException("Target file does not exist: " + f.getFilePath());
            }

            int originalBytes = (int) Files.size(target);
            String originalContent = Files.readString(target, StandardCharsets.UTF_8);

            // Preserve CRLF line endings if the original used them.
            String normalizedFix = f.getFixedCode().replace("\r\n", "\n");
            String toWrite = originalContent.contains("\r\n")
                    ? normalizedFix.replace("\n", "\r\n")
                    : normalizedFix;

            // Backup original before any modification.
            String backupRelPath = null;
            if (backupRoot != null) {
                Path backup = backupRoot.resolve(normalizedRel);
                if (backup.getParent() != null) {
                    Files.createDirectories(backup.getParent());
                }
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
                backupRelPath = root.relativize(backup).toString().replace('\\', '/');
            }

            // Atomic write: write to a temp file in the same directory, then rename.
            Path parent = target.getParent() == null ? root : target.getParent();
            Path temp = Files.createTempFile(parent, ".buggycode-write-", ".tmp");
            try {
                Files.writeString(temp, toWrite, StandardCharsets.UTF_8);
                try {
                    Files.move(temp, target,
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    // Filesystem doesn't support atomic moves across volumes etc; fall back.
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception ex) {
                // Clean up temp if we never made it to the move step.
                try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
                throw ex;
            }

            int newBytes = (int) Files.size(target);
            log.info("Wrote fix: {} (orig={}B, new={}B, backup={})",
                    normalizedRel, originalBytes, newBytes, backupRelPath);

            return FixApplyResponse.FixApplyOutcome.builder()
                    .filePath(f.getFilePath())
                    .written(true)
                    .backupPath(backupRelPath)
                    .originalBytes(originalBytes)
                    .newBytes(newBytes)
                    .build();
        } catch (Exception ex) {
            log.warn("Apply failed for {}: {}", f.getFilePath(), ex.getMessage());
            return FixApplyResponse.FixApplyOutcome.builder()
                    .filePath(f.getFilePath())
                    .written(false)
                    .writeError(ex.getMessage())
                    .build();
        }
    }

    // ------------------------------------------------------------------
    // Commit + push to git
    // ------------------------------------------------------------------

    /**
     * Take a set of AI-fixed files and push them to the remote as a NEW branch.
     * Never touches the base branch.
     */
    public PushFixResponse pushFixes(PushFixRequest req) throws IOException {
        if (req == null || req.getSourceUrl() == null || req.getSourceUrl().isBlank()) {
            throw new IllegalArgumentException("sourceUrl is required");
        }
        if (req.getFiles() == null || req.getFiles().isEmpty()) {
            throw new IllegalArgumentException("files must not be empty");
        }

        String baseRef = blankToNull(req.getGitRef());
        String newBranch = blankToNull(req.getNewBranch()) != null
                ? req.getNewBranch().trim()
                : "buggycode/fix-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String message = blankToNull(req.getCommitMessage()) != null
                ? req.getCommitMessage()
                : "[BuggyCode] AI fix for " + req.getFiles().size()
                        + " file" + (req.getFiles().size() == 1 ? "" : "s");
        String authorName = blankToNull(req.getCommitAuthorName()) != null
                ? req.getCommitAuthorName() : "BuggyCode Bot";
        String authorEmail = blankToNull(req.getCommitAuthorEmail()) != null
                ? req.getCommitAuthorEmail() : "noreply@buggycode.local";

        CredentialsProvider creds = buildCredentials(req.getToken(), req.getUsername());

        Path tempRoot = Files.createTempDirectory("buggycode-push-");
        log.info("Push: cloning {} (ref={}) into {}", req.getSourceUrl(), baseRef, tempRoot);

        Git git = null;
        try {
            var clone = Git.cloneRepository()
                    .setURI(req.getSourceUrl())
                    .setDirectory(tempRoot.toFile())
                    .setCloneAllBranches(false);
            if (baseRef != null) clone.setBranch(baseRef);
            if (creds != null) clone.setCredentialsProvider(creds);
            git = clone.call();

            String actualBase = git.getRepository().getBranch();

            // New branch off the base
            git.checkout().setCreateBranch(true).setName(newBranch).call();
            log.info("Push: created branch {} off {}", newBranch, actualBase);

            // Overwrite each file, mirroring the apply-to-disk logic
            int written = 0;
            for (FixApplyRequest.FixFileApply f : req.getFiles()) {
                if (f == null) continue;
                if (f.getFilePath() == null || f.getFilePath().isBlank() || f.getFixedCode() == null) continue;
                String rel = f.getFilePath().replace('\\', '/');
                Path target = tempRoot.resolve(rel).normalize();
                if (!target.startsWith(tempRoot)) {
                    log.warn("Push: skipping path traversal: {}", f.getFilePath());
                    continue;
                }
                if (!Files.isRegularFile(target)) {
                    log.warn("Push: file not in repo, skipping: {}", rel);
                    continue;
                }
                String originalContent = Files.readString(target, StandardCharsets.UTF_8);
                String normalizedFix = f.getFixedCode().replace("\r\n", "\n");
                String toWrite = originalContent.contains("\r\n")
                        ? normalizedFix.replace("\n", "\r\n")
                        : normalizedFix;
                Files.writeString(target, toWrite, StandardCharsets.UTF_8);
                written++;
            }

            if (written == 0) {
                return PushFixResponse.builder()
                        .success(false)
                        .remoteUrl(req.getSourceUrl())
                        .baseBranch(actualBase)
                        .newBranch(newBranch)
                        .error("No files were written — none of the supplied paths exist in the repo.")
                        .hint("None of the file paths in the request match files in the repository. " +
                              "Paths must be relative to the repo root (e.g. \"src/index.html\", not " +
                              "\"C:\\\\Users\\\\...\\\"). Check that the files you fixed actually live in this repo.")
                        .build();
            }

            // Stage + commit
            git.add().addFilepattern(".").call();
            RevCommit commit = git.commit()
                    .setMessage(message)
                    .setAuthor(authorName, authorEmail)
                    .setCommitter(authorName, authorEmail)
                    .call();
            String sha = commit.getId().getName();
            log.info("Push: committed {} ({} files)", sha, written);

            // Push the new branch
            var pushCmd = git.push()
                    .setRemote("origin")
                    .setRefSpecs(new RefSpec("refs/heads/" + newBranch + ":refs/heads/" + newBranch));
            if (creds != null) pushCmd.setCredentialsProvider(creds);
            Iterable<PushResult> results = pushCmd.call();

            String error = null;
            for (PushResult pr : results) {
                for (RemoteRefUpdate u : pr.getRemoteUpdates()) {
                    RemoteRefUpdate.Status st = u.getStatus();
                    if (st != RemoteRefUpdate.Status.OK && st != RemoteRefUpdate.Status.UP_TO_DATE) {
                        error = "Push rejected by remote: " + st
                                + (u.getMessage() == null ? "" : " — " + u.getMessage());
                        log.warn(error);
                    }
                }
            }
            if (error != null) {
                ErrorHint hint = classifyPushError(error, req.getSourceUrl());
                return PushFixResponse.builder()
                        .success(false)
                        .remoteUrl(req.getSourceUrl())
                        .baseBranch(actualBase)
                        .newBranch(newBranch)
                        .commitSha(sha)
                        .filesWritten(written)
                        .error(error)
                        .hint(hint.message)
                        .fixUrl(hint.fixUrl)
                        .build();
            }

            return PushFixResponse.builder()
                    .success(true)
                    .remoteUrl(req.getSourceUrl())
                    .baseBranch(actualBase)
                    .newBranch(newBranch)
                    .commitSha(sha)
                    .filesWritten(written)
                    .compareUrl(inferCompareUrl(req.getSourceUrl(), actualBase, newBranch))
                    .pushedAt(Instant.now().toString())
                    .build();

        } catch (GitAPIException ex) {
            log.warn("git push failed: {}", ex.getMessage());
            String raw = "git: " + ex.getMessage();
            ErrorHint hint = classifyPushError(raw, req.getSourceUrl());
            return PushFixResponse.builder()
                    .success(false)
                    .remoteUrl(req.getSourceUrl())
                    .baseBranch(baseRef)
                    .newBranch(newBranch)
                    .error(raw)
                    .hint(hint.message)
                    .fixUrl(hint.fixUrl)
                    .build();
        } finally {
            if (git != null) {
                try { git.close(); } catch (Exception ignored) {}
            }
            try {
                FileSystemUtils.deleteRecursively(tempRoot);
            } catch (IOException ex) {
                log.warn("Failed to clean up push temp dir {}: {}", tempRoot, ex.getMessage());
            }
        }
    }

    /** Build credentials from a token, supporting either "token" or "user:token" forms. */
    private static CredentialsProvider buildCredentials(String token, String username) {
        if (token == null || token.isBlank()) return null;
        String t = token.trim();
        String u = (username == null || username.isBlank()) ? null : username.trim();
        if (u == null && t.contains(":")) {
            int colon = t.indexOf(':');
            u = t.substring(0, colon);
            t = t.substring(colon + 1);
        }
        if (u == null || u.isBlank()) {
            // Safe default for GitHub PATs (classic + fine-grained) and GitHub App tokens.
            u = "x-access-token";
        }
        return new UsernamePasswordCredentialsProvider(u, t);
    }

    /** Best-effort compare/PR URL for known hosts. */
    private static String inferCompareUrl(String remoteUrl, String baseBranch, String newBranch) {
        if (remoteUrl == null || baseBranch == null || newBranch == null) return null;
        String r = remoteUrl.trim();
        if (r.endsWith(".git")) r = r.substring(0, r.length() - 4);
        if (r.startsWith("git@")) {
            // git@github.com:owner/repo -> https://github.com/owner/repo
            int colon = r.indexOf(':');
            if (colon > 0) {
                String host = r.substring(r.indexOf('@') + 1, colon);
                r = "https://" + host + "/" + r.substring(colon + 1);
            }
        }
        String lower = r.toLowerCase();
        if (lower.contains("github.com")) {
            return r + "/compare/" + baseBranch + "..." + newBranch + "?expand=1";
        }
        if (lower.contains("gitlab")) {
            return r + "/-/compare/" + baseBranch + "..." + newBranch;
        }
        if (lower.contains("bitbucket.org")) {
            return r + "/branch/" + newBranch;
        }
        return null;
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }

    /**
     * Resolve a relative file path against the project root, defending against
     * directory-traversal AND stale prompts. The model occasionally returns
     * paths prefixed with the temp dir's filesystem name (e.g.
     * {@code git-1131683753131903674/index.html}); if the literal path doesn't
     * exist we strip leading segments one at a time and try again, returning
     * the first match.
     */
    private static ResolvedFile resolveProjectFile(Path root, String relPath) {
        if (relPath == null || relPath.isBlank()) return null;
        String normalized = relPath.replace('\\', '/').replaceAll("^/+", "");
        String[] segments = normalized.split("/");
        for (int start = 0; start < segments.length; start++) {
            String candidateRel = String.join("/",
                    java.util.Arrays.copyOfRange(segments, start, segments.length));
            if (candidateRel.isBlank()) continue;
            Path candidate = root.resolve(candidateRel).normalize();
            if (!candidate.startsWith(root)) continue;
            if (Files.isRegularFile(candidate)) {
                return new ResolvedFile(candidate, candidateRel);
            }
        }
        return null;
    }

    private record ResolvedFile(Path path, String relPath) {}

    /** Small carrier for a user-facing message + optional URL the user can open. */
    private record ErrorHint(String message, String fixUrl) {}

    private static final ErrorHint NO_HINT = new ErrorHint(null, null);

    /**
     * Inspect a git push error and produce an actionable hint for the user.
     * Recognizes the common GitHub / GitLab / Bitbucket failure modes.
     */
    private static ErrorHint classifyPushError(String rawError, String remoteUrl) {
        if (rawError == null) return NO_HINT;
        String e = rawError.toLowerCase();
        boolean isGithub = remoteUrl != null && remoteUrl.toLowerCase().contains("github.com");

        // 1. Token lacks WRITE scope (clone works, push refused). GitHub returns
        //    "git-receive-pack not permitted"; GitLab returns "403". Bitbucket says
        //    "Repository write access required".
        if (e.contains("receive-pack not permitted")
                || e.contains("git-receive-pack not allowed")
                || e.contains("write access required")
                || (e.contains("403") && !e.contains("not authorized"))) {
            return new ErrorHint(
                    "Your token can clone this repo but isn't allowed to push to it. " +
                    "For fine-grained GitHub tokens, edit the token and grant " +
                    "Repository permissions -> Contents: Read and write " +
                    "(and Metadata: Read). " +
                    "For classic GitHub tokens, ensure the 'repo' scope is checked.",
                    isGithub ? "https://github.com/settings/tokens" : null);
        }

        // 2. Auth itself failed — token invalid / expired / wrong format.
        if (e.contains("not authorized")
                || e.contains("authentication is required")
                || e.contains("invalid credentials")
                || e.contains("401")
                || e.contains("bad credentials")) {
            return new ErrorHint(
                    "The remote rejected your credentials. The token may be invalid, " +
                    "expired, or in the wrong format. Paste a fresh Personal Access Token " +
                    "(the value GitHub showed once at creation time).",
                    isGithub ? "https://github.com/settings/tokens" : null);
        }

        // 3. Branch already exists on the remote (and we don't force-push).
        if (e.contains("rejected_nonfastforward")
                || e.contains("non-fast-forward")
                || e.contains("ref-already-exists")
                || e.contains("already exists")) {
            return new ErrorHint(
                    "A branch with this name already exists on the remote. " +
                    "Pick a different branch name (the timestamp default avoids collisions) and try again.",
                    null);
        }

        // 4. Repo not visible — wrong URL, or token can't see it.
        if (e.contains("not found")
                || e.contains("404")
                || e.contains("repository not found")) {
            return new ErrorHint(
                    "The remote returned 'not found'. Double-check the URL is exact " +
                    "(including .git suffix) and that your token has access to this repo. " +
                    "For private repos the token must include this repository in its " +
                    "'Repository access' allow-list.",
                    isGithub ? "https://github.com/settings/tokens" : null);
        }

        // 5. Network / proxy errors.
        if (e.contains("ssl") || e.contains("certificate")
                || e.contains("could not be established")
                || e.contains("unable to access")) {
            return new ErrorHint(
                    "Couldn't establish a secure connection to the remote. " +
                    "If you're on a corporate network, your TLS proxy may be intercepting traffic. " +
                    "Set PROJECT_GIT_INSECURE_SSL=true (already the default) and restart the server.",
                    null);
        }

        return NO_HINT;
    }
}
