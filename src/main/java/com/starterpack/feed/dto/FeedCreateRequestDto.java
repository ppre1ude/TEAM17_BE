package com.starterpack.feed.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 후기 쓰기의 본문. 취미는 팩에서 읽으므로 받지 않는다. */
public record FeedCreateRequestDto(
    @NotNull(message = "후기를 남길 팩이 필요합니다.")
    Long packId,

    @NotBlank(message = "후기 내용을 적어 주세요.")
    @Size(max = 500, message = "후기는 500자까지 적을 수 있습니다.")
    String description,

    @Size(max = 500, message = "사진 주소가 올바르지 않습니다.")
    String imageUrl
) {
    public FeedCreateRequestDto {
        description = description == null ? null : description.trim();
        imageUrl = imageUrl == null ? "" : imageUrl;
    }
}
