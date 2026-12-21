package interview.guide.modules.knowledgebase.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * RG Chat Message Entity
 * Store user questions and AI answers
 */
@Entity
@Table(name = "rag_chat_messages", indexes = {
    @Index(name = "idx_rag_message_session", columnList = "session_id"),
    @Index(name = "idx_rag_message_order", columnList = "session_id, messageOrder")
})
@Getter
@Setter
@NoArgsConstructor
public class RagChatMessageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Associated Sessions
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private RagChatSessionEntity session;

    /**
     * Message type: USER or ASSISTANT
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageType type;

    /**
     * Message Contents
     */
    @Column(columnDefinition = "TEXT", nullable = false)
    private String content;

    /**
     * Message Order (for Sorting)
     */
    @Column(nullable = false)
    private Integer messageOrder;

    /**
     * Created
     */
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Update Time (for current response update)
     */
    private LocalDateTime updatedAt;

    /**
     * Whether completed (used in flow response)
     */
    private Boolean completed = true;

    public enum MessageType {
        USER,      // User Message
        ASSISTANT  // AI, answer.
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * Get Type String (lower case, for front end)
     */
    public String getTypeString() {
        return type.name().toLowerCase();
    }
}
