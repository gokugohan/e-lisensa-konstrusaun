package tl.elisensa.documents;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import org.springframework.stereotype.Component;
import tl.elisensa.shared.ServiceUnavailableException;

/**
 * S3-compatible storage through the MinIO Java client (SeaweedFS in development, in-country S3 later, R18). The bucket is created on first use,
 * so the API starts even when storage is down; uploads then fail instead.
 */
@Component
class S3DocumentStore implements DocumentStore {

    private final MinioClient client;
    private final String bucket;
    private volatile boolean bucketReady;

    S3DocumentStore(FileProperties props) {
        this.client = MinioClient.builder()
                .endpoint(props.s3().endpoint())
                .credentials(props.s3().accessKey(), props.s3().secretKey())
                .build();
        this.bucket = props.s3().bucket();
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        try {
            ensureBucket();
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .stream(new ByteArrayInputStream(content), (long) content.length, -1L)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            throw new ServiceUnavailableException("err.storageUnavailable", e);
        }
    }

    @Override
    public InputStream get(String key) {
        try {
            return client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            throw new ServiceUnavailableException("err.storageUnavailable", e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            client.removeObject(io.minio.RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            throw new ServiceUnavailableException("err.storageUnavailable", e);
        }
    }

    @Override
    public boolean healthy() {
        try {
            client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void ensureBucket() throws Exception {
        if (bucketReady) return;
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
        bucketReady = true;
    }
}
