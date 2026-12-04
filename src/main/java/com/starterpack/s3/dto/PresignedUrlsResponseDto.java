package com.starterpack.s3.dto;

/**
 * @param presignedUrl 브라우저가 사진을 PUT 으로 올릴 주소(10분)
 * @param fileUrl      팩·후기에 넣을 주소("/api/files/...")
 */
public record PresignedUrlsResponseDto(
        String presignedUrl,
        String fileUrl
) {}
