package com.vendora.catalog.internal;

import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/** The rules every storage shares; subclasses only write and remove. A path is relative to the uploads root. */
@Slf4j
abstract class AbstractFileStorage implements IFileStorageService {

    private static final String URL_PREFIX = "/uploads/";
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    protected abstract void write(String path, MultipartFile file) throws IOException;

    protected abstract void remove(String path) throws IOException;

    @Override
    public String store(MultipartFile file, String subDirectory) {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new BaseException(new ErrorMessage(MessageType.INVALID_IMAGE_TYPE, file.getOriginalFilename()));
        }

        String extension = contentType.substring(contentType.lastIndexOf('/') + 1).replace("jpeg", "jpg");
        String filename = UUID.randomUUID() + "." + extension;
        String path = subDirectory + "/" + filename;

        try {
            write(path, file);
        } catch (IOException e) {
            log.error("Failed to store file {}: {}", path, e.getMessage());
            throw new BaseException(new ErrorMessage(MessageType.IMAGE_STORE_FAILED, filename));
        }
        return URL_PREFIX + path;
    }

    @Override
    public void delete(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(URL_PREFIX)) return;
        String path = imageUrl.substring(URL_PREFIX.length());
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            removeQuietly(path);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                removeQuietly(path);
            }
        });
    }

    private void removeQuietly(String path) {
        try {
            remove(path);
        } catch (IOException e) {
            log.warn("Could not delete file {}: {}", path, e.getMessage());
        }
    }
}
