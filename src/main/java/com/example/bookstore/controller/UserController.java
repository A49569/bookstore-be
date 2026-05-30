package com.example.bookstore.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.bookstore.dto.ApiResponse;
import com.example.bookstore.dto.UserProfileDTO;
import com.example.bookstore.model.User;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.security.UserDetailsImpl;
import com.example.bookstore.service.UserService;
import com.example.bookstore.service.VipDiscountService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final OrderRepository orderRepository;
    private final VipDiscountService vipDiscountService;

    public UserController(UserService userService,
                          OrderRepository orderRepository,
                          VipDiscountService vipDiscountService) {
        this.userService = userService;
        this.orderRepository = orderRepository;
        this.vipDiscountService = vipDiscountService;
    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse> getProfile(Authentication authentication) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        User user = userService.getUserById(userDetails.getUser().getUserId());

        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        UserProfileDTO profileDTO = new UserProfileDTO();
        profileDTO.setFullName(user.getFullName());
        profileDTO.setEmail(user.getEmail());
        profileDTO.setPhoneNumber(user.getPhoneNumber());
        profileDTO.setAddress(user.getAddress());

        return ResponseEntity.ok(new ApiResponse(true, "Lấy thông tin profile thành công", profileDTO));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse> updateProfile(
            Authentication authentication,
            @RequestBody UserProfileDTO profileDTO) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

        if (profileDTO.getCurrentPassword() != null && profileDTO.getNewPassword() != null) {
            boolean passwordChanged = userService.changePassword(
                userDetails.getUser().getUserId(),
                profileDTO.getCurrentPassword(),
                profileDTO.getNewPassword()
            );

            if (!passwordChanged) {
                return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, "Mật khẩu hiện tại không đúng"));
            }
        }

        User updatedUser = userService.updateProfile(userDetails.getUser().getUserId(), profileDTO);
        if (updatedUser == null) {
            return ResponseEntity.notFound().build();
        }

        UserProfileDTO updatedProfile = new UserProfileDTO();
        updatedProfile.setFullName(updatedUser.getFullName());
        updatedProfile.setEmail(updatedUser.getEmail());
        updatedProfile.setPhoneNumber(updatedUser.getPhoneNumber());
        updatedProfile.setAddress(updatedUser.getAddress());

        return ResponseEntity.ok(new ApiResponse(true, "Cập nhật profile thành công", updatedProfile));
    }

    /**
     * Returns the user's VIP status and progress toward the next tier.
     * Used by the frontend to render the progress bar.
     *
     * Response shape:
     * {
     *   "currentRole":     "VIP1",
     *   "totalSpend":      2_400_000,
     *   "currentTier":     1_000_000,   // lower bound of current tier
     *   "nextTier":        5_000_000,   // spend needed for next tier
     *   "nextRole":        "VIP2",
     *   "progressPercent": 35,          // (spend - currentTier) / (nextTier - currentTier) * 100
     *   "isMaxTier":       false
     * }
     */
    @GetMapping("/vip-status")
    public ResponseEntity<ApiResponse> getVipStatus(Authentication authentication) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        User user = userService.getUserById(userDetails.getUser().getUserId());

        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        String currentRole = user.getRole();
        long totalSpend    = orderRepository.sumCommittedTotalByUser(user);

        long currentTier = vipDiscountService.currentThreshold(currentRole);
        long nextTier    = vipDiscountService.nextThreshold(currentRole);
        boolean isMaxTier = "VIP3".equalsIgnoreCase(currentRole);

        int progressPercent;
        String nextRole;
        if (isMaxTier) {
            progressPercent = 100;
            nextRole = "VIP3";
        } else {
            long range    = nextTier - currentTier;
            long progress = Math.min(totalSpend - currentTier, range);
            progressPercent = range > 0 ? (int) (progress * 100 / range) : 0;
            nextRole = switch (currentRole == null ? "" : currentRole.toUpperCase()) {
                case "VIP2" -> "VIP3";
                case "VIP1" -> "VIP2";
                default     -> "VIP1";
            };
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentRole",     currentRole);
        data.put("totalSpend",      totalSpend);
        data.put("currentTier",     currentTier);
        data.put("nextTier",        nextTier);
        data.put("nextRole",        nextRole);
        data.put("progressPercent", Math.max(0, progressPercent));
        data.put("isMaxTier",       isMaxTier);
        data.put("discountPercent", vipDiscountService.getDiscountPercent(currentRole));

        return ResponseEntity.ok(new ApiResponse(true, "Lấy trạng thái VIP thành công", data));
    }
}
