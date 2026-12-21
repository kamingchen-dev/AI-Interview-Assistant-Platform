package interview.guide.modules.voiceinterview.context;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.log.ErrorLogSanitizer;
import interview.guide.modules.voiceinterview.config.VoiceInterviewProperties;
import interview.guide.modules.voiceinterview.model.VoiceInterviewMessageEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A voice interview context compressor.
 *
 * <p>Compress the full dialogue history to "Recent window original + early cycle rolling summary" to avoid long sessions
 * The risk of open growth and context spilles over each round of complete re-recording to LLM.
 *
 * <p>Design elements (for details, docs/speak interview context compression_technical programme design.md):
 * <ul>
 *   <li>Eabled=false: Completely closed (only closed, only locally checked), returning to all history</li>
 *   <li>Mode=NONE: No summary, no window, but still hard budget for characters</li>
 *   <li>mode=WINDOW: Only recent windowSize wheel hard budget is maintained, without calling LLM</li>
 *   <li>Mode=SUMMARY: Recent Window Original + Early Rounding Summary (triggered by submaryBatchSize) + Hard Budget</li>
 * </ul>
 */
@Slf4j
@Component
public class VoiceContextCompressor {

    private final LlmProviderRegistry llmProviderRegistry;
    private final VoiceInterviewProperties properties;
    private final PromptTemplate summaryPromptTemplate;

    public VoiceContextCompressor(LlmProviderRegistry llmProviderRegistry,
                                  VoiceInterviewProperties properties,
                                  ResourceLoader resourceLoader) {
        this.llmProviderRegistry = llmProviderRegistry;
        this.properties = properties;
        this.summaryPromptTemplate = loadTemplate(resourceLoader);
    }

    /**
     * Compressed history of dialogue.
     *
     * @param turns         All dialogue rounds (excluding SUMMARY lines), in the sequence of meetingsNum ascending
     * @param cachedSummary Lasting the existing summary (possibly nud)
     * @param coveredTurns  Number of rounds covered by the summary (for incremental consolidation to avoid duplication of summaries)
     * @return Compressed result:summary (possibly nud), recent (reserved recent), covered Turners, changed
     */
    public CompressedHistory compress(List<VoiceInterviewMessageEntity> turns,
                                       String cachedSummary, int coveredTurns) {
        return compress(turns, cachedSummary, coveredTurns, null);
    }

    /**
     * Compress the history of dialogue using the session-designated LLM provider.
     */
    public CompressedHistory compress(List<VoiceInterviewMessageEntity> turns,
                                       String cachedSummary, int coveredTurns,
                                       String llmProvider) {
        var cfg = properties.getContextCompression();
        // Eabled=file is the only way to close: no compression, no hard budget for characters, return full volume (for local check only)
        if (!cfg.isEnabled()) {
            return new CompressedHistory(null, turns, turns.size(), false);
        }

        // The NONE mode is not summarized and does not cut windows, but still implements the character hard budget.
        if (cfg.getMode() == VoiceInterviewProperties.Mode.NONE) {
            List<VoiceInterviewMessageEntity> budgeted = applyCharBudget(null, turns);
            return new CompressedHistory(null, budgeted, 0, false);
        }

        if (cfg.getMode() == VoiceInterviewProperties.Mode.WINDOW) {
            int start = Math.max(0, turns.size() - cfg.getWindowSize());
            return new CompressedHistory(null, applyCharBudget(null, turns.subList(start, turns.size())), 0, false);
        }

        // Loader has excluded messages covered by the summary; local lists do not represent no old summaries in the window.
        if (turns.size() <= cfg.getWindowSize()) {
            String summary = truncateSummary(VoiceInterviewMessageEntity.trimToNull(cachedSummary));
            return new CompressedHistory(summary, applyCharBudget(summary, turns), 0, false);
        }

        int total = turns.size();
        int window = cfg.getWindowSize();
        int earlyCount = total - window;
        String summary = cachedSummary;
        boolean changed = false;
        boolean summaryFailed = false;
        int effectiveCoveredTurns = VoiceInterviewMessageEntity.trimToNull(cachedSummary) == null
            ? 0
            : Math.min(Math.max(coveredTurns, 0), earlyCount);

        if (cfg.getMode() == VoiceInterviewProperties.Mode.SUMMARY
                && earlyCount > effectiveCoveredTurns
                && earlyCount - effectiveCoveredTurns >= cfg.getSummaryBatchSize()) {
            // Only incremental summary of "early rounds not covered" is combined to avoid calling LLM per round
            // EarlyCount > covered Turns defense upstream dirty data (e.g. damaged SUMMARY line), avoid sublist(frog > to) dropping anomalies
            List<String> earlyTurns = formatRecent(turns.subList(effectiveCoveredTurns, earlyCount));
            String newSummary = summarize(cachedSummary, earlyTurns, llmProvider);
            if (newSummary == null) {
                // Abstract generation failed: old digests were retained and old digests were not downgraded to WINDOW; full history is not allowed
                summaryFailed = true;
            } else {
                // The text also indicates that the instalment has been processed; the changed also indicates that the coverage of the border needs to be sustained.
                summary = newSummary;
                effectiveCoveredTurns = earlyCount;
                changed = true;
            }
        }

        int recentStart = cfg.getMode() == VoiceInterviewProperties.Mode.SUMMARY && !summaryFailed
            ? effectiveCoveredTurns
            : earlyCount;
        String budgetedSummary = truncateSummary(summary);
        List<VoiceInterviewMessageEntity> recent =
            applyCharBudget(budgetedSummary, turns.subList(recentStart, total));
        return new CompressedHistory(budgetedSummary, recent, effectiveCoveredTurns, changed);
    }

