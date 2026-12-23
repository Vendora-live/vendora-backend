package com.vendora.catalog.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Default: files on this machine's disk, served by {@code WebMvcConfig}. */
@Service
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageServiceImpl extends AbstractFileStorage {

    @Value("${app.upload.dir:./uploads}")
    private String uploadDir;

    @Override
    protected void write(String path, MultipartFile file) throws IOException {
        Path target = Paths.get(uploadDir, path);
        Files.createDirectories(target.getParent());
        Files.copy(file.getInputStream(), target);
    }

    @Override
    protected void remove(String path) throws IOException {
        Files.deleteIfExists(Paths.get(uploadDir, path));
    }
}
