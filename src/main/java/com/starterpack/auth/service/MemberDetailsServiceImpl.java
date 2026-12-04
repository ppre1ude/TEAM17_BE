package com.starterpack.auth.service;

import com.starterpack.auth.CustomMemberDetails;
import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MemberDetailsServiceImpl implements UserDetailsService {

    private final MemberRepository memberRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws BusinessException {
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        return new CustomMemberDetails(member);
    }

    /** 토큰에 담긴 회원 번호로 찾는다. 지워진 회원이면 빈 값이다. */
    public Optional<CustomMemberDetails> loadById(Long memberId) {
        return memberRepository.findById(memberId).map(CustomMemberDetails::new);
    }
}
