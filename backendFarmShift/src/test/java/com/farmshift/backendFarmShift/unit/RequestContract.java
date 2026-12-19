package com.farmshift.backendFarmShift.unit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the same request binding and Jakarta validation used at the Spring MVC boundary. */
public final class RequestContract {

    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();

    private RequestContract() {
    }

    public enum Outcome {
        ACCEPTED, VIOLATION, BINDING_ERROR
    }

    public static <T> void check(Class<T> requestType, String baseline, String changes,
                                 Outcome outcome, String property) throws JsonProcessingException {
        var request = (ObjectNode) MAPPER.readTree(baseline);
        request.setAll((ObjectNode) MAPPER.readTree(changes));
        var json = MAPPER.writeValueAsString(request);
        switch (outcome) {
            case ACCEPTED -> accepts(requestType, json);
            case VIOLATION -> rejects(requestType, json, property);
            case BINDING_ERROR -> cannotBind(requestType, json, property);
        }
    }

    /** Checks both the API limit and the overlong input from an input-control scenario. */
    public static <T> void assertTextLimit(Class<T> requestType, String baseline, String property,
                                           int limit, int overlongLength) throws JsonProcessingException {
        var valid = MAPPER.createObjectNode().put(property, "a".repeat(limit));
        var invalid = MAPPER.createObjectNode().put(property, "a".repeat(overlongLength));
        check(requestType, baseline, valid.toString(), Outcome.ACCEPTED, property);
        check(requestType, baseline, invalid.toString(), Outcome.VIOLATION, property);
    }

    public static <T> void accepts(Class<T> requestType, String json) throws JsonProcessingException {
        assertValid(MAPPER.readValue(json, requestType));
    }

    public static void assertValid(Object request) {
        var violations = VALIDATORS.getValidator().validate(request);
        assertTrue(violations.isEmpty(), () -> "Unexpected violations: " + violations);
    }

    public static <T> void rejects(Class<T> requestType, String json, String property)
            throws JsonProcessingException {
        assertViolation(MAPPER.readValue(json, requestType), property);
    }

    public static void assertViolation(Object request, String property) {
        var paths = VALIDATORS.getValidator().validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
        assertTrue(paths.contains(property),
                () -> "Expected violation on '" + property + "', found " + paths);
    }

    public static <T> void cannotBind(Class<T> requestType, String json, String property) {
        var exception = assertThrows(JsonMappingException.class, () -> MAPPER.readValue(json, requestType));
        assertTrue(exception.getPath().stream().anyMatch(ref -> property.equals(ref.getFieldName())),
                exception::getPathReference);
    }
}
