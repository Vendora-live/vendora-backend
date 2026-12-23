package com.vendora.catalog.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.IOException;

/** AWS: files in a private bucket under the key {@code uploads/...}; read through the CDN, see {@code UploadRedirectController}. */
@Service
@ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
public class S3FileStorageServiceImpl extends AbstractFileStorage {

    private static final String KEY_PREFIX = "uploads/";

    private final S3Client s3;
    private final String bucket;

    public S3FileStorageServiceImpl(S3Client s3, @Value("${app.storage.s3-bucket}") String bucket) {
        Assert.hasText(bucket, "app.storage.type=s3 needs app.storage.s3-bucket");
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    protected void write(String path, MultipartFile file) throws IOException {
        byte[] content = file.getBytes();
        try {
            // The name is a fresh UUID, so the content behind an address never changes.
            s3.putObject(put -> put.bucket(bucket).key(KEY_PREFIX + path).contentType(file.getContentType())
                    .cacheControl("public, max-age=31536000, immutable"), RequestBody.fromBytes(content));
        } catch (SdkException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    @Override
    protected void remove(String path) throws IOException {
        try {
            s3.deleteObject(delete -> delete.bucket(bucket).key(KEY_PREFIX + path));
        } catch (SdkException e) {
            throw new IOException(e.getMessage(), e);
        }
    }
}
