package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Per-file review entry inside a {@link ProjectReviewResponse}. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FileReview {

    /** Path relative to the project root. */
    private String filePath;

    private String language;

    /** Short description of the file's role in the project. */
    private String summary;

    /** 1-10 score for this file. */
    private Integer score;

    private List<ReviewIssue> issues;
}
