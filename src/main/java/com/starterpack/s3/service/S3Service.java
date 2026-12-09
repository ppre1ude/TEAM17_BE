package com.starterpack.s3.service;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.s3.dto.PresignedUrlsRequestDto;
import com.starterpack.s3.dto.PresignedUrlsResponseDto;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * 사진 저장소. 저장소는 비공개라서 DB 에는 "/api/files/{키}" 를 두고, 볼 때마다 잠깐 쓸 수 있는 보기 주소로 보낸다.
 * 키는 "{dir}/{올린 회원 번호}-{UUID}.{확장자}" 다. 회원 번호로 그 사진을 누가 올렸는지 안다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class S3Service {

    private static final String FILE_URL_PREFIX = "/api/files/";
    private static final Duration UPLOAD_URL_LIFETIME = Duration.ofMinutes(10);
    private static final Duration VIEW_URL_LIFETIME = Duration.ofHours(1);

    private static final Map<String, String> EXTENSION_OF = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/gif", "gif");
    /** 1: dir, 2: 올린 회원 번호. */
    private static final Pattern KEY = Pattern.compile(
            "(packs|feed|profile)/(\\d+)-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(jpg|png|webp|gif)");
    private static final Pattern DIR = Pattern.compile("packs|feed|profile");

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    @Value("${storage.bucket}")
    private String bucket;

    /** 한 번에 받을 수 있는 올릴 주소 수. 상한이 없으면 요청 하나로 주소를 수만 개 만들게 할 수 있다. */
    private static final int MAX_FILES = 10;

    /** 사진마다 올릴 주소(10분)와 DB 에 저장할 주소를 준다. 요청의 파일 이름은 쓰지 않는다. */
    public List<PresignedUrlsResponseDto> generatePresignedUrls(String dirName, PresignedUrlsRequestDto requestDto,
            Long memberId) {
        if (dirName == null || !DIR.matcher(dirName).matches()) {
            throw new BusinessException(ErrorCode.INVALID_FILE_PATH);
        }
        if (requestDto.files() == null || requestDto.files().size() > MAX_FILES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }

        return requestDto.files().stream().map(file -> {
            String extension = file == null || file.contentType() == null ? null
                    : EXTENSION_OF.get(file.contentType());
            if (extension == null) {
                throw new BusinessException(ErrorCode.UNSUPPORTED_IMAGE_TYPE);
            }

            String key = dirName + "/" + memberId + "-" + UUID.randomUUID() + "." + extension;
            // ACL 을 붙이지 않는다(비공개). Content-Type 은 서명에 들어가므로 브라우저가 같은 값으로 올려야 한다.
            String uploadUrl = s3Presigner.presignPutObject(presign -> presign
                    .signatureDuration(UPLOAD_URL_LIFETIME)
                    .putObjectRequest(put -> put.bucket(bucket).key(key).contentType(file.contentType())))
                    .url().toString();
            return new PresignedUrlsResponseDto(uploadUrl, FILE_URL_PREFIX + key);
        }).toList();
    }

    /** 키가 우리 모양이면 1시간짜리 보기 주소. 파일이 실제로 있는지는 보지 않는다. */
    public Optional<String> viewUrl(String key) {
        if (!KEY.matcher(key).matches()) {
            return Optional.empty();
        }
        return Optional.of(s3Presigner.presignGetObject(presign -> presign
                .signatureDuration(VIEW_URL_LIFETIME)
                .getObjectRequest(get -> get.bucket(bucket).key(key)))
                .url().toString());
    }

    /** 이 주소가 그 회원이 그 dir 에 올린 사진의 주소인지. 팩·후기에는 작성자가 올린 사진만 넣을 수 있다. */
    public boolean isOwnFileUrl(String fileUrl, String dir, Long memberId) {
        return keyOf(fileUrl)
                .filter(key -> key.group(1).equals(dir) && key.group(2).equals(String.valueOf(memberId)))
                .isPresent();
    }

    /** 우리 주소의 파일만 지운다. 저장소가 실패해도 글 삭제는 실패하지 않게 로그만 남긴다. */
    public void deleteByFileUrl(String fileUrl) {
        keyOf(fileUrl).ifPresent(key -> {
            try {
                s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key.group()).build());
            } catch (RuntimeException e) {
                log.warn("사진 파일을 지우지 못함 - key: {}, error: {}", key.group(), e.getMessage());
            }
        });
    }

    private static Optional<Matcher> keyOf(String fileUrl) {
        if (fileUrl == null || !fileUrl.startsWith(FILE_URL_PREFIX)) {
            return Optional.empty();
        }
        Matcher key = KEY.matcher(fileUrl.substring(FILE_URL_PREFIX.length()));
        return key.matches() ? Optional.of(key) : Optional.empty();
    }
}
