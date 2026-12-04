package com.starterpack.admin.member;

import com.starterpack.member.dto.MemberResponseDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/members")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMemberController {

    private final MemberService memberService;

    // 목록
    @GetMapping
    public String list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false, defaultValue = "createdAt") String sortBy,
            @RequestParam(required = false, defaultValue = "desc") String sortOrder,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "10") int size,
            Model model) {

        Sort.Direction direction = "desc".equals(sortOrder) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Sort sort = Sort.by(direction, sortBy);
        Pageable pageable = PageRequest.of(page, size, sort); // (현재 예제에선 페이징 직접 안 씀)

        List<Member> memberList = memberService.findAllMembers();

        List<MemberResponseDto> members = memberList.stream()
                .map(MemberResponseDto::new)
                .toList();

        if (keyword != null && !keyword.trim().isEmpty()) {
            members = members.stream()
                    .filter(m -> m.name().contains(keyword) || m.email().contains(keyword))
                    .toList();
        }
        if (provider != null && !provider.isEmpty()) {
            members = members.stream()
                    .filter(m -> m.provider().toString().equals(provider))
                    .toList();
        }
        if (isActive != null) {
            Boolean finalIsActive = isActive;
            members = members.stream()
                    .filter(m -> m.isActive().equals(finalIsActive))
                    .toList();
        }

        model.addAttribute("members", members);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedProvider", provider);
        model.addAttribute("selectedIsActive", isActive);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("sortOrder", sortOrder);
        model.addAttribute("currentPage", page);
        model.addAttribute("pageSize", size);
        model.addAttribute("providers", Member.Provider.values());

        return "admin/members/list";
    }


    // 상세 (숫자만 매칭)
    @GetMapping("/{userId:\\d+}")
    public String detail(@PathVariable Long userId, Model model) {
        MemberResponseDto member = memberService.findMemberById(userId);
        model.addAttribute("member", member);
        return "admin/members/detail";
    }

    // 활성/비활성 토글 (숫자만 매칭)
    @PostMapping("/{userId:\\d+}/toggle-active")
    public String toggleActive(@PathVariable Long userId, RedirectAttributes redirectAttributes) {
        MemberResponseDto member = memberService.findMemberById(userId);
        Boolean newStatus = !member.isActive();
        memberService.updateMemberActiveStatus(userId, newStatus);

        String statusText = newStatus ? "활성화" : "비활성화";
        redirectAttributes.addFlashAttribute("message", "멤버 '" + member.name() + "' " + statusText + " 완료");
        return "redirect:/admin/members";
    }

    // 소프트 삭제 (숫자만 매칭)
    @PostMapping("/{userId:\\d+}/delete")
    public String delete(@PathVariable Long userId, RedirectAttributes redirectAttributes) {
        MemberResponseDto member = memberService.findMemberById(userId);
        memberService.deleteMember(userId);

        redirectAttributes.addFlashAttribute("message", "멤버 '" + member.name() + "' 삭제 완료");
        return "redirect:/admin/members";
    }
}
