package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Asks the server to take a set of AI-fixed files and push them back to a git
 * remote as a NEW branch (never overwrites the base branch).
 *
 * <p>Workflow on the backend:</p>
 * <ol>
 *   <li>Clone {@code sourceUrl} (with optional PAT credentials) to a temp dir</li>
 *   <li>Check out {@code gitRef} (defaults to the repo's HEAD)</li>
 *   <li>Create branch {@code newBranch} (auto-generated when blank)</li>
 *   <li>Overwrite each file in {@code files} with its {@code fixedCode}</li>
 *   <li>Stage + commit with {@code commitMessage}</li>
 *   <li>Push the new branch to {@code origin}</li>
 *   <li>Clean up the temp clone</li>
 * </ol>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PushFixRequest {

    /** Git URL to clone and push to. Same URL used in the original review. */
    private String sourceUrl;

    /** Base branch to fork from (e.g. {@code "main"}). Null = repo default. */
    private String gitRef;

    /**
     * Personal Access Token. Required for any private repo and most public-repo
     * pushes. Sent over HTTPS to the local server only; never persisted on disk.
     * Accepts either {@code "<token>"} or {@code "<user>:<token>"}.
     */
    private String token;

    /** Optional username; only needed when the host requires a non-default user. */
    private String username;

    /** Target branch name. Defaults to {@code buggycode/fix-<timestamp>} when blank. */
    private String newBranch;

    private String commitMessage;
    private String commitAuthorName;
    private String commitAuthorEmail;

    /** Files to overwrite. Same shape as {@link FixApplyRequest.FixFileApply}. */
    private List<FixApplyRequest.FixFileApply> files;
}
