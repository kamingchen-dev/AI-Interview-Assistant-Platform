package interview.guide.modules.knowledgebase.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RetrievalPolicyTest {

  private RetrievalPolicy policy;

  @BeforeEach
  void setUp() {
    KnowledgeBaseQueryProperties properties = new KnowledgeBaseQueryProperties();
    KnowledgeBaseQueryProperties.Search search = properties.getSearch();
    search.setShortQueryMaxLength(4);
    search.setMediumQueryMaxLength(12);
    search.setTopKShort(5);
    search.setTopKMedium(10);
    search.setTopKLong(15);
    search.setMinScoreShort(0.32);
    search.setMinScoreDefault(0.28);
    policy = new RetrievalPolicy(properties);
  }

  @Test
  @DisplayName("短查询使用最小检索窗口")
  void shortQueryUsesSmallTopK() {
    assertThat(policy.resolve("Java").topK()).isEqualTo(5);
    assertThat(policy.resolve("Java").minScore()).isEqualTo(0.32);
  }

  @Test
  @DisplayName("中等查询使用中等检索窗口")
  void mediumQueryUsesMediumTopK() {
    assertThat(policy.resolve("Spring Boot").topK()).isEqualTo(10);
  }

  @Test
  @DisplayName("长查询使用最大检索窗口")
  void longQueryUsesLargeTopK() {
    assertThat(policy.resolve("Explain transaction propagation behavior").topK()).isEqualTo(15);
  }
}
