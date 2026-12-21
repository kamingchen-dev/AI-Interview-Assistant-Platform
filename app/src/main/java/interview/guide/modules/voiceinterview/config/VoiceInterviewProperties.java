package interview.guide.modules.voiceinterview.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Voice interview configuration properties
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "app.voice-interview")
public class VoiceInterviewProperties {

    public enum TtsProvider { DASHSCOPE, DEEPSEEK }
    public enum DeepSeekVoice { STELLA, TIDE }

    private TtsProvider ttsProvider = TtsProvider.DASHSCOPE;
    private DeepSeekVoice deepseekVoice = DeepSeekVoice.STELLA;
    @ToString.Exclude
    private String deepseekApiKey;

    private PhaseConfig phase = new PhaseConfig();
    private AliyunConfig aliyun = new AliyunConfig();
    private RateLimitConfig rateLimit = new RateLimitConfig();
    private AudioConfig audio = new AudioConfig();
    private QwenConfig qwen = new QwenConfig();
    private OpeningConfig opening = new OpeningConfig();
    @Valid
    private ContextCompressionConfig contextCompression = new ContextCompressionConfig();

    /**
     * The maximum number of characters (exceeding the sentence boundary) is answered by the single-round interviewer for the interview.
     */
    private int aiQuestionMaxChars = 120;
    /**
     * Whether to enable LLM flow text to be sent down (text before audio) to reduce the waiting time for the first word.
     */
    private boolean llmStreamingEnabled = true;
    /**
     * Fluid text is pushed at a minimum interval (ms) to avoid webSocket being drawn too frequently.
     */
    private int aiStreamPushIntervalMs = 180;
    /**
     * Stream text sends the minimum increment.
     */
    private int aiStreamMinCharsDelta = 12;
    /**
     * The combined TTS call cap (prevent DashScope connection restrictions) is allowed for each session.
     */
    private int maxConcurrentTtsPerSession = 3;
    /**
     * Whether to enable partition audio distribution (all are not done when each TTS is completed).
     */
    private boolean chunkedAudioEnabled = true;
    /**
     * A single TTS synthesizes timeout (seconds), skips the sentence after the time is passed and combines audio with a successful sentence.
     */
    private int ttsTimeoutSeconds = 8;
    /**
     * TTS WebSocket is built long (seconds) to avoid a permanent waiting after SDK fails to shake hands.
     */
    private int ttsConnectTimeoutSeconds = 5;
    /**
     * Whether to heat the initial white audio cache at the start of the application. Default closes to avoid creating cloud TTS calls at startup.
     */
    private boolean openingAudioWarmupEnabled = false;

    @Data
    public static class PhaseConfig {
        private DurationConfig intro = new DurationConfig(3, 5, 8, 2, 5);
        private DurationConfig tech = new DurationConfig(8, 10, 15, 3, 8);
        private DurationConfig project = new DurationConfig(8, 10, 15, 2, 5);
        private DurationConfig hr = new DurationConfig(3, 5, 8, 2, 5);
    }

    @Data
    public static class DurationConfig {
        private int minDuration;
        private int suggestedDuration;
        private int maxDuration;
        private int minQuestions;
        private int maxQuestions;

        public DurationConfig(int min, int suggested, int max, int minQ, int maxQ) {
            this.minDuration = min;
            this.suggestedDuration = suggested;
            this.maxDuration = max;
            this.minQuestions = minQ;
            this.maxQuestions = maxQ;
        }
    }

    @Data
    public static class AliyunConfig {
        private SttConfig stt = new SttConfig();
        private TtsConfig tts = new TtsConfig();
    }

    @Data
    public static class SttConfig {
        private String appKey;
        private String accessKey;
        private String format = "opus";
        private int sampleRate = 16000;
    }

    @Data
    public static class TtsConfig {
        private String appKey;
        private String accessKey;
        private String voice = "xiaoyun";
        private String format = "mp3";
        private int sampleRate = 16000;
    }

    @Data
    public static class RateLimitConfig {
        private int maxPerSession = 10;
        private int maxPerIp = 3;
        private int maxConcurrent = 50;
    }

