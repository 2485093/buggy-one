package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request to review an entire project. The agent accepts the project as
 * either a local folder path, a git URL it will clone, or (via the multipart
 * endpoint) a zip upload.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProjectReviewRequest {

    public enum SourceType { PATH, GIT }

    /** PATH = sourcePath is a local directory. GIT = sourceUrl is a git URL to clone. */
    private SourceType sourceType;

    /** Local folder path (used when sourceType=PATH). */
    private String sourcePath;

    /** Git repository URL (used when sourceType=GIT). */
    private String sourceUrl;

    /** Optional branch / ref to check out when cloning a git source. */
    private String gitRef;

    /** Optional friendly name shown in the response. Defaults to folder/repo name. */
    private String projectName;

    /** Focus areas the reviewer should emphasize. Defaults to a balanced set. */
    private List<String> reviewFocus;

    /** Cap on number of source files included in the review. */
    private Integer maxFiles;
}