    /**
     * Cut off from the tail and mark when the abstract exceeds the maxSummaryChars.
     */
    private String truncateSummary(String summary) {
        if (summary == null) {
            return null;
        }
        int max = properties.getContextCompression().getMaxSummaryChars();
        if (max <= 0 || summary.length() <= max) {
            return summary;
        }
        String marker = "(summary truncated)";
        int keep = Math.max(0, max - marker.length());
        return summary.substring(0, keep) + marker;
    }

    /**
     * Character hard budget: summary character + number of characters after recent history formatting < = maxHistoryChars.
     * The time has passed to delete the first recent news and to keep the latest information.
     */
    private List<VoiceInterviewMessageEntity> applyCharBudget(String summary,
                                                              List<VoiceInterviewMessageEntity> recent) {
        int max = properties.getContextCompression().getMaxHistoryChars();
        if (max <= 0 || recent.isEmpty()) {
            return recent;
        }
        int used = summary != null ? summary.length() : 0;
        int start = recent.size();
        while (start > 0) {
            int cost = formattedCharCost(recent.get(start - 1));
            if (used + cost > max) {
                break;
            }
            used += cost;
            start--;
        }
        if (start == 0) {
            return recent;
        }
        int summaryChars = summary != null ? summary.length() : 0;
        if (start == recent.size()) {
            // Even the last one is not free: keep the identity of the latest news, cut off the text from the remaining budget, and the hard ceiling is not bypassed
            VoiceInterviewMessageEntity truncated =
                truncateMessageTail(recent.get(recent.size() - 1), max - summaryChars);
            log.info("Recent messages are cut off beyond the character budget: sumaryChhars={}, budget={}, inputTurns={}, outputTurns=1",
                summaryChars, max, recent.size());
            return List.of(truncated);
        }
        log.info("Context exceeds character budget, discards the earliest recent message: inputTurns={}, outputTurns={}, summaryChars={}, budget={}",
            recent.size(), recent.size() - start, summaryChars, max);
        return recent.subList(start, recent.size());
    }

    /**
     * The text of the single message is cut off to match the remaining budget and the end language is retained (the candidate ' s final presentation is closer to the current context).
     * returns a copy, without changing the original entity.
     */
    private VoiceInterviewMessageEntity truncateMessageTail(VoiceInterviewMessageEntity msg, int remaining) {
        String aiText = VoiceInterviewMessageEntity.trimToNull(msg.getAiGeneratedText());
        String userText = VoiceInterviewMessageEntity.trimToNull(msg.getUserRecognizedText());
        int aiLen = aiText != null ? "Interviewer: ".length() + aiText.length() : 0;
        int userLen = userText != null ? "Candidate: ".length() + userText.length() : 0;
        int budget = Math.max(remaining, 0);

        // Preference for the candidate ' s answer (with prefixes) and the remaining space for interviewer questions, both from the end
        int userKeep = Math.min(userLen, budget);
        int aiKeep = Math.min(aiLen, budget - userKeep);

        VoiceInterviewMessageEntity copy = VoiceInterviewMessageEntity.builder()
            .sequenceNum(msg.getSequenceNum())
            .messageType(msg.getMessageType())
            .build();
        if (aiText != null) {
            int keepText = Math.max(aiKeep - "Interviewer: ".length(), 0);
            copy.setAiGeneratedText(keepTail(aiText, keepText));
        }
        if (userText != null) {
            int keepText = Math.max(userKeep - "Candidate: ".length(), 0);
            copy.setUserRecognizedText(keepTail(userText, keepText));
        }
        return copy;
    }

