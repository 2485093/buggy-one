package com.example.codereview.service;

import com.example.codereview.model.dto.ProjectReviewRequest;
import com.example.codereview.model.dto.ProjectReviewResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Orchestrates project-wide reviews: ingest → walk → build prompt → Gemini → response.
 *
 * <p>Strategy: one consolidated Gemini call that returns per-file reviews,
 * architecture analysis, and a project-level summary in a single JSON document.
 * We pack the most important source files into the prompt up to a char budget.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectReviewService {

    @Value("${project-review.max-files:25}")
    private int defaultMaxFiles;

    @Value("${project-review.max-total-chars:60000}")
    private int maxTotalChars;

    @Value("${project-review.max-file-chars:8000}")
    private int maxFileChars;

    @Value("${project-review.max-output-tokens:16384}")
    private int maxOutputTokens;

    private final ProjectIngestService ingestService;
    private final PromptBuilderService promptBuilder;
    private final GeminiService geminiService;

    public ProjectReviewResponse reviewFolder(ProjectReviewRequest request) throws IOException {
        ProjectIngestService.IngestResult ingest = ingestService.fromFolder(request.getSourcePath());
        return reviewAndCleanup(ingest, request);
    }

    public ProjectReviewResponse reviewGit(ProjectReviewRequest request) throws IOException {
        ProjectIngestService.IngestResult ingest = ingestService.fromGit(request.getSourceUrl(), request.getGitRef());
        return reviewAndCleanup(ingest, request);
    }

    public ProjectReviewResponse reviewZip(MultipartFile zip, ProjectReviewRequest request) throws IOException {
        ProjectIngestService.IngestResult ingest = ingestService.fromZip(zip);
        return reviewAndCleanup(ingest, request);
    }

    // ------------------------------------------------------------------

    private ProjectReviewResponse reviewAndCleanup(ProjectIngestService.IngestResult ingest, ProjectReviewRequest request) throws IOException {
        try {
            return doReview(ingest, request);
        } finally {
            ingestService.cleanup(ingest);
        }
    }

    private ProjectReviewResponse doReview(ProjectIngestService.IngestResult ingest, ProjectReviewRequest request) throws IOException {
        int maxFiles = (request.getMaxFiles() != null && request.getMaxFiles() > 0) ? request.getMaxFiles() : defaultMaxFiles;
        // Use a stable project name as the tree label so the model doesn't see
        // (and prefix) the temp dir's filesystem name like "git-1131683753131903674".
        String labelForPrompt = firstNonBlank(request.getProjectName(), ingest.projectName(), "project");

        ProjectIngestService.CollectResult collected = ingestService.collect(
                ingest.root(), labelForPrompt, maxFiles, maxFileChars, maxTotalChars);

        if (collected.sampledFiles().isEmpty()) {
            throw new IllegalArgumentException(
                    "No reviewable source files found under " + ingest.root()
                            + " (discovered " + collected.totalDiscoveredFiles() + " candidates)");
        }

        String projectName = labelForPrompt;

        log.info("Project review: name={} sampled={}/{} languages={} totalLines={}",
                projectName,
                collected.sampledFiles().size(), collected.totalDiscoveredFiles(),
                collected.languageBreakdown(), collected.totalLines());

        List<PromptBuilderService.ProjectFileBlock> blocks = new ArrayList<>(collected.sampledFiles().size());
        for (ProjectIngestService.SourceFile f : collected.sampledFiles()) {
            blocks.add(new PromptBuilderService.ProjectFileBlock(f.relativePath(), f.language(), f.content()));
        }

        String prompt = promptBuilder.buildProjectReviewPrompt(
                projectName,
                collected.fileTree(),
                blocks,
                collected.languageBreakdown(),
                collected.totalDiscoveredFiles(),
                collected.totalLines(),
                request.getReviewFocus()
        );

        log.info("Project review prompt size: {} chars", prompt.length());

        ProjectReviewResponse response = geminiService.generate(prompt, ProjectReviewResponse.class, maxOutputTokens);

        // Fill in fields the model doesn't know about
        response.setProjectName(projectName);
        response.setTotalFiles(collected.totalDiscoveredFiles());
        response.setReviewedFiles(collected.sampledFiles().size());
        response.setTotalLines(collected.totalLines());
        response.setLanguageBreakdown(collected.languageBreakdown());
        response.setLanguages(sortedLanguages(collected.languageBreakdown()));
        response.setSourceType(ingest.sourceType());
        return response;
    }

    private static List<String> sortedLanguages(Map<String, Integer> breakdown) {
        return breakdown.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .toList();
    }

    private static String firstNonBlank(String... vals) {
        for (String v : vals) if (v != null && !v.isBlank()) return v;
        return "";
    }
}
