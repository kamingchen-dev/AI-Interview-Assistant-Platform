package interview.guide.common.log;

/**
 * Anomalous log message simplifier.
 *
 * <p>SDK and upstream services may revert requests, Prompt clips to unusual message, recording a direct privacy risk.
 * Uniformly saves only the abnormal type. The original anomaly message, cause and selected exception may be re-introverted to the user input, but the user input is not available,
 * Therefore, no direct access to logs; use when stacking is required {@link #forLogging(Throwable)} Generate a copy of the desensitization.
 */
public final class ErrorLogSanitizer {

    private ErrorLogSanitizer() {
    }

    /**
     * Output only an unusual class name, not a message that may contain Prompt, transliteration or the body of the document.
     */
    public static String summarize(Throwable e) {
        if (e == null) {
            return "unknown";
        }
        return e.getClass().getSimpleName();
    }

    /**
     * Sets the free text from the external service back to a fixed tag, avoiding the echoing of the text or user input.
     */
    public static String summarize(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        return "external-error";
    }

    /**
     * returns an unusual copy that can be safely recorded as the last parameter of SLF4J.
     *
     * <p>The copy retains the original caller to locate the code, but discards the original message, cause and submitted exit.
     */
    public static Throwable forLogging(Throwable error) {
        String errorType = error == null ? "unknown" : error.getClass().getSimpleName();
        SanitizedLogException sanitized = new SanitizedLogException(errorType);
        if (error != null) {
            sanitized.setStackTrace(error.getStackTrace());
        }
        return sanitized;
    }

    private static final class SanitizedLogException extends Exception {

        private SanitizedLogException(String errorType) {
            super("sanitized-error type=" + errorType, null, false, true);
        }
    }
}
