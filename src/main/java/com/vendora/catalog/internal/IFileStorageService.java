package com.vendora.catalog.internal;

import org.springframework.web.multipart.MultipartFile;

/** Where product images live. The address is always {@code /uploads/...}, whatever the storage, so stored rows never change. */
public interface IFileStorageService {

    /** Returns the address to keep in the database. */
    String store(MultipartFile file, String subDirectory);

    /** Inside a transaction the file goes only after commit: a rolled back delete must not lose the image. */
    void delete(String imageUrl);
}
