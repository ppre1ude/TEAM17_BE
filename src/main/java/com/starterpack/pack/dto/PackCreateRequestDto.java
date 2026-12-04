package com.starterpack.pack.dto;

import com.starterpack.hashtag.validator.HashtagCheck;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 팩 만들기·고치기의 본문. 둘이 같다. 입력 규칙은 프론트엔드 src/utils/packForm.ts 와 같다.
 *
 * <p>합계(price)는 받지 않는다. 품목 가격의 합으로 서버가 계산한다.
 */
public record PackCreateRequestDto(
        @NotNull(message = "취미를 골라 주세요.")
        Long categoryId,

        @NotBlank(message = "팩 이름을 적어 주세요.")
        @Size(max = 40, message = "팩 이름은 40자까지 적을 수 있습니다.")
        String name,

        @Size(max = 200, message = "설명은 200자까지 적을 수 있습니다.")
        String description,

        @Size(max = 1000, message = "사진 주소가 올바르지 않습니다.")
        String mainImageUrl,

        @NotEmpty(message = "구성품을 하나 이상 적어 주세요.")
        @Size(max = 30, message = "구성품은 30개까지 적을 수 있습니다.")
        List<@NotNull @Valid PackItemDto> items,

        @Size(max = 10, message = "태그는 10개까지 붙일 수 있습니다.")
        @HashtagCheck
        List<String> hashtagNames
) {
    public PackCreateRequestDto {
        name = name == null ? null : name.trim();
        description = description == null ? "" : description.trim();
        mainImageUrl = mainImageUrl == null ? "" : mainImageUrl;
        hashtagNames = hashtagNames == null ? List.of() : hashtagNames;
    }
}
