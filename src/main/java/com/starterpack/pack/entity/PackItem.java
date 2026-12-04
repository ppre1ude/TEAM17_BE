package com.starterpack.pack.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "pack_item")
public class PackItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pack_id", nullable = false)
    private Pack pack;

    @Column(nullable = false, length = 200)
    private String name;

    /** 구매 링크. 없으면 빈 글자다. */
    @Column(nullable = false, length = 1000)
    private String linkUrl;

    @Column(nullable = false)
    private Integer price;

    @Builder
    public PackItem(Pack pack, String name, String linkUrl, Integer price) {
        this.pack = pack;
        this.name = name;
        this.linkUrl = linkUrl == null ? "" : linkUrl;
        this.price = price;
    }
}
