package com.briefready.brief;

import org.springframework.http.ResponseEntity;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Stable API error codes; do not echo client text or exception internals. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes=BriefController.class)
public class BriefApiErrors {
    public record ApiError(String code,String message){}
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalid(){
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT","Check request and clarification lengths and resolution offsets."));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed(){
        return ResponseEntity.badRequest().body(new ApiError("INVALID_JSON","Send a valid JSON request using the documented fields."));
    }
    @ExceptionHandler(TooManyExcerpts.class)
    ResponseEntity<ApiError> tooMany(){
        return ResponseEntity.badRequest().body(new ApiError("TOO_MANY_EXCERPTS","Use no more than 200 sentence or line excerpts per review."));
    }
    @ExceptionHandler(EvidenceLock.InvalidEvidence.class)
    ResponseEntity<ApiError> invalidEvidence(){
        return ResponseEntity.status(503).body(new ApiError("EVIDENCE_VALIDATION_FAILED","The review did not pass evidence validation. Please retry."));
    }
    static final class TooManyExcerpts extends RuntimeException {}
}