    private String keepTail(String text, int keepChars) {
        if (keepChars >= text.length()) {
            return text;
        }
        return keepChars <= 0 ? "" : text.substring(text.length() - keepChars);
    }

    /**
     * Character costs after single-bar rotation formatting, consistent with output of formatRecent:
     * Each non-empty text is given a line with a prefix "Examination Officer:/Suppondent:".
     */
    private int formattedCharCost(VoiceInterviewMessageEntity msg) {
        int cost = 0;
        String aiText = VoiceInterviewMessageEntity.trimToNull(msg.getAiGeneratedText());
        String userText = VoiceInterviewMessageEntity.trimToNull(msg.getUserRecognizedText());
        if (aiText != null) {
            cost += "Interviewer: ".length() + aiText.length();
        }
        if (userText != null) {
            cost += "Candidate: ".length() + userText.length();
        }
        return cost;
    }

    /**
     * The entity 's rotational format is translated into " Interviewer:/Supponsive:" text line, consistent with the original formatting logic of getHistory.
     */
    public List<String> formatRecent(List<VoiceInterviewMessageEntity> turns) {
        List<String> history = new ArrayList<>();
        String pendingAiQuestion = null;
        for (VoiceInterviewMessageEntity msg : turns) {
            String aiText = VoiceInterviewMessageEntity.trimToNull(msg.getAiGeneratedText());
            String userText = VoiceInterviewMessageEntity.trimToNull(msg.getUserRecognizedText());
            if (pendingAiQuestion != null) {
                history.add("Interviewer: " + pendingAiQuestion);
                pendingAiQuestion = null;
                if (userText != null) {
                    history.add("Candidate: " + userText);
                }
                if (aiText != null) {
                    pendingAiQuestion = aiText;
                }
                continue;
            }
            if (aiText != null && userText != null) {
                history.add("Interviewer: " + aiText);
                history.add("Candidate: " + userText);
            } else if (aiText != null) {
                pendingAiQuestion = aiText;
            } else if (userText != null) {
                history.add("Candidate: " + userText);
            }
        }
        if (pendingAiQuestion != null) {
            history.add("Interviewer: " + pendingAiQuestion);
        }
        return history;
    }

    /**
     * Apply the character hard budget first and format the nearest window; the path with a boundary downgrade when loading fails.
     */
    public List<String> formatRecentWithinBudget(List<VoiceInterviewMessageEntity> turns) {
        return formatRecent(applyCharBudget(null, turns));
    }

    /**
     * Merges the early rotation increment into an existing summary. The generation failed to return the nud, downgrades the caller to the nearest window, without blocking the main link.
     */
    private String summarize(String prevSummary, List<String> earlyTurns, String llmProvider) {
        if (earlyTurns == null || earlyTurns.isEmpty()) {
            return prevSummary;
        }
        try {
            String prompt = summaryPromptTemplate.render(Map.of(
                "previousSummary", prevSummary == null ? "(Employed)" : prevSummary,
                "newTurns", String.join("\n", earlyTurns)
            ));
            // Use plain filter without SkillsTool / MemoryAdvisor: summary is plain text compression, but the text is not available,
            // The interview material tool should not be mixed, nor should the MemoryAdvisor be re-infused into the whole history (or offset the compressed gains)
            String result = (llmProvider == null
                    ? llmProviderRegistry.getPlainChatClient()
                    : llmProviderRegistry.getPlainChatClient(llmProvider))
                    .prompt().user(prompt).call().content();
            return (result == null || result.isBlank()) ? null : result.trim();
        } catch (Exception e) {
            log.warn("Context summary generation failed: error={}", ErrorLogSanitizer.summarize(e),
                ErrorLogSanitizer.forLogging(e));
            return null;
        }
    }

    private static PromptTemplate loadTemplate(ResourceLoader resourceLoader) {
        try {
            String template = resourceLoader
                .getResource("classpath:prompts/voice-interview-context-summary.st")
                .getContentAsString(StandardCharsets.UTF_8);
            return new PromptTemplate(template);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load background summary template for voice interview", e);
        }
    }

    /**
     * Compressed result.
     *
     * @param summary     Scroll summary of the early cycle (mode=SUMMARY and not null at trigger)
     * @param recent      Recent cycle sub-entities retained (in windows)
     * @param coveredTurns Number of rounds covered by summary
     * @param changed     Whether the summary changes over the buffer (required for sustainability)
     */
    public record CompressedHistory(String summary,
                                     List<VoiceInterviewMessageEntity> recent,
                                     int coveredTurns,
                                     boolean changed) {
    }
}
