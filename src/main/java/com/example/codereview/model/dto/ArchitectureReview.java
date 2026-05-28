package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Architectural assessment of the whole project. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ArchitectureReview {

    /** High-level architectural style observed (e.g. "Layered Spring MVC", "Hexagonal", ...). */
    private String style;

    /** Notable design patterns or conventions in use. */
    private List<String> patterns;

    /** Layering / module boundaries observation. */
    private String moduleBoundaries;

    /** Things the architecture does well. */
    private List<String> strengths;

    /** Architectural concerns (coupling, layering violations, missing abstractions, etc.). */
    private List<String> concerns;

    /** Concrete architectural recommendations, prioritized. */
    private List<String> recommendations;
}
