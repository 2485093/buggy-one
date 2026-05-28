package com.example.codereview.service;

import com.example.codereview.config.GeminiConfig;
import com.example.codereview.exception.GeminiApiException;
import com.example.codereview.model.gemini.GeminiRequest;
import com.example.codereview.model.gemini.GeminiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiService {

    private static final Pattern JSON_FENCE = Pattern.compile(
            "^```(?:json)?\\s*(.*?)\\s*```$", Pattern.DOTALL);

    private final WebClient geminiWebClient;
    private final GeminiConfig geminiConfig;
    private final ObjectMapper objectMapper;

    public <T> T generate(String prompt, Class<T> responseType) {
        return generate(prompt, responseType, 4096);
    }

    /**
     * Generate a structured JSON response from Gemini.
     *
     * @param maxOutputTokens cap on output tokens. Use a larger value (e.g. 16384)
     *                        for project-wide reviews that produce many file entries;
     *                        4096 is fine for single-snippet reviews.
     */
    public <T> T generate(String prompt, Class<T> responseType, int maxOutputTokens) {
        validateApiKey();

        GeminiRequest request = GeminiRequest.builder()
                .contents(List.of(GeminiRequest.Content.builder()
                        .role("user")
                        .parts(List.of(GeminiRequest.Part.builder().text(prompt).build()))
                        .build()))
                .generationConfig(GeminiRequest.GenerationConfig.builder()
                        .temperature(0.2)
                        .topK(40)
                        .topP(0.95)
                        .maxOutputTokens(maxOutputTokens)
                        .responseMimeType("application/json")
                        .build())
                .build();

        List<String> chain = geminiConfig.modelChain();
        if (chain.isEmpty()) {
            throw new GeminiApiException("No Gemini model configured.");
        }

        GeminiApiException lastQuotaError = null;
        for (int i = 0; i < chain.size(); i++) {
            String model = chain.get(i);
            try {
                GeminiResponse response = callModel(model, request);
                if (i > 0) {
                    log.info("Gemini call served by fallback model: {}", model);
                }
                String text = extractText(response);
                String json = stripCodeFences(text);
                return parseJson(json, responseType);
            } catch (GeminiApiException ex) {
                if (isQuotaExhausted(ex)) {
                    log.warn("Model {} quota exhausted; trying next in chain.", model);
                    lastQuotaError = ex;
                    continue;
                }
                throw ex;
            }
        }
        throw new GeminiApiException(
                "All configured Gemini models are quota-exhausted (chain: " + chain
                        + "). Original error: " + (lastQuotaError == null ? "n/a" : lastQuotaError.getMessage()),
                lastQuotaError);
    }

    private GeminiResponse callModel(String model, GeminiRequest request) {
        String uri = "/models/" + model + ":generateContent?key=" + geminiConfig.getApiKey();
        try {
            return geminiWebClient.post()
                    .uri(uri)
                    .bodyValue(request)
                    .retrieve()
                    .onStatus(status -> status.isError(), this::mapErrorStatus)
                    .bodyToMono(GeminiResponse.class)
                    .timeout(Duration.ofSeconds(geminiConfig.getTimeoutSeconds()))
                    .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                            .maxBackoff(Duration.ofSeconds(12))
                            .filter(this::isTransient)
                            .doBeforeRetry(sig -> log.warn(
                                    "Retrying Gemini call to model={} (attempt {}/3) after transient error: {}",
                                    model, sig.totalRetries() + 1,
                                    sig.failure().getMessage() == null ? sig.failure().getClass().getSimpleName()
                                            : sig.failure().getMessage().split("\\n")[0]))
                            .onRetryExhaustedThrow((spec, sig) -> sig.failure()))
                    .block();
        } catch (WebClientResponseException ex) {
            throw new GeminiApiException("Gemini API HTTP error (" + model + "): " + ex.getStatusCode()
                    + " - " + ex.getResponseBodyAsString(), ex);
        } catch (GeminiApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new GeminiApiException("Failed to call Gemini API (" + model + "): " + ex.getMessage(), ex);
        }
    }

    /** Did this failure indicate the daily / per-minute quota is exhausted for this model? */
    private boolean isQuotaExhausted(Throwable t) {
        if (t == null) return false;
        String msg = t.getMessage();
        if (msg == null) return false;
        return msg.contains("RESOURCE_EXHAUSTED")
                || msg.contains("TOO_MANY_REQUESTS")
                || msg.contains("exceeded your current quota")
                || msg.contains("\"code\": 429")
                || msg.contains("429 ");
    }

    private Mono<? extends Throwable> mapErrorStatus(org.springframework.web.reactive.function.client.ClientResponse resp) {
        return resp.bodyToMono(String.class).defaultIfEmpty("")
                .map(body -> new GeminiApiException(
                        "Gemini API returned " + resp.statusCode() + ": " + body));
    }

    /**
     * Decide whether a failure is worth retrying with the SAME model. We deliberately
     * do NOT retry 429 / RESOURCE_EXHAUSTED here — quota errors aren't transient on
     * the free tier; they're a hard daily cap. Quota errors get handled by the
     * model-fallback chain instead (see {@code generate()}).
     */
    private boolean isTransient(Throwable t) {
        if (t == null) return false;
        if (isQuotaExhausted(t)) return false;
        String msg = t.getMessage();
        if (msg != null) {
            if (msg.contains("503") || msg.contains("UNAVAILABLE")) return true;
            if (msg.contains("504") || msg.contains("DEADLINE_EXCEEDED")) return true;
        }
        // Network blips: socket timeouts, premature close
        if (t instanceof java.util.concurrent.TimeoutException) return true;
        if (t instanceof java.io.IOException) return true;
        return false;
    }

    private void validateApiKey() {
        String key = geminiConfig.getApiKey();
        if (key == null || key.isBlank()) {
            throw new GeminiApiException("GEMINI_API_KEY is not configured.");
        }
    }

    private String extractText(GeminiResponse response) {
        if (response == null || response.getCandidates() == null || response.getCandidates().isEmpty()) {
            throw new GeminiApiException("Gemini returned no candidates.");
        }
        GeminiResponse.Candidate candidate = response.getCandidates().get(0);
        if (candidate.getContent() == null
                || candidate.getContent().getParts() == null
                || candidate.getContent().getParts().isEmpty()) {
            throw new GeminiApiException("Gemini candidate had no content parts.");
        }
        String text = candidate.getContent().getParts().get(0).getText();
        if (text == null || text.isBlank()) {
            throw new GeminiApiException("Gemini returned empty text.");
        }
        return text.trim();
    }

    private String stripCodeFences(String text) {
        Matcher m = JSON_FENCE.matcher(text.trim());
        if (m.matches()) {
            return m.group(1).trim();
        }
        return text.trim();
    }

    private <T> T parseJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            log.error("Failed to parse Gemini JSON response. First 200 chars: {}",
                    json.length() > 200 ? json.substring(0, 200) + "..." : json);
            throw new GeminiApiException("Could not parse JSON response from Gemini: " + ex.getOriginalMessage(), ex);
        }
    }
}
