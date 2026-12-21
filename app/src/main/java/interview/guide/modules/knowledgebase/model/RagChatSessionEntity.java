package interview.guide.modules.knowledgebase.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * RAG Chat Entity
 * A session can connect to multiple knowledge bases with multiple messages
 */
@Entity
@Table(name = "rag_chat_sessions", indexes = {
    @Index(name = "idx_rag_session_updated", columnList = "updatedAt")
})
@Getter
@Setter
@NoArgsConstructor
public class RagChatSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Session title (auto-generated or user-defined)
     */
    @Column(nullable = false)
    private String title;

    /**
     * Session Status
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private SessionStatus status = SessionStatus.ACTIVE;

    /**
     * Multi-to-multiple: knowledge base on session-related linkages
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "rag_session_knowledge_bases",
        joinColumns = @JoinColumn(name = "session_id"),
        inverseJoinColumns = @JoinColumn(name = "knowledge_base_id")
    )
    private Set<KnowledgeBaseEntity> knowledgeBases = new HashSet<>();

    /**
     * Couple of messages: message list for session
     */
    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("messageOrder ASC")
    private List<RagChatMessageEntity> messages = new ArrayList<>();

    /**
     * Created
     */
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Update Time (last Message Time)
     */
    private LocalDateTime updatedAt;

    /**
     * Number of messages (redundant fields, easy to query)
     */
    private Integer messageCount = 0;

    /**
     * Whether to top or not
     */
    @Column(columnDefinition = "boolean default false")
    private Boolean isPinned = false;

    public enum SessionStatus {
        ACTIVE,    // Active Session
        ARCHIVED   // Archived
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

    @PostLoad
    protected void onLoad() {
        // Ensure that isPinned fields are always worth (compatible with old data)
        if (isPinned == null) {
            isPinned = false;
        }
    }

    /**
     * Easy: Add Message
     */
    public void addMessage(RagChatMessageEntity message) {
        messages.add(message);
        message.setSession(this);
        messageCount = messages.size();
        updatedAt = LocalDateTime.now();
    }

    /**
     * Easy access: Acquiring the database ID list
     */
    public List<Long> getKnowledgeBaseIds() {
        return knowledgeBases.stream()
            .map(KnowledgeBaseEntity::getId)
            .toList();
    }
}
