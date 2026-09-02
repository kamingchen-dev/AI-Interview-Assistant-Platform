package interview.guide.infrastructure.file;

import interview.guide.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentParseServiceTest {

  private DocumentParseService documentParseService;

  @BeforeEach
  void setUp() {
    documentParseService = new DocumentParseService(
        new TextCleaningService(), new DocumentParsingProperties());
  }

  @Test
  @DisplayName("能够解析并清理 TXT 内容")
  void parsesTextFile() {
    MockMultipartFile file = new MockMultipartFile(
        "file",
        "resume.txt",
        "text/plain",
        "Java developer\nSpring Boot".getBytes(StandardCharsets.UTF_8)
    );

    assertThat(documentParseService.parseContent(file))
        .contains("Java developer")
        .contains("Spring Boot");
  }

  @Test
  @DisplayName("空文件返回空文本")
  void emptyFileReturnsEmptyText() {
    MockMultipartFile file = new MockMultipartFile(
        "file", "empty.txt", "text/plain", new byte[0]);

    assertThat(documentParseService.parseContent(file)).isEmpty();
  }

  @Test
  @DisplayName("I/O 失败转换为业务异常")
  void ioFailureIsReported() throws IOException {
    MultipartFile file = mock(MultipartFile.class);
    when(file.getOriginalFilename()).thenReturn("broken.txt");
    when(file.isEmpty()).thenReturn(false);
    when(file.getSize()).thenReturn(1L);
    when(file.getInputStream()).thenThrow(new IOException("read failed"));

    assertThatThrownBy(() -> documentParseService.parseContent(file))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("文件解析失败");
  }
}
