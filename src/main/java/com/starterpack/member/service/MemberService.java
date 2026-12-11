package com.starterpack.member.service;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.dto.MemberCreationRequestDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Member.Provider;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.s3.service.S3Service;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private static final Pattern NICKNAME = Pattern.compile(Member.NICKNAME_RULE);
    private static final int BIO_MAX_LENGTH = 50;
    private static final String PHOTO_DIR = "profile";

    private final MemberRepository memberRepository;
    private final NicknameService nicknameService;
    private final S3Service s3Service;

    public List<Member> findAllMembers() {
        return memberRepository.findAll();
    }

    @Transactional
    public Member addMember(MemberCreationRequestDto request) {
        if (request.email() != null && memberRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.MEMBER_EMAIL_DUPLICATED);
        }

        if (memberRepository.existsByNickname(request.nickname())) {
            throw new BusinessException(ErrorCode.MEMBER_NICKNAME_DUPLICATED);
        }

        return memberRepository.save(Member.createUser(request.email(), request.encodedPassword(),
                request.nickname(), request.provider(), request.providerId()));
    }

    /**
     * 카카오 회원 번호로 회원을 찾고, 처음이면 가입시킨다. 이메일은 받지 않는다(NULL).
     * 닉네임이 이미 쓰이고 있으면 뒤에 숫자를 붙인다.
     */
    @Transactional
    public Member findOrCreateKakaoMember(String kakaoId, String nickname, String profileImageUrl) {
        return memberRepository.findByProviderAndProviderId(Provider.KAKAO, kakaoId).orElseGet(() -> {
            Member member = Member.createUser(null, null, nicknameService.uniqueFrom(nickname),
                    Provider.KAKAO, kakaoId);
            // 칸 길이(500)를 넘는 주소는 버린다.
            if (profileImageUrl != null && profileImageUrl.length() <= 500) {
                member.setProfileImageUrl(profileImageUrl);
            }
            return memberRepository.save(member);
        });
    }

    /** 남에게 보여 줄 회원. 탈퇴한 회원은 없는 회원과 같다. 관리자가 꺼 둔 회원은 보인다. */
    public Member getProfile(Long userId) {
        return memberRepository.findById(userId)
                .filter(member -> !member.isWithdrawn())
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    /**
     * 닉네임·소개·프로필 사진을 고친다. 셋을 모두 검사한 다음에 고친다(하나가 틀리면 아무것도 바뀌지 않는다).
     *
     * <p>닉네임은 바뀔 때만 규칙을 본다. 데모 계정("데모 계정")이나 카카오 회원의 닉네임은 가입 규칙에 맞지 않을 수 있고,
     * 그런 회원도 소개와 사진은 고칠 수 있어야 한다. 사진도 같다: 카카오가 준 바깥 주소는 그대로 두면 받는다.
     *
     * <p>회원의 줄을 잠그고 읽는다. 커밋할 때 모든 칸을 읽었던 값으로 다시 쓰기 때문에, 잠그지 않으면
     * 읽은 뒤에 끝난 같은 회원의 탈퇴를 예전 값(이메일, 비밀번호, 활성)으로 덮어써 되살린다.
     * 탈퇴가 먼저 끝났으면 없는 회원으로 본다.
     */
    @Transactional
    public Member updateProfile(Long userId, String nickname, String bio, String profileImageUrl) {
        Member member = memberRepository.findWithLockByUserId(userId)
                .filter(found -> !found.isWithdrawn())
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        boolean nicknameChanged = !nickname.equals(member.getNickname());

        if (nicknameChanged && !NICKNAME.matcher(nickname).matches()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, Member.NICKNAME_MESSAGE);
        }

        String newBio = bio.strip();
        if (newBio.contains("\n") || newBio.contains("\r")
                || newBio.codePointCount(0, newBio.length()) > BIO_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "소개는 한 줄로 50자까지 쓸 수 있습니다.");
        }

        String oldPhoto = member.getProfileImageUrl();
        String newPhoto = profileImageUrl.isEmpty() ? null : profileImageUrl;
        if (newPhoto != null && !newPhoto.equals(oldPhoto)
                && !s3Service.isOwnFileUrl(newPhoto, PHOTO_DIR, userId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "사진 주소가 올바르지 않습니다.");
        }

        if (nicknameChanged && memberRepository.existsByNicknameAndUserIdNot(nickname, userId)) {
            throw new BusinessException(ErrorCode.MEMBER_NICKNAME_DUPLICATED);
        }

        member.setNickname(nickname);
        member.setBio(newBio.isEmpty() ? null : newBio);
        member.setProfileImageUrl(newPhoto);

        // ponytail: 커밋 전에 파일을 지운다(팩·후기와 같다). 커밋이 실패하면 행이 없는 파일을 가리킨다.
        if (oldPhoto != null && !oldPhoto.equals(newPhoto)) {
            s3Service.deleteByFileUrl(oldPhoto);
        }
        return member;
    }

    @Transactional
    public void withdraw(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        // 우리 주소의 파일만 지운다. 사진이 없거나 카카오가 준 바깥 주소면 아무것도 하지 않는다.
        s3Service.deleteByFileUrl(member.getProfileImageUrl());
        member.withdraw();
    }

    /**
     * 활성 여부를 뒤집고 바뀐 값을 돌려준다. 탈퇴한 회원은 되살리지 않고,
     * 운영 계정은 끄지 않는다(끄면 관리자 화면에 다시 들어올 수 없다).
     */
    @Transactional
    public boolean toggleActive(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.isWithdrawn() || member.getRole() == Role.ADMIN) {
            return member.getIsActive();
        }

        member.setIsActive(!member.getIsActive());
        return member.getIsActive();
    }
}
