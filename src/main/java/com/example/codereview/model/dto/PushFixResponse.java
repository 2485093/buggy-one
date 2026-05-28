package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Outcome of a {@link PushFixRequest}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PushFixResponse {

    /** True iff the push reached the remote successfully. */
    private Boolean success;

    private String remoteUrl;

    /** The branch the new commit was based off (resolved from {@code gitRef}). */
    private String baseBranch;

    /** The branch name on the remote that now holds the AI fix commit. */
    private String newBranch;

    /** SHA of the AI fix commit. */
    private String commitSha;

    /** Number of files actually overwritten in the working tree before commit. */
    private Integer filesWritten;

    /**
     * Best-effort URL the user can open to review the diff and open a PR.
     * Recognizes GitHub, GitLab, and Bitbucket; null otherwise.
     */
    private String compareUrl;

    /** ISO-8601 timestamp of the push. */
    private String pushedAt;

    /** Populated when {@link #success} is false. Raw message from JGit / transport. */
    private String error;

    /**
     * Actionable hint for the user when something went wrong (e.g. "Your token
     * needs Contents: Write"). Safe to surface in the UI verbatim.
     */
    private String hint;

    /**
     * URL to documentation/settings the user can open to fix the problem.
     * For example, the GitHub PAT settings page when the token lacks scope.
     */
    private String fixUrl;
}
