package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/** Aggregated review for an entire project. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProjectReviewResponse {

    private String projectName;

    /** Total number of source files discovered (before sampling). */
    private Integer totalFiles;

    /** Number of files actually sent to the model for review. */
    private Integer reviewedFiles;

    /** Approximate total lines of code across all discovered source files. */
    private Integer totalLines;

    /** Languages observed, in descending frequency order. */
    private List<String> languages;

    /** Source file count per language. */
    private Map<String, Integer> languageBreakdown;

    /** Project-level executive summary (3-5 sentences). */
    private String overallSummary;

    /** Aggregate health score 1-10. */
    private Integer overallScore;

    /** Top risks across the whole codebase, ordered worst-first. */
    private List<ReviewIssue> topIssues;

    /** Project-level recommendations beyond per-file fixes. */
    private List<String> topSuggestions;

    /** Per-file review entries. */
    private List<FileReview> fileReviews;

    /** Architectural review. */
    private ArchitectureReview architecture;

    /** How the source was ingested (PATH | GIT | ZIP). */
    private String sourceType;
}
