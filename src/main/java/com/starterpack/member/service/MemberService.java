package com.starterpack.member.service;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.dto.MemberCreationRequestDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final NicknameService nicknameService;

    public List<Member> findAllMembers() {
        return memberRepository.findAll();
    }

    @Transactional
    public Member addMember(MemberCreationRequestDto request) {
        if (request.email() != null && memberRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.MEMBER_EMAIL_DUPLICATED);
        }

        String nickname = request.nickname() != null
                ? request.nickname()
                : nicknameService.generateUniqueNickname();
        if (memberRepository.existsByNickname(nickname)) {
            throw new BusinessException(ErrorCode.MEMBER_NICKNAME_DUPLICATED);
        }

        return memberRepository.save(Member.createUser(
                request.email(), request.encodedPassword(), nickname, request.provider(), request.providerId()));
    }

    /** 활성 여부를 뒤집고 바뀐 값을 돌려준다. */
    @Transactional
    public boolean toggleActive(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        member.setIsActive(!member.getIsActive());
        return member.getIsActive();
    }
}
