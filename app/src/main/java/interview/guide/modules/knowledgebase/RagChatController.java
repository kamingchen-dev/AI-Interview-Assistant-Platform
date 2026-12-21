package interview.guide.modules.knowledgebase;

import interview.guide.common.result.Result;
import interview.guide.modules.knowledgebase.model.RagChatDTO.CreateSessionRequest;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SendMessageRequest;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SessionDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SessionDetailDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SessionListItemDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.UpdateKnowledgeBasesRequest;
import interview.guide.modules.knowledgebase.model.RagChatDTO.UpdateTitleRequest;
import interview.guide.modules.knowledgebase.service.RagChatSessionService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * RAG Chat controller
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "RAG Questions and Answers", description = "Smart Q & Answer Session based on the knowledge base")
public class RagChatController {

    private final RagChatSessionService sessionService;

    /**
     * Create a new session
     */
    @PostMapping("/api/rag-chat/sessions")
    public Result<SessionDTO> createSession(@Valid @RequestBody CreateSessionRequest request) {
        return Result.success(sessionService.createSession(request));
    }

    /**
     * Fetch Session List
     */
    @GetMapping("/api/rag-chat/sessions")
    public Result<List<SessionListItemDTO>> listSessions() {
        return Result.success(sessionService.listSessions());
    }

    /**
     * Get Session Details (including Message History)
     * GET /api/rag-chat/sessions/{sessionId}
     */
    @GetMapping("/api/rag-chat/sessions/{sessionId}")
    public Result<SessionDetailDTO> getSessionDetail(@PathVariable Long sessionId) {
        return Result.success(sessionService.getSessionDetail(sessionId));
    }

    /**
     * Update Session Title
     */
    @PutMapping("/api/rag-chat/sessions/{sessionId}/title")
    public Result<Void> updateSessionTitle(
            @PathVariable Long sessionId,
            @Valid @RequestBody UpdateTitleRequest request) {
        sessionService.updateSessionTitle(sessionId, request.title());
        return Result.success(null);
    }

    /**
     * Toggle Summit Top State
     * PUT /api/rag-chat/sessions/{sessionId}/pin
     */
    @PutMapping("/api/rag-chat/sessions/{sessionId}/pin")
    public Result<Void> togglePin(@PathVariable Long sessionId) {
        sessionService.togglePin(sessionId);
        return Result.success(null);
    }

    /**
     * Update session knowledge base
     */
    @PutMapping("/api/rag-chat/sessions/{sessionId}/knowledge-bases")
    public Result<Void> updateSessionKnowledgeBases(
            @PathVariable Long sessionId,
            @Valid @RequestBody UpdateKnowledgeBasesRequest request) {
        sessionService.updateSessionKnowledgeBases(sessionId, request.knowledgeBaseIds());
        return Result.success(null);
    }

    /**
     * Remove Session
     * DELETE /api/rag-chat/sessions/{sessionId}
     */
    @DeleteMapping("/api/rag-chat/sessions/{sessionId}")
    public Result<Void> deleteSession(@PathVariable Long sessionId) {
        sessionService.deleteSession(sessionId);
        return Result.success(null);
    }

    /**
     * Send Message (stream SSE)
     * Fluid response design:
     * 1. Save user messages and create AI messages in place first
     * 2. Back Flow Response
     * 3. Update messages via echo when the flow is finished
     */
    @PostMapping(value = "/api/rag-chat/sessions/{sessionId}/messages/stream",
                 produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> sendMessageStream(
            @PathVariable Long sessionId,
            @Valid @RequestBody SendMessageRequest request) {

        log.info("RAD Chat Flow Request:{}, questionLength={}, thread: {} (virtual threads: {})",
            sessionId, request.question().length(), Thread.currentThread(), Thread.currentThread().isVirtual());

        // 1. Prepare message (save user messages and create AI messages in place)
        Long messageId = sessionService.prepareStreamMessage(sessionId, request.question());

        // 2. Get a current response
        StringBuilder fullContent = new StringBuilder();

        return sessionService.getStreamAnswer(sessionId, request.question())
            .doOnNext(fullContent::append)
            // Use ServerSentEvent packaging, rewording to avoid damaging SSE formatting
            .map(chunk -> ServerSentEvent.<String>builder()
                .data(chunk.replace("\n", "\\n").replace("\r", "\\r"))
                .build())
            .doOnComplete(() -> {
                // 3. Update message after streaming is finished
                sessionService.completeStreamMessage(messageId, fullContent.toString());
                log.info("RAG Chat Flow Finish: sessionId={}, messageId={}", sessionId, messageId);
            })
            .doOnCancel(() -> {
                // Save part of generated content when client breaks and finish AI message take place
                String content = !fullContent.isEmpty()
                    ? fullContent.toString()
                    : "Answer generation canceled";
                sessionService.completeStreamMessage(messageId, content);
                log.info("RAG Chat Flow Cancelled: sessionId={}, messageId={}", sessionId, messageId);
            })
            .doOnError(e -> {
                // Saves received contents when error
                String content = !fullContent.isEmpty()
                    ? fullContent.toString()
                    : "[Error] Answer generation failed:" + e.getMessage();
                sessionService.completeStreamMessage(messageId, content);
                log.error("RAG Chat Flow Error: sessionId={}", sessionId, e);
            });
    }
}
