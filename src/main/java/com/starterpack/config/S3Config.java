package com.starterpack.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** 사진 저장소(S3 호환, Railway Storage Bucket)에 붙는 클라이언트. */
@Configuration
public class S3Config {

    private final URI endpoint;
    private final Region region;
    private final StaticCredentialsProvider credentials;
    private final S3Configuration addressing;

    public S3Config(
            @Value("${storage.endpoint}") String endpoint,
            @Value("${storage.region}") String region,
            @Value("${storage.access-key}") String accessKey,
            @Value("${storage.secret-key}") String secretKey,
            // 새 Railway 버킷은 버킷 이름이 주소 앞에 붙는다(기본). 버킷의 Credentials 탭이 path-style 이라고 하면 켠다.
            @Value("${storage.path-style:false}") boolean pathStyle
    ) {
        this.endpoint = URI.create(endpoint);
        this.region = Region.of(region);
        this.credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        this.addressing = S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build();
    }

    /** 올릴 주소와 보기 주소에 서명한다. 네트워크를 쓰지 않는다. */
    @Bean
    public S3Presigner s3Presigner() {
        return S3Presigner.builder().endpointOverride(endpoint).region(region)
                .credentialsProvider(credentials).serviceConfiguration(addressing).build();
    }

    /** 파일을 지울 때 쓴다. */
    @Bean
    public S3Client s3Client() {
        return S3Client.builder().endpointOverride(endpoint).region(region)
                .credentialsProvider(credentials).serviceConfiguration(addressing).build();
    }
}
