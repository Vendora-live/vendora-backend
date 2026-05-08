package com.vendora.services.impl;

import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.services.IFileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class LocalFileStorageServiceImpl implements IFileStorageService {

    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    @Value("${app.upload.dir:./uploads}")
    private String uploadDir;

    @Override
    public String store(MultipartFile file, String subDirectory) {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new BaseException(new ErrorMessage(MessageType.INVALID_IMAGE_TYPE, file.getOriginalFilename()));
        }

        String extension = contentType.substring(contentType.lastIndexOf('/') + 1).replace("jpeg", "jpg");
        String filename = UUID.randomUUID() + "." + extension;

        Path targetDir = Paths.get(uploadDir, subDirectory);
        try {
            Files.createDirectories(targetDir);
            Files.copy(file.getInputStream(), targetDir.resolve(filename));
        } catch (IOException e) {
            log.error("Failed to store file {}: {}", filename, e.getMessage());
            throw new BaseException(new ErrorMessage(MessageType.IMAGE_STORE_FAILED, filename));
        }

        return "/uploads/" + subDirectory + "/" + filename;
    }

    @Override
    public void delete(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith("/uploads/")) return;
        Path filePath = Paths.get(uploadDir + imageUrl.substring("/uploads".length()));
        try {
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            log.warn("Could not delete file {}: {}", filePath, e.getMessage());
        }
    }
}
