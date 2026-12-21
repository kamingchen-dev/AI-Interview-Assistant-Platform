package interview.guide.infrastructure.file;

import interview.guide.common.config.StorageConfigProperties;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sourceforge.pinyin4j.PinyinHelper;
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType;
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat;
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType;
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Document storage services
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    private final S3Client s3Client;
    private final StorageConfigProperties storageConfig;

    @PostConstruct
    public void init() {
        if (!storageConfig.isAutoCreateBucket()) {
            log.info("Storage bucket start check closed: bagt={}", storageConfig.getBucket());
            return;
        }
        ensureBucketExists();
    }

    /**
     * Upload curriculum vitae
     */
    public String uploadResume(MultipartFile file) {
        return uploadFile(file, "resumes");
    }

    /**
     * Delete curriculum vitae
     */
    public void deleteResume(String fileKey) {
        deleteFile(fileKey);
    }

    /**
     * Uploading knowledge base files
     */
    public String uploadKnowledgeBase(MultipartFile file) {
        return uploadFile(file, "knowledgebases");
    }

    /**
     * Remove KnowledgeBase File
     */
    public void deleteKnowledgeBase(String fileKey) {
        deleteFile(fileKey);
    }

    /**
     * Download files (common method)
     *
     * @param fileKey File Storage Keys
     * @return File Byte Array
     */
    public byte[] downloadFile(String fileKey) {
        if (!fileExists(fileKey)) {
            throw new BusinessException(ErrorCode.STORAGE_DOWNLOAD_FAILED, "File does not exist: " + fileKey);
        }

        try {
            GetObjectRequest getRequest = GetObjectRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .key(fileKey)
                    .build();
            return s3Client.getObjectAsBytes(getRequest).asByteArray();
        } catch (S3Exception e) {
            log.error("Could not close temporary folder: %s: {} - {}", fileKey, e.getMessage(), e);
            throw new BusinessException(ErrorCode.STORAGE_DOWNLOAD_FAILED, "File download failed: " + e.getMessage());
        }
    }

    private static final DateTimeFormatter DATE_PATH_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    /**
     * Common file upload method
     */
    private String uploadFile(MultipartFile file, String prefix) {
        String originalFilename = file.getOriginalFilename();
        String fileKey = generateFileKey(originalFilename, prefix);

        try {
            PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .key(fileKey)
                    .contentType(file.getContentType())
                    .contentLength(file.getSize())
                    .build();

            s3Client.putObject(putRequest, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            log.info("File uploading successful: {} -> {}", originalFilename, fileKey);
            return fileKey;
        } catch (IOException e) {
            log.error("Could not close temporary folder: %s: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.STORAGE_UPLOAD_FAILED, "File Reading Failed");
        } catch (S3Exception e) {
            log.error("Failed to upload file to RustFS: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.STORAGE_UPLOAD_FAILED, "File storage failed: " + e.getMessage());
        }
    }

    /**
     * Check if the file is available
     */
    public boolean fileExists(String fileKey) {
        try {
            HeadObjectRequest headRequest = HeadObjectRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .key(fileKey)
                    .build();
            s3Client.headObject(headRequest);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            log.warn("Could not close temporary folder: %s: {} - {}", fileKey, e.getMessage());
            return false;
        }
    }

    /**
     * Fetch file size (bytes)
     */
    public long getFileSize(String fileKey) {
        try {
            HeadObjectRequest headRequest = HeadObjectRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .key(fileKey)
                    .build();
            return s3Client.headObject(headRequest).contentLength();
        } catch (S3Exception e) {
            log.error("Could not close temporary folder: %s: {} - {}", fileKey, e.getMessage());
            throw new BusinessException(ErrorCode.STORAGE_DOWNLOAD_FAILED, "Failed to fetch file information");
        }
    }

    /**
     * Common file removal method
     */
    private void deleteFile(String fileKey) {
        // Empty key skips
        if (fileKey == null || fileKey.isEmpty()) {
            log.debug("File key is empty, skip to delete");
            return;
        }

        // Check if files exist and avoid unnecessary deletions
        if (!fileExists(fileKey)) {
            log.warn("File does not exist, skip delete: {}", fileKey);
            return;
        }

        try {
            DeleteObjectRequest deleteRequest = DeleteObjectRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .key(fileKey)
                    .build();
            s3Client.deleteObject(deleteRequest);
            log.info("Document deleted successfully: {}", fileKey);
        } catch (S3Exception e) {
            log.error("Could not close temporary folder: %s: {} - {}", fileKey, e.getMessage(), e);
            throw new BusinessException(ErrorCode.STORAGE_DELETE_FAILED, "Could not close temporary folder: %s: " + e.getMessage());
        }
    }

    public String getFileUrl(String fileKey) {
        return String.format("%s/%s/%s", storageConfig.getEndpoint(), storageConfig.getBucket(), fileKey);
    }

    /**
     * Ensure that the storage bucket exists
     */
    public void ensureBucketExists() {
        try {
            HeadBucketRequest headRequest = HeadBucketRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .build();
            s3Client.headBucket(headRequest);
            log.info("Storage drum already exists: {}", storageConfig.getBucket());
        } catch (NoSuchBucketException e) {
            createBucket();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                createBucket();
                return;
            }
            log.error("Failed to check storage drum: bag ={}, error={}", storageConfig.getBucket(), e.getMessage(), e);
            throw new BusinessException(
                    ErrorCode.STORAGE_UPLOAD_FAILED,
                    "Could not close temporary folder: %s: " + e.getMessage(),
                    e
            );
        }
    }

    private void createBucket() {
        try {
            log.info("The storage drum does not exist and is being created: {}", storageConfig.getBucket());
            CreateBucketRequest createRequest = CreateBucketRequest.builder()
                    .bucket(storageConfig.getBucket())
                    .build();
            s3Client.createBucket(createRequest);
            log.info("Storage drum created successfully: {}", storageConfig.getBucket());
        } catch (S3Exception e) {
            if (e.statusCode() == 409) {
                log.info("The storage drum has been created by another process: {}", storageConfig.getBucket());
                return;
            }
            log.error("Failed to create storage drum: bag ={}, error={}", storageConfig.getBucket(), e.getMessage(), e);
            throw new BusinessException(
                    ErrorCode.STORAGE_UPLOAD_FAILED,
                    "Could not close temporary folder: %s: " + e.getMessage(),
                    e
            );
        }
    }

    /**
     * Generate File Keys
     */
    private String generateFileKey(String originalFilename, String prefix) {
        LocalDateTime now = LocalDateTime.now();
        String datePath = now.format(DATE_PATH_FORMAT);
        String uuid = UUID.randomUUID().toString().substring(0, 8);
        String safeName = sanitizeFilename(originalFilename);
        return String.format("%s/%s/%s_%s", prefix, datePath, uuid, safeName);
    }

    /**
     * Clear filenames and remove unsafe characters
     * <p>
     * The Chinese word is converted to the Great Camel Peak spelling, with the letters, numbers, points, underlined and hyphenation retained,
     * Other characters are replaced by underlining to prevent problems with S3 storage.
     *
     * @param filename Original filename
     * @return Cleared security file name
     */
    private String sanitizeFilename(String filename) {
        if (filename == null || filename.isEmpty()) {
            return "unknown";
        }
        return convertToPinyin(filename);
    }

    /**
     * Converts the Chinese to the Great Camel Peak spell in the string, with the non-Hand characters remaining unchanged
     *
     * @param input Enter String
     * @return Converted Strings
     */
    private String convertToPinyin(String input) {
        HanyuPinyinOutputFormat format = new HanyuPinyinOutputFormat();
        format.setCaseType(HanyuPinyinCaseType.LOWERCASE);
        format.setToneType(HanyuPinyinToneType.WITHOUT_TONE);

        StringBuilder result = new StringBuilder();
        for (char ch : input.toCharArray()) {
            try {
                String[] pinyins = PinyinHelper.toHanyuPinyinStringArray(ch, format);
                if (pinyins != null && pinyins.length > 0) {
                    // Capitalisation of the initials (Ten Camel Peak)
                    result.append(capitalize(pinyins[0]));
                } else {
                    // Non-Hand characters are retained directly, but special characters need to be processed
                    result.append(sanitizeChar(ch));
                }
            } catch (BadHanyuPinyinOutputFormatCombination e) {
                result.append(sanitizeChar(ch));
            }
        }
        return result.toString();
    }

    /**
     * Process single characters, keep secure characters, other ones are replaced with underlined characters
     */
    private char sanitizeChar(char ch) {
        if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')) {
            return ch;
        }
        if (ch == '.' || ch == '_' || ch == '-') {
            return ch;
        }
        return '_';
    }

    /**
     * Capitalisation of initial letters
     */
    private String capitalize(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }
}
