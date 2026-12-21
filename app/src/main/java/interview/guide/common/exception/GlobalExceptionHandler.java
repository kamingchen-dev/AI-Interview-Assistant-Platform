package interview.guide.common.exception;

import interview.guide.common.log.ErrorLogSanitizer;

import interview.guide.common.result.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.net.SocketTimeoutException;
import java.util.stream.Collectors;

/**
 * Global anomaly processor
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Operations exception
     */
    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleBusinessException(BusinessException e) {
        log.warn("Business anomaly: code={}", e.getCode());
        return Result.error(e.getCode(), e.getMessage());
    }

    /**
     * Process Parameter Validation Abnormal
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleValidationException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        log.warn("Parameter check failed: {}", message);
        return Result.error(ErrorCode.BAD_REQUEST, message);
    }

    /**
     * Handle the binding anomalies.
     */
    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleBindException(BindException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        log.warn("Parameter binding failed: {}", message);
        return Result.error(ErrorCode.BAD_REQUEST, message);
    }

    /**
     * Processing file upload size anomaly
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e) {
        log.warn("File upload size limit: {}", ErrorLogSanitizer.summarize(e));
        return Result.error(ErrorCode.BAD_REQUEST, "File size exceeded limit");
    }

    /**
     * Deal with illegal parameters abnormalities
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleIllegalArgumentException(IllegalArgumentException e) {
        log.warn("Illegal parameters: {}", ErrorLogSanitizer.summarize(e));
        return Result.error(ErrorCode.BAD_REQUEST, e.getMessage());
    }

    /**
     * Process ASI service network anomalies (SSL handshake failed, connections timed out, etc.)
     * Unifiedly returns HTTP 200, distinguishing the exception type by business error code
     */
    @ExceptionHandler(ResourceAccessException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleResourceAccessException(ResourceAccessException e) {
        log.error("AI service connection failed: {}", ErrorLogSanitizer.summarize(e),
            ErrorLogSanitizer.forLogging(e));

        return switch (e.getCause()) {
            case SocketTimeoutException ignored ->
                Result.error(ErrorCode.AI_SERVICE_TIMEOUT, "AI Service response timed out. Please try again later.");
            case null, default -> {
                String message = e.getMessage();
                if (message != null && message.contains("handshake")) {
                    yield Result.error(ErrorCode.AI_SERVICE_UNAVAILABLE, "AI service connection failed (network instability), please check the network or try again later");
                }
                yield Result.error(ErrorCode.AI_SERVICE_UNAVAILABLE, "AI service is not available for the moment. Please try again later.");
            }
        };
    }

    /**
     * Process AI service calls abnormal
     * Unifiedly returns HTTP 200, distinguishing the exception type by business error code
     */
    @ExceptionHandler(RestClientException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleRestClientException(RestClientException e) {
        log.error("AI service call failed: {}", ErrorLogSanitizer.summarize(e),
            ErrorLogSanitizer.forLogging(e));

        return switch (e.getMessage()) {
            case null -> Result.error(ErrorCode.AI_SERVICE_ERROR, "The AI service call failed. Please try again later");
            case String m when m.contains("401") || m.contains("Unauthorized") ->
                Result.error(ErrorCode.AI_API_KEY_INVALID, "AI service key is invalid. Please contact administrator");
            case String m when m.contains("429") || m.contains("Too Many Requests") ->
                Result.error(ErrorCode.AI_RATE_LIMIT_EXCEEDED, "AI services are called too often. Please try again later.");
            default -> Result.error(ErrorCode.AI_SERVICE_ERROR, "The AI service call failed. Please try again later");
        };
    }

    /**
     * Process 404 - Resource Not Found Unusual
     */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleNoResourceFoundException(org.springframework.web.servlet.resource.NoResourceFoundException e) {
        log.warn("Resources not found: {}", e.getResourcePath());
        return Result.error(ErrorCode.NOT_FOUND, "API interface does not exist");
    }

    /**
     * The approach to requests does not support anomalies
     */
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleHttpRequestMethodNotSupportedException(org.springframework.web.HttpRequestMethodNotSupportedException e) {
        log.warn("The request method is not supported: {} {}", e.getMethod(), e.getSupportedHttpMethods());
        return Result.error(ErrorCode.METHOD_NOT_ALLOWED, "The request method is not supported: " + e.getMethod());
    }

    /**
     * Deal with other unknown anomalies
     * Unifiedly returns HTTP 200, distinguishing the exception type by business error code
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.OK)
    public Result<Void> handleException(Exception e) {
        log.error("System anomaly: {}", ErrorLogSanitizer.summarize(e),
            ErrorLogSanitizer.forLogging(e));
        return Result.error(ErrorCode.INTERNAL_ERROR, "The system is busy. Please try again later.");
    }
}
