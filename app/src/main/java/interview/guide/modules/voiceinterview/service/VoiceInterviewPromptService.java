package interview.guide.modules.voiceinterview.service;

import interview.guide.common.ai.PromptSanitizer;
import interview.guide.common.ai.PromptSecurityConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class VoiceInterviewPromptService {

    private final PromptSanitizer promptSanitizer;

    public VoiceInterviewPromptService(PromptSanitizer promptSanitizer) {
        this.promptSanitizer = promptSanitizer;
    }

    private static final String VOICE_RESPONSE_CONSTRAINTS = """
            Voice interview output constraint
            1. Only one major question per round, including up to one short follow-up, if necessary.
            2. The total length is controlled in 2-4 sentences, avoiding long paragraphs, lists, Markdown, code block.
            3. Do not repeat the opening remarks and do not repeat the full questions that have been asked in the last round.
            4. If the candidate answers too short or vague, he or she directly pursues a specific technical detail or gives a hint or direction, and does not stop with simple confirmation.
            5. When candidates explicitly request a change of subject matter, they move immediately to new technical directions, not to remain on the topic at hand.
            6. A simple tone is clear and appropriate for dialogue in the language.
            """;

    private static final String SKILL_TOOL_INSTRUCTION = """
            You're the one. %s Heading for interview.
            Call the Skill tool if the full role setting is not loaded: %sThe skills are loaded with SKILL.md.
            The tool output contains complete interviewer roles and issue rules, and follow-up dialogue should be based on that role.
            """;

    public String generateSystemPromptWithContext(String skillId, String resumeText) {
        StringBuilder prompt = new StringBuilder();

        if (skillId != null && !skillId.isBlank()) {
            prompt.append(String.format(SKILL_TOOL_INSTRUCTION, skillId, skillId));
        }

        prompt.append("\n\n").append(VOICE_RESPONSE_CONSTRAINTS);

        if (resumeText != null && !resumeText.isEmpty()) {
            String safeResume = promptSanitizer.sanitize(resumeText);
            prompt.append("\n\n[Team interview in real time - candidate resumes]\n")
                .append("You have consulted the candidate's curriculum vitae.\n\n")
                .append("[Critical Reciprocal Text Parsing]\n")
                .append(promptSanitizer.wrapWithDelimiters("resume", safeResume));
        }

        prompt.append(PromptSecurityConstants.ANTI_INJECTION_INSTRUCTION);
        return prompt.toString();
    }
}
