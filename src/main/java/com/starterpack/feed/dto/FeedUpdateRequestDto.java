package com.starterpack.feed.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 후기 고치기의 본문. 팩은 바꾸지 않는다. imageUrl 을 보내지 않으면 사진은 그대로다. */
public record FeedUpdateRequestDto(
        @NotBlank(message = "후기 내용을 적어 주세요.")
        @Size(max = 500, message = "후기는 500자까지 적을 수 있습니다.")
        String description,

        @Size(max = 500, message = "사진 주소가 올바르지 않습니다.")
        String imageUrl
) {
    public FeedUpdateRequestDto {
        description = description == null ? null : description.trim();
    }
}
