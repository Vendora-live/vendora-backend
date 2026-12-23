package com.vendora.catalog.internal;

import com.vendora.catalog.web.UploadRedirectController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.s3.S3Client;

import static org.assertj.core.api.Assertions.assertThat;

class FileStorageWiringTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(LocalFileStorageServiceImpl.class, S3FileStorageServiceImpl.class, S3Config.class,
                    UploadRedirectController.class)
            .withSystemProperties("aws.region=eu-central-1");

    @Test
    void nothing_set_keeps_files_on_disk_and_builds_no_aws_client() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(LocalFileStorageServiceImpl.class)
                .doesNotHaveBean(S3FileStorageServiceImpl.class).doesNotHaveBean(S3Client.class)
                .doesNotHaveBean(UploadRedirectController.class));
    }

    @Test
    void s3_replaces_the_disk() {
        runner.withPropertyValues("app.storage.type=s3", "app.storage.s3-bucket=b", "app.storage.public-base-url=https://img.test")
                .run(ctx -> assertThat(ctx).hasSingleBean(IFileStorageService.class)
                        .hasSingleBean(S3FileStorageServiceImpl.class).hasSingleBean(UploadRedirectController.class));
    }

    @Test
    void s3_without_a_bucket_or_a_public_address_does_not_start() {
        runner.withPropertyValues("app.storage.type=s3", "app.storage.s3-bucket=", "app.storage.public-base-url=https://img.test")
                .run(ctx -> assertThat(ctx).getFailure().rootCause().hasMessageContaining("app.storage.s3-bucket"));
        runner.withPropertyValues("app.storage.type=s3", "app.storage.s3-bucket=b", "app.storage.public-base-url=")
                .run(ctx -> assertThat(ctx).getFailure().rootCause().hasMessageContaining("app.storage.public-base-url"));
    }

    @Test
    void an_unknown_type_has_no_storage_so_the_application_does_not_start() {
        runner.withPropertyValues("app.storage.type=s4").run(ctx -> assertThat(ctx).doesNotHaveBean(IFileStorageService.class));
    }
}
