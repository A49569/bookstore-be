package com.example.bookstore.config;

import com.example.bookstore.service.MaintenanceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Filter chặn API khi hệ thống đang bảo trì.
 * ADMIN và IT vẫn có thể truy cập bình thường.
 * Một số endpoint công khai (check status, login, role) luôn được phép.
 */
@Component
@Order(1)
public class MaintenanceFilter extends OncePerRequestFilter {

    private final MaintenanceService maintenanceService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Các path luôn được phép truy cập kể cả khi bảo trì
     */
    private static final Set<String> ALLOWED_PATHS = Set.of(
        "/api/maintenance/status",
        "/api/auth/login",
        "/api/auth/register",
        "/api/auth/refresh",
        "/api/auth/role",
        "/api/password/forgot",
        "/api/password/reset",
        "/api/password/reset/validate"
    );

    public MaintenanceFilter(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        // Không chặn các request không phải API
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Nếu không ở chế độ bảo trì, cho qua bình thường
        if (!maintenanceService.isMaintenanceMode()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Cho phép các endpoint công khai
        if (ALLOWED_PATHS.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        // Cho phép các endpoint quản lý bảo trì
        if (path.startsWith("/api/maintenance/")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Cho phép ADMIN và IT truy cập mọi thứ kể cả khi bảo trì
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            boolean isPrivileged = auth.getAuthorities().stream().anyMatch(a -> {
                String authority = a.getAuthority();
                return "ROLE_ADMIN".equals(authority) || "ROLE_IT".equals(authority);
            });
            if (isPrivileged) {
                filterChain.doFilter(request, response);
                return;
            }
        }

        // Chặn tất cả các request khác, trả về 503 Service Unavailable
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Map.of(
            "success", false,
            "message", maintenanceService.getMaintenanceMessage(),
            "maintenance", true
        )));
    }
}
