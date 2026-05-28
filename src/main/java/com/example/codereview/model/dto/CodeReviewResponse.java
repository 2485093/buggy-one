package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CodeReviewResponse {

    private String summary;
    private int overallScore;
    private List<ReviewIssue> issues;
    private List<String> positiveAspects;
    private List<String> suggestions;
    private String language;
}
