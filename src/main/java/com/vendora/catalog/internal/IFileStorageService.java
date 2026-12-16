package com.vendora.catalog.internal;

import org.springframework.web.multipart.MultipartFile;

public interface IFileStorageService {

    String store(MultipartFile file, String subDirectory);

    void delete(String imageUrl);
}
