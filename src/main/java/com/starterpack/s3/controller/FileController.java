package com.starterpack.s3.controller;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.s3.service.S3Service;
import io.swagger.v3.oas.annotations.Operation;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class FileController {

    private final S3Service s3Service;

    /**
     * 사진 주소. 저장소가 비공개라서 그 순간에만 쓸 수 있는 보기 주소(1시간)로 보낸다.
     * 브라우저가 이 이동을 30분 동안 기억한다. 보기 주소가 살아 있는 동안만이다.
     */
    @GetMapping("/api/files/{dir}/{name}")
    @Operation(summary = "사진 보기", description = "저장소의 보기 주소로 302 이동합니다.")
    public ResponseEntity<Void> view(@PathVariable String dir, @PathVariable String name) {
        String viewUrl = s3Service.viewUrl(dir + "/" + name)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(viewUrl))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=1800")
                .build();
    }
}
