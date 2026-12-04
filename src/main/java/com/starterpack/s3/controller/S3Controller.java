package com.starterpack.s3.controller;

import com.starterpack.auth.login.Login;
import com.starterpack.member.entity.Member;
import com.starterpack.s3.service.S3Service;
import com.starterpack.s3.dto.PresignedUrlsRequestDto;
import com.starterpack.s3.dto.PresignedUrlsResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/s3")
@RequiredArgsConstructor
@Tag(name = "사진", description = "사진 올리기")
public class S3Controller {

    private final S3Service s3Service;

    @PostMapping("/presigned-urls")
    @Operation(summary = "사진 올릴 주소", description = "사진마다 저장소에 바로 올릴 주소(10분)와 팩·후기에 넣을 주소를 줍니다.")
    @SecurityRequirement(name = "CookieAuthentication")
    public ResponseEntity<List<PresignedUrlsResponseDto>> getPresignedUrls(
            @Login Member member,
            @RequestBody PresignedUrlsRequestDto requestDto,
            @RequestParam String dirName
    ) {
        return ResponseEntity.ok(s3Service.generatePresignedUrls(dirName, requestDto, member.getUserId()));
    }
}
