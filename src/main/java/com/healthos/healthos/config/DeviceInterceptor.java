package com.healthos.healthos.config;

import com.healthos.healthos.service.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class DeviceInterceptor implements HandlerInterceptor {

    private final CurrentUserService currentUserService;

    public DeviceInterceptor(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (CorsUtils.isPreFlightRequest(request)) {
            return true; // the browser asks first, and never sends the key when it does
        }
        currentUserService.bind(new ServletWebRequest(request), request.getHeader(CurrentUserService.DEVICE_HEADER),
                "GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()));
        return true;
    }
}
