package interview.guide.infrastructure.file;

import interview.guide.common.config.StorageConfigProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("文件存储服务测试")
class FileStorageServiceTest {

    @Mock
    private S3Client s3Client;

    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        StorageConfigProperties storageConfig = new StorageConfigProperties();
        storageConfig.setEndpoint("http://localhost:9000");
        storageConfig.setBucket("interview-guide");
        fileStorageService = new FileStorageService(s3Client, storageConfig);
    }

    @Test
    @DisplayName("启动检查发现桶不存在时自动创建")
    void shouldCreateBucketWhenMissingOnStartup() {
        when(s3Client.headBucket(any(HeadBucketRequest.class)))
            .thenThrow(S3Exception.builder().statusCode(404).message("bucket not found").build());

        fileStorageService.init();

        verify(s3Client).createBucket(any(CreateBucketRequest.class));
    }

    @Test
    @DisplayName("启动检查发现桶已存在时不重复创建")
    void shouldNotCreateBucketWhenExists() {
        fileStorageService.init();

        verify(s3Client, never()).createBucket(any(CreateBucketRequest.class));
    }

    @Test
    @DisplayName("启动检查遇到非404存储错误时暴露失败")
    void shouldFailFastWhenBucketCheckFails() {
        when(s3Client.headBucket(any(HeadBucketRequest.class)))
            .thenThrow(S3Exception.builder().statusCode(403).message("forbidden").build());

        assertThrows(BusinessException.class, () -> fileStorageService.init());

        verify(s3Client, never()).createBucket(any(CreateBucketRequest.class));
    }

    @Test
    @DisplayName("S3 拒绝上传后仍关闭本次文件输入流")
    void closesTheInputStreamWhenStorageRejectsTheUpload() throws Exception {
      MultipartFile file = mock(MultipartFile.class);
      var input = spy(new ByteArrayInputStream(new byte[] {1, 2, 3}));
      when(file.getOriginalFilename()).thenReturn("resume.txt");
      when(file.getInputStream()).thenReturn(input);
      when(file.getSize()).thenReturn(3L);
      when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
          .thenThrow(S3Exception.builder().statusCode(403).message("forbidden").build());

      assertThatThrownBy(() -> fileStorageService.uploadResume(file))
          .isInstanceOfSatisfying(BusinessException.class, error ->
              assertThat(error.getCode()).isEqualTo(ErrorCode.STORAGE_UPLOAD_FAILED.getCode()));
      verify(input).close();
    }

    @Test
    @DisplayName("对象清理直接删除当前对象，不依赖独立的 HEAD 请求")
    void deletesTheObjectDirectly() {
      fileStorageService.deleteResume("resumes/duplicate.txt");

      verify(s3Client).deleteObject(DeleteObjectRequest.builder()
          .bucket("interview-guide").key("resumes/duplicate.txt").build());
      verify(s3Client, never()).headObject(any(HeadObjectRequest.class));
    }

    @Test
    @DisplayName("存储拒绝删除时返回业务错误")
    void reportsUnexpectedDeleteFailure() {
      when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
          .thenThrow(S3Exception.builder().statusCode(403).message("forbidden").build());

      assertThatThrownBy(() -> fileStorageService.deleteResume("resumes/duplicate.txt"))
          .isInstanceOfSatisfying(BusinessException.class, error ->
              assertThat(error.getCode()).isEqualTo(ErrorCode.STORAGE_DELETE_FAILED.getCode()));
    }
}
