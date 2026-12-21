package interview.guide.infrastructure.file;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Document Hashi Services
 * Unifiedly provide the Hashi computing function for file weighting
 */
@Slf4j
@Service
public class FileHashService {

    private static final String HASH_ALGORITHM = "SHA-256";
    private static final int BUFFER_SIZE = 8192;

    /**
     * Calculates the SHA-256 Hashi value of the file
     *
     * @param file MultipartFile File
     * @return Hexadecimal Hash string
     */
    public String calculateHash(MultipartFile file) {
        try {
            return calculateHash(file.getBytes());
        } catch (IOException e) {
            log.error("Failed to read file contents", e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Calculating file Hash failed");
        }
    }

    /**
     * The HA-256 Hashi value for calculating the byte array
     *
     * @param data Bytes
     * @return Hexadecimal Hash string
     */
    public String calculateHash(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hashBytes = digest.digest(data);
            return bytesToHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            log.error("The Hashi algorithm does not support: {}", HASH_ALGORITHM, e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Calculating file Hash failed");
        }
    }

    /**
     * Sha-256 Hashi value for current-based files (for large files)
     *
     * @param inputStream Input Flow
     * @return Hexadecimal Hash string
     */
    public String calculateHash(InputStream inputStream) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
            return bytesToHex(digest.digest());
        } catch (NoSuchAlgorithmException | IOException e) {
            log.error("Calculating file Hash failed", e);
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Calculating file Hash failed");
        }
    }

    /**
     * Convert byte arrays to hexadecimal string
     */
    private String bytesToHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }
}
