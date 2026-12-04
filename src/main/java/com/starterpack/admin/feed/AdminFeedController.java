package com.starterpack.admin.feed;

import com.starterpack.auth.login.Login;
import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.service.FeedService;
import com.starterpack.member.entity.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/feeds")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminFeedController {

    private final FeedService feedService;

    @GetMapping
    public String list(
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable,
            Model model) {
        Page<Feed> feedPage = feedService.getFeedsForAdmin(pageable);

        model.addAttribute("feeds", feedPage.getContent());
        model.addAttribute("feedPage", feedPage);
        return "admin/feed/list";
    }

    /** 내리기. 작성자가 지울 때와 같은 길을 관리자 회원으로 탄다. */
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id,
            RedirectAttributes redirectAttributes,
            @Login Member member) {
        feedService.deleteFeed(id, member);
        redirectAttributes.addFlashAttribute("message", "후기를 내렸습니다.");
        return "redirect:/admin/feeds";
    }
}
