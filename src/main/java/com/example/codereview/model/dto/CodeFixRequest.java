package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Asks the agent to fix the given issues in the provided code.
 * Used both standalone (snippet fix) and as a per-file unit inside a
 * project fix.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CodeFixRequest {

    /** The current source code that should be patched. */
    private String code;

    /** Programming language (helps the model produce idiomatic fixes). */
    private String language;

    /** Optional relative file path. Used when fixing a project file. */
    private String filePath;

    /** Issues found by a prior review. The model is asked to fix the targeted ones. */
    private List<ReviewIssue> issues;

    /**
     * Severities to fix. Defaults to {@code [CRITICAL, HIGH]} when null/empty.
     * Anything outside this list is left untouched by the model.
     */
    private List<ReviewIssue.Severity> targetSeverities;
}
