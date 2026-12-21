package interview.guide.common.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Error IDs
 */
@Getter
@AllArgsConstructor
public enum ErrorCode {

    // == sync, corrected by elderman == ==========
    BAD_REQUEST(400, "Error in requesting parameter"),
    UNAUTHORIZED(401, "Unauthorized"),
    FORBIDDEN(403, "Prohibition on access"),
    NOT_FOUND(404, "Resources do not exist"),
    METHOD_NOT_ALLOWED(405, "Request method not supported"),
    INTERNAL_ERROR(500, "Internal server error"),

    // == sync, corrected by elderman == @elder_man ==========
    RESUME_NOT_FOUND(2001, "There's no resume."),
    RESUME_PARSE_FAILED(2002, "The resumes have failed to be parsed."),
    RESUME_UPLOAD_FAILED(2003, "Failed to upload curriculum vitae"),
    RESUME_DUPLICATE(2004, "The resume already exists."),
    RESUME_FILE_TYPE_NOT_SUPPORTED(2006, "Unsupported file type"),
    RESUME_ANALYSIS_FAILED(2007, "Resume analysis failed"),
    RESUME_ANALYSIS_NOT_FOUND(2008, "The results of the CV analysis do not exist"),

    // == sync, corrected by elderman == ==========
    INTERVIEW_SESSION_NOT_FOUND(3001, "The interview session does not exist."),
    INTERVIEW_SESSION_EXPIRED(3002, "Interview session expired"),
    INTERVIEW_QUESTION_NOT_FOUND(3003, "There's no question of the interview."),
    INTERVIEW_ALREADY_COMPLETED(3004, "Interview completed"),
    INTERVIEW_EVALUATION_FAILED(3005, "Interview evaluation failed"),
    INTERVIEW_QUESTION_GENERATION_FAILED(3006, "Failed to generate interview questions"),
    INTERVIEW_NOT_COMPLETED(3007, "The interview is not over."),
    INTERVIEW_ANSWER_SAVE_FAILED(3008, "Interview answer save failed"),
    INTERVIEW_QUESTION_INSUFFICIENT(3009, "Insufficient question of qualified interviews"),

    // == sync, corrected by elderman == @elder_man ==========
    STORAGE_UPLOAD_FAILED(4001, "File Upload Failed"),
    STORAGE_DOWNLOAD_FAILED(4002, "File Download Failed"),
    STORAGE_DELETE_FAILED(4003, "File Delete Failed"),

    // == sync, corrected by elderman == ==========
    EXPORT_PDF_FAILED(5001, "PDF Export Failed"),

    // == sync, corrected by elderman == ==========
    KNOWLEDGE_BASE_NOT_FOUND(6001, "Knowledge base does not exist"),
    KNOWLEDGE_BASE_PARSE_FAILED(6002, "The knowledge base file resolution failed"),
    KNOWLEDGE_BASE_QUERY_FAILED(6004, "Knowledge base query failed"),
    KNOWLEDGE_BASE_DELETE_FAILED(6005, "Knowledge base delete failed"),
    KNOWLEDGE_BASE_VECTORIZATION_FAILED(6006, "Knowledge Base Quantification Failed"),

    // == sync, corrected by elderman == @elder_man ==========
    AI_SERVICE_UNAVAILABLE(7001, "AI service is not available for the moment. Please try again later."),
    AI_SERVICE_TIMEOUT(7002, "AI Service response timeout"),
    AI_SERVICE_ERROR(7003, "ASI service call failed"),
    AI_API_KEY_INVALID(7004, "AI service key invalid"),
    AI_RATE_LIMIT_EXCEEDED(7005, "AI Service call frequency limit"),

    // == sync, corrected by elderman == ==========
    RATE_LIMIT_EXCEEDED(8001, "Please try again later."),

    // == sync, corrected by elderman == ==========
    INTERVIEW_SCHEDULE_NOT_FOUND(9001, "There's no interview schedule."),

    // == sync, corrected by elderman == ==========
    VOICE_SESSION_NOT_FOUND(10001, "Voice interview sessions don't exist."),
    VOICE_EVALUATION_FAILED(10004, "Voice interview evaluation failed"),
    VOICE_EVALUATION_NOT_FOUND(10006, "The results of the speech interview do not exist."),

    // == sync, corrected by elderman == @elder_man ==========
    PROVIDER_NOT_FOUND(11001, "LLM Provider does not exist"),
    PROVIDER_ALREADY_EXISTS(11002, "LLM Provider already exists"),
    PROVIDER_CONFIG_READ_FAILED(11004, "Reading Provider Configuration Failed"),
    PROVIDER_CONFIG_WRITE_FAILED(11005, "Failed to write to Provider configuration"),
    PROVIDER_TEST_FAILED(11006, "Failed to test Provider connectivity"),
    PROVIDER_DEFAULT_CANNOT_DELETE(11007, "Default Provider cannot be deleted"),
    MODULE_NOT_FOUND(11008, "Module does not exist"),
    VOICE_CONFIG_READ_FAILED(11009, "Failed to read voice service configuration"),
    VOICE_CONFIG_WRITE_FAILED(11010, "Failed to write voice service configuration"),
    VOICE_CONFIG_TEST_FAILED(11011, "Voice service connectivity test failed");

    private final Integer code;
    private final String message;
}
