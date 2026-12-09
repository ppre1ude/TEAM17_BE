package com.starterpack.member.service;

import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
public class NicknameService {

    private static final int MAX_LENGTH = 50;

    private final MemberRepository memberRepository;
    
    // 별명 종류 리스트 - 언제든 수정 가능
    private static final List<String> NICKNAME_PREFIXES = List.of(
        "제빵사", "요리사", "디자이너", "개발자", "작가", "화가", "음악가", "운동선수",
        "탐험가", "기사", "궁수", "마법사", "상인", "농부", "의사",
        "선생님", "학생", "연구원", "예술가", "사진작가", "여행자", "요가사",
        "요리연구가", "카페사장", "북리뷰어", "영화감상가", "게이머", "독서가"
    );

    // 중복되지 않는 랜덤 닉네임 생성
    public String generateUniqueNickname() {
        String nickname;
        int maxAttempts = 100; // 무한루프 방지
        int attempts = 0;
        
        do {
            nickname = generateRandomNickname();
            attempts++;
            
            if (attempts >= maxAttempts) {
                // 최대 시도 횟수 초과 시 타임스탬프 추가
                nickname = generateRandomNickname() + "_" + System.currentTimeMillis();
                break;
            }
        } while (memberRepository.existsByNickname(nickname));
        
        return nickname;
    }

    // 랜덤 닉네임 생성 (별명 + 랜덤번호)
    private String generateRandomNickname() {
        Random random = new Random();
        String prefix = NICKNAME_PREFIXES.get(random.nextInt(NICKNAME_PREFIXES.size()));
        int randomNumber = random.nextInt(10000000); // 0~9999999 (7자리)
        return prefix + randomNumber;
    }

    /**
     * 바라는 닉네임이 쓰이지 않으면 그대로, 쓰이면 뒤에 2부터 숫자를 붙인다.
     * 비어 있으면 임의 닉네임이다. 50자를 넘지 않게 자른다.
     *
     * <p>"탈퇴한 회원"과 "데모 계정"은 쓰이고 있는 이름으로 다룬다. 둘 다 빈칸이 있어 가입·고치기 규칙으로는 못 쓰고,
     * 카카오 닉네임으로만 들어올 수 있다.
     */
    public String uniqueFrom(String base) {
        if (base == null || base.isBlank()) {
            return generateUniqueNickname();
        }

        String wanted = cut(base.strip(), MAX_LENGTH);
        if (!isTaken(wanted)) {
            return wanted;
        }
        for (int number = 2; ; number++) {
            String suffix = String.valueOf(number);
            String candidate = cut(wanted, MAX_LENGTH - suffix.length()) + suffix;
            if (!isTaken(candidate)) {
                return candidate;
            }
        }
    }

    private boolean isTaken(String nickname) {
        return nickname.equals(Member.WITHDRAWN_NAME) || nickname.equals(Member.DEMO_NICKNAME)
                || memberRepository.existsByNickname(nickname);
    }

    /** 글자 수(코드 포인트)로 자른다. 이모지 가운데를 자르지 않는다. */
    private static String cut(String text, int maxLength) {
        if (text.codePointCount(0, text.length()) <= maxLength) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, maxLength));
    }
}
