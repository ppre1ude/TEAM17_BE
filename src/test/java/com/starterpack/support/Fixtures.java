package com.starterpack.support;

import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.category.entity.Category;
import com.starterpack.category.repository.CategoryRepository;
import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.repository.FeedRepository;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.entity.PackItem;
import com.starterpack.pack.repository.PackCommentRepository;
import com.starterpack.pack.repository.PackRepository;
import jakarta.servlet.http.Cookie;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;

/** 테스트에 쓸 회원·팩·댓글·후기를 만든다. */
@TestComponent
public class Fixtures {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired MemberRepository memberRepository;
    @Autowired CategoryRepository categoryRepository;
    @Autowired PackRepository packRepository;
    @Autowired PackCommentRepository packCommentRepository;
    @Autowired FeedRepository feedRepository;
    @Autowired JwtTokenUtil jwtTokenUtil;

    public Member member(String nickname) {
        return member(nickname, Role.USER);
    }

    public Member admin() {
        return member("관리자" + SEQ.incrementAndGet(), Role.ADMIN);
    }

    private Member member(String nickname, Role role) {
        Member m = new Member("fx-" + SEQ.incrementAndGet() + "@example.com", null, nickname,
                Member.Provider.EMAIL, null);
        m.setRole(role);
        return memberRepository.save(m);
    }

    /** 데모 계정: 닉네임 "데모 계정", 이메일과 비밀번호 없음. */
    public Member demo() {
        Member m = new Member(null, null, "데모 계정", Member.Provider.DEMO, null);
        m.setRole(Role.USER);
        return memberRepository.save(m);
    }

    public Category category() {
        Category c = new Category();
        c.setName("취미" + SEQ.incrementAndGet());
        return categoryRepository.save(c);
    }

    /** 품목 가격마다 품목 하나를 가진 팩. 가격을 주지 않으면 품목 하나짜리 팩이다. */
    public Pack pack(Member owner, int... itemPrices) {
        Pack pack = Pack.builder().category(category()).member(owner).name("팩" + SEQ.incrementAndGet()).build();
        int count = Math.max(itemPrices.length, 1);
        for (int i = 0; i < count; i++) {
            pack.addItem(PackItem.builder().pack(pack).name("품목" + (i + 1))
                    .linkUrl("https://example.com/item/" + (i + 1))
                    .price(itemPrices.length > 0 ? itemPrices[i] : 0).build());
        }
        return packRepository.save(pack);
    }

    public PackComment comment(Member author, Pack pack) {
        return packCommentRepository.save(PackComment.createRoot(pack, author, "댓글" + SEQ.incrementAndGet()));
    }

    public Feed review(Member author, Pack pack) {
        return feedRepository.save(Feed.builder().user(author).description("후기" + SEQ.incrementAndGet())
                .imageUrl("review.jpg").category(pack.getCategory()).build());
    }

    public Cookie loginCookie(Member m) {
        return new Cookie("jwt_token", jwtTokenUtil.createAccessToken(m.getUserId(), m.getRole()));
    }
}
