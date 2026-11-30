package com.moru.server.domain.routine.service.command.AI;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moru.server.global.config.GeminiRoutineProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
final class GeminiRoutineDiagnostics {

    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();
    private static final int MAX_ERROR_BYTES = 16 * 1024;
    private static final Pattern MODEL_NAME = Pattern.compile("gemini-[A-Za-z0-9._-]{1,96}");
    private static final Set<String> ERROR_STATUSES = Set.of(
            "ABORTED", "CANCELLED", "DEADLINE_EXCEEDED", "FAILED_PRECONDITION", "INTERNAL",
            "INVALID_ARGUMENT", "NOT_FOUND", "OUT_OF_RANGE", "PERMISSION_DENIED", "RESOURCE_EXHAUSTED",
            "UNAUTHENTICATED", "UNAVAILABLE", "UNIMPLEMENTED", "UNKNOWN");
    private static final Set<String> ERROR_REASONS = Set.of(
            "API_KEY_INVALID", "API_KEY_SERVICE_BLOCKED", "API_KEY_HTTP_REFERRER_BLOCKED",
            "API_KEY_IP_ADDRESS_BLOCKED", "BILLING_DISABLED", "CONSUMER_INVALID", "MODEL_NOT_FOUND",
            "RATE_LIMIT_EXCEEDED", "SERVICE_DISABLED");

    private final String operation;
    private final String model;

    GeminiRoutineDiagnostics(String operation, GeminiRoutineProperties properties) {
        this.operation = operation;
        String configuredModel = properties.model();
        if (!StringUtils.hasText(configuredModel)) {
            model = "UNSET";
        } else {
            model = MODEL_NAME.matcher(configuredModel).matches() ? configuredModel : "UNRECOGNIZED";
        }
    }

    boolean isConfigured(GeminiRoutineProperties properties) {
        boolean keyConfigured = StringUtils.hasText(properties.apiKey());
        boolean modelConfigured = StringUtils.hasText(properties.model());
        if (!keyConfigured || !modelConfigured) {
            log.warn("Gemini routine. operation={} model={} outcome=configuration_error keyConfigured={} modelConfigured={}",
                    operation, model, keyConfigured, modelConfigured);
        }
        return keyConfigured && modelConfigured;
    }

    void httpFailure(RestClientResponseException exception, long startedAt) {
        JsonNode error = readError(exception.getResponseBodyAsByteArray());
        String status = allowedValue(error.path("status").asText(), ERROR_STATUSES);
        String reason = "UNKNOWN";
        for (JsonNode detail : error.path("details")) {
            if ("type.googleapis.com/google.rpc.ErrorInfo".equals(detail.path("@type").asText())) {
                String category = detail.path("reason").asText();
                if (ERROR_REASONS.contains(category)) {
                    reason = category;
                    break;
                }
            }
        }
        log.warn("Gemini routine. operation={} model={} outcome=http_error upstreamStatus={} googleStatus={} googleReason={} durationMs={}",
                operation, model, exception.getStatusCode().value(), status, reason, elapsedMillis(startedAt));
    }

    void clientFailure(RestClientException exception, long startedAt) {
        String outcome = exception instanceof ResourceAccessException ? "transport_error" : "client_error";
        log.warn("Gemini routine. operation={} model={} outcome={} causeType={} durationMs={}",
                operation, model, outcome, exception.getMostSpecificCause().getClass().getSimpleName(),
                elapsedMillis(startedAt));
    }

    void parseFailure(String reason, int upstreamStatus, long startedAt) {
        log.warn("Gemini routine. operation={} model={} outcome=parse_error upstreamStatus={} reason={} durationMs={}",
                operation, model, upstreamStatus, reason, elapsedMillis(startedAt));
    }

    void success(int upstreamStatus, int itemCount, long startedAt) {
        log.info("Gemini routine. operation={} model={} outcome=success upstreamStatus={} itemCount={} durationMs={}",
                operation, model, upstreamStatus, itemCount, elapsedMillis(startedAt));
    }

    private static JsonNode readError(byte[] response) {
        if (response.length > 0 && response.length <= MAX_ERROR_BYTES) {
            try {
                JsonNode root = ERROR_MAPPER.readTree(response);
                if (root != null) {
                    return root.path("error");
                }
            } catch (IOException ignored) {
                // Non-JSON responses still have a usable HTTP status.
            }
        }
        return ERROR_MAPPER.getNodeFactory().missingNode();
    }

    private static String allowedValue(String value, Set<String> allowedValues) {
        return allowedValues.contains(value) ? value : "UNKNOWN";
    }

    private static long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
