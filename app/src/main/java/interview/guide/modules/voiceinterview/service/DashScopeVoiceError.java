package interview.guide.modules.voiceinterview.service;

import com.google.gson.JsonObject;
import interview.guide.common.log.ErrorLogSanitizer;

public final class DashScopeVoiceError extends IllegalStateException {

  private final String code;

  private DashScopeVoiceError(String code, String message) {
    super(message);
    this.code = code;
  }

  static String field(JsonObject object, String name, String fallback) {
    var value = object.get(name);
    return value != null && value.isJsonPrimitive() ? value.getAsString() : fallback;
  }

  static DashScopeVoiceError fromEvent(JsonObject event) {
    var body = event.has("error") && event.get("error").isJsonObject()
        ? event.getAsJsonObject("error") : event;
    String code = field(body, "code", "unknown");
    String message = "Arrearage".equalsIgnoreCase(code)
        ? "DashScope denied access. Check the account status and available voice quota."
        : ErrorLogSanitizer.summarize(field(body, "message", "The voice provider rejected the request."));
    return new DashScopeVoiceError(code, message);
  }

  public boolean isConfigurationProblem() {
    return "Arrearage".equalsIgnoreCase(code) || "InvalidApiKey".equalsIgnoreCase(code);
  }
}
