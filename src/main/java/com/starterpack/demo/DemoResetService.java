package com.starterpack.demo;

import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.repository.FeedRepository;
import com.starterpack.feed.service.FeedService;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.repository.PackCommentRepository;
import com.starterpack.pack.repository.PackRepository;
import com.starterpack.pack.service.PackCommentService;
import com.starterpack.pack.service.PackService;
import com.starterpack.s3.service.S3Service;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 데모 계정이 만든 것을 지워 처음 상태로 되돌린다. 방문자가 같은 계정을 같이 쓰기 때문이다.
 * 팩·후기·댓글은 사용자가 직접 지울 때와 같은 서비스 메서드로 지워서 세는 칸과 사진 파일이 같이 정리된다.
 * 닉네임·소개·프로필 사진도 처음 값으로 돌린다.
 */
@Service
@RequiredArgsConstructor
public class DemoResetService {

    private final MemberRepository memberRepository;
    private final PackRepository packRepository;
    private final FeedRepository feedRepository;
    private final PackCommentRepository packCommentRepository;
    private final PackService packService;
    private final FeedService feedService;
    private final PackCommentService packCommentService;
    private final S3Service s3Service;

    @Transactional
    public void reset() {
        Member demo = memberRepository.findFirstByProvider(Member.Provider.DEMO).orElse(null);
        if (demo == null) {
            return;
        }
        // 지우는 메서드가 영속성 컨텍스트를 비우기도 해서, 먼저 번호만 뽑아 둔다.
        List<Long> packIds = packRepository.findAllByMemberAndDeletedAtIsNull(demo).stream().map(Pack::getId).toList();
        List<Long> feedIds = feedRepository.findAllByUser(demo).stream().map(Feed::getId).toList();
        List<Long> commentIds = packCommentRepository.findAllByAuthorAndDeletedFalse(demo).stream()
                .map(PackComment::getId).toList();

        packIds.forEach(id -> packService.delete(id, demo));
        feedIds.forEach(id -> feedService.deleteFeed(id, demo));
        commentIds.forEach(id -> packCommentService.deleteComment(id, demo));

        packService.clearInteractions(demo);
        feedService.clearLikes(demo);
        packCommentService.clearLikes(demo);

        resetProfile(demo.getUserId());
    }

    /**
     * 처음 닉네임이 비어 있으면 그것, 남이 갖고 있으면 뒤에 2부터 숫자를 붙인 것.
     *
     * <p>가입에서 "데모 계정"을 막아도 DB 의 유일 제약은 빈칸 글자만 다른 이름(전각 빈칸 등)을 같은 이름으로 본다.
     * 그런 회원이 있을 때 그대로 되돌리면 유일 제약에 걸려 되돌리기가 통째로 실패하므로, DB 에 물어서 피한다.
     */
    private String freeDemoNickname(Long demoId) {
        String nickname = Member.DEMO_NICKNAME;
        for (int number = 2; memberRepository.existsByNicknameAndUserIdNot(nickname, demoId); number++) {
            nickname = Member.DEMO_NICKNAME + number;
        }
        return nickname;
    }

    /** 방문자가 바꿔 둔 닉네임·소개·프로필 사진을 처음 값으로 돌린다. 위에서 영속성 컨텍스트가 비워졌으므로 다시 읽는다. */
    private void resetProfile(Long demoId) {
        Member demo = memberRepository.findById(demoId).orElseThrow();
        String photo = demo.getProfileImageUrl();

        demo.setNickname(freeDemoNickname(demoId));
        demo.setBio(null);
        demo.setProfileImageUrl(null);
        s3Service.deleteByFileUrl(photo);
    }
}
