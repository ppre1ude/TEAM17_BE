package com.starterpack.admin.pack;

import com.starterpack.auth.login.Login;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.dto.PackResponseDto;
import com.starterpack.pack.service.PackService;
import java.util.List;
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
@RequestMapping("/admin/packs")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPackController {

    private final PackService packService;

    @GetMapping
    public String list(Model model) {
        List<PackResponseDto> packs = packService.getPacksForAdmin().stream()
                .map(PackResponseDto::from)
                .toList();

        model.addAttribute("packs", packs);
        return "admin/packs/list";
    }

    /** 내리기. 작성자가 지울 때와 같은 길을 관리자 회원으로 탄다. */
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id,
            RedirectAttributes redirectAttributes,
            @Login Member member) {
        packService.delete(id, member);
        redirectAttributes.addFlashAttribute("message", "팩을 내렸습니다.");
        return "redirect:/admin/packs";
    }
}
