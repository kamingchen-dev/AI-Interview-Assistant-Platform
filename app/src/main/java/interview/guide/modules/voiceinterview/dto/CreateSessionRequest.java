package interview.guide.modules.voiceinterview.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateSessionRequest {
    private String roleType; // Recompatible, new requests are not sent (service level is filled with skillId)
    private String skillId;  // Template ID, like "java-backend", "bytedance-backend" etc.
    private String difficulty; // "junior", "mid", "senior"
    private String customJdText;
    private Long resumeId;

    @Builder.Default
    private Boolean introEnabled = false;
    @Builder.Default
    private Boolean techEnabled = true;
    @Builder.Default
    private Boolean projectEnabled = true;
    @Builder.Default
    private Boolean hrEnabled = true;
    @Builder.Default
    private Integer plannedDuration = 30;

    private String llmProvider;
}
