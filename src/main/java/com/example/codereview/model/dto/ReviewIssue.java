package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReviewIssue {

    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }

    private Severity severity;
    private String category;
    private Integer lineNumber;
    private String description;
    private String suggestion;
}
