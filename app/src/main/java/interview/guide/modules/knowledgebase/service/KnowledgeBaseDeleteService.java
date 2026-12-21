package interview.guide.modules.knowledgebase.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.transaction.TransactionalExecutor;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseQuestionRepository;
import interview.guide.modules.knowledgebase.repository.KnowledgeBaseRepository;
import interview.guide.modules.knowledgebase.repository.RagChatSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseDeleteService {

  private final KnowledgeBaseRepository knowledgeBaseRepository;
  private final KnowledgeBaseQuestionRepository questionRepository;
  private final RagChatSessionRepository sessionRepository;
  private final KnowledgeBaseVectorService vectorService;
  private final FileStorageService storageService;
  private final TransactionalExecutor transactionalExecutor;

  public void deleteKnowledgeBase(Long id) {
    String storageKey = transactionalExecutor.call(() -> deleteKnowledgeBaseRecords(id));

    vectorService.deleteByKnowledgeBaseId(id);
    try {
      storageService.deleteKnowledgeBase(storageKey);
    } catch (Exception e) {
      log.warn("Knowledge bank records deleted, RustFS file cleanup failed: kbID={}, storageKey={}", id, storageKey, e);
    }

    log.info("Knowledge base deleted: id={}", id);
  }

  private String deleteKnowledgeBaseRecords(Long id) {
    // and locks the same line when the subject is generated, avoiding the cleanup of the memory and the subsequent generation of the result.
    KnowledgeBaseEntity kb = knowledgeBaseRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Knowledge base does not exist"));

    questionRepository.deleteByKnowledgeBaseId(id);
    sessionRepository.deleteKnowledgeBaseLinks(id);
    knowledgeBaseRepository.delete(kb);
    return kb.getStorageKey();
  }
}
