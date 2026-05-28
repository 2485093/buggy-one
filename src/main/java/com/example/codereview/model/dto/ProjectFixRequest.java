package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Asks the agent to fix issues across a list of files in a project.
 * The project is re-ingested (folder walked or git cloned again) so the
 * backend can read each file fresh from disk.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProjectFixRequest {

    /**
     * <ul>
     *   <li>{@code PATH} — re-ingest a local folder on disk</li>
     *   <li>{@code GIT}  — re-clone the repository to read each file</li>
     *   <li>{@code INLINE} — caller supplies each file's content directly in
     *       {@link #fileContents}. Used for ZIP-sourced reviews where the
     *       original temp dir is already gone — the browser holds the zip
     *       and feeds the contents back in for fixing.</li>
     * </ul>
     */
    public enum SourceType { PATH, GIT, INLINE }

    private SourceType sourceType;

    /** Local folder path (PATH source type). */
    private String sourcePath;

    /** Git URL (GIT source type). */
    private String sourceUrl;

    /** Optional branch / ref (GIT source type). */
    private String gitRef;

    /** Optional friendly project name (echoed back in the response). */
    private String projectName;

    /**
     * Map of relative-file-path → issues to fix in that file. Only files in
     * this map are processed. Paths must use forward slashes and be relative
     * to the project root.
     */
    private Map<String, List<ReviewIssue>> fileIssues;

    /**
     * For {@code sourceType=INLINE} only. Map of relative-file-path →
     * full file content. Keys must match the {@link #fileIssues} keys.
     */
    private Map<String, String> fileContents;

    /** Severities to fix. Defaults to {@code [CRITICAL, HIGH]} when null/empty. */
    private List<ReviewIssue.Severity> targetSeverities;
}