    @Data
    public static class AudioConfig {
        private String codec = "opus";
        private int sampleRate = 16000;
        private int bitRate = 24000;
        private int channels = 1;
        private int chunkDuration = 2000; // 2 seconds
    }

    @Data
    public static class QwenConfig {
        private AsrConfig asr = new AsrConfig();
        private QwenTtsConfig tts = new QwenTtsConfig();
    }

    @Data
    public static class AsrConfig {
        private String url = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime";
        private String model = "qwen3-asr-flash-realtime";
        private String apiKey;
        private String language = "en";
        private String format = "pcm";
        private int sampleRate = 16000;
        private boolean enableTurnDetection = true;
        private String turnDetectionType = "server_vad";
        private float turnDetectionThreshold = 0.0f;
        private int turnDetectionSilenceDurationMs = 1000;
    }

    @Data
    public static class QwenTtsConfig {
        private String url;
        private String model = "qwen3-tts-flash-realtime";
        private String apiKey;
        private String voice = "Cherry";
        private String format = "pcm";
        private int sampleRate = 24000;
        private String mode = "commit";
        private String languageType = "English";
        private float speechRate = 1.0f;
        private int volume = 60;
    }

    @Data
    public static class OpeningConfig {
        private Map<String, String> skillQuestions = new LinkedHashMap<>();
        private List<String> algorithmSkills = List.of("bytedance-backend", "algorithm");
        private String algorithmQuestion =
            "Choose two data structures and explain when you would use each. Compare their time and space costs.";
        private String backendQuestion =
            "In one minute, describe a backend project. What problem did it solve, and what did you build?";
    }

    @Data
    public static class ContextCompressionConfig {
        /**
         * Whether context compression is enabled. Enerabled=false is the only way to close: returns full history and is used only locally for checking.
         * Hard budget for characters is applied in either mode when enabled=true.
         */
        private boolean enabled = true;
        /**
         * Compressed mode: NONE = non-summation of non-discretionary windows but still hard budget with characters; WINDOW = hard budget with windows + characters;
         * SUMMARY = Summary+ Window+ Character Hard Budget (production default).
         */
        private Mode mode = Mode.SUMMARY;
        /**
         * Number of most recent rounds (sliding window size) retained.
         * Note: The SUMMARY mode retains up to one windowSize + SummaryBatchSize-1 wheel between two abstract batches,
         * Wheels have boundaries; the final hard ceiling for Prompt is guaranteed by the maxHistoryChars character budget.
         */
        @Min(value = 1, message = "windowSize must be at least 1")
        private int windowSize = 20;
        /**
         * An earlier round of each batch overflow triggers an incremental summary consolidation (reduces the frequency of LLM summaries).
         */
        @Min(value = 1, message = "SummaryBatchSize must be greater than 1")
        private int summaryBatchSize = 10;
        /**
         * Budget for the total characters of history: summary characters + characters after recent history formatted < = maxHistoryChars.
         */
        @Min(value = 1, message = "maxHistoryChars must be greater than 0")
        private int maxHistoryChars = 12000;
        /**
         * Abstract character ceiling: summary characters < = maxsumarychars, cut off from the end when exceeded.
         */
        @Min(value = 0, message = "Max Summer Chars cannot be negative.")
        private int maxSummaryChars = 4000;

        /**
         * At least space is to be reserved for recent news after the summary has reached its maximum.
         */
        @AssertTrue(message = "maxHistoryChars must be greater than or equal to maxSummaryChars")
        public boolean isBudgetConsistent() {
            return maxHistoryChars >= maxSummaryChars;
        }

        /**
         * The SUMMARY mode relies on summaries, which must be capped in positive numbers.
         */
        @AssertTrue(message = "SUMMARY mode maxSummaryChars must be greater than 0")
        public boolean isSummaryBudgetPositive() {
            return mode != Mode.SUMMARY || maxSummaryChars > 0;
        }
    }

    public enum Mode {
        NONE, WINDOW, SUMMARY
    }
}
