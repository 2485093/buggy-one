package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Aggregated result of a project-wide fix pass. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProjectFixResponse {

    private String projectName;

    /** Per-file fix results, one entry per file in the request. */
    private List<CodeFixResponse> fixedFiles;

    /** Number of files processed. */
    private Integer totalFiles;

    /** Files whose code actually changed. */
    private Integer modifiedCount;

    /** Files whose code didn't change (no targeted issues, or model declined). */
    private Integer unchangedCount;

    /** Files where the fix call itself failed. */
    private Integer failedCount;

    /** One-line summary suitable for a toast or PR comment. */
    private String summary;

    /** Echoed source type for the UI. */
    private String sourceType;
}
