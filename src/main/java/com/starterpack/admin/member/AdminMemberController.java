package com.starterpack.admin.member;

import com.starterpack.member.dto.MemberResponseDto;
import com.starterpack.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/members")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMemberController {

    private final MemberService memberService;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("members", memberService.findAllMembers());
        return "admin/members/list";
    }

    @PostMapping("/{userId}/toggle-active")
    public String toggleActive(@PathVariable Long userId, RedirectAttributes redirectAttributes) {
        MemberResponseDto member = memberService.findMemberById(userId);
        boolean newStatus = !member.isActive();
        memberService.updateMemberActiveStatus(userId, newStatus);

        redirectAttributes.addFlashAttribute("message",
                "회원 " + userId + "번을 " + (newStatus ? "활성" : "비활성") + "으로 바꿨습니다.");
        return "redirect:/admin/members";
    }
}
