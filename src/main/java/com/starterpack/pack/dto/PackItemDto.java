package com.starterpack.pack.dto;

import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackItem;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 팩의 품목. 요청과 응답이 같이 쓴다. 입력 규칙은 프론트엔드 src/utils/packForm.ts 와 같다.
 *
 * <p>description 과 imageUrl 은 화면 계약에 남아 있어서 보내지만 언제나 빈 글자이고, 요청에 와도 받지 않는다.
 */
public record PackItemDto(
        @NotBlank(message = "품목 이름을 적어 주세요.")
        @Size(max = 60, message = "품목 이름은 60자까지 적을 수 있습니다.")
        String name,

        @Size(max = 1000, message = "링크는 1000자까지 적을 수 있습니다.")
        @Pattern(regexp = "(?i)^(https?://\\S+)?$", message = "링크 주소가 올바르지 않습니다.")
        String linkUrl,

        @NotNull(message = "품목 가격을 적어 주세요.")
        @Min(value = 0, message = "품목 가격은 0 이상이어야 합니다.")
        @Max(value = 99_999_999, message = "품목 가격은 99,999,999 이하여야 합니다.")
        Integer price,

        String description,

        String imageUrl
) {
    public PackItemDto {
        name = name == null ? null : name.trim();
        linkUrl = linkUrl == null ? "" : linkUrl.trim();
        description = "";
        imageUrl = "";
    }

    public static PackItemDto from(PackItem item) {
        return new PackItemDto(item.getName(), item.getLinkUrl(), item.getPrice(), "", "");
    }

    public PackItem toEntity(Pack pack) {
        return PackItem.builder().pack(pack).name(name).linkUrl(linkUrl).price(price).build();
    }
}
