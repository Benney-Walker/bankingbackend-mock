package com.bynexlabs.bankingbackendmock.config;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.controller.CompanyDevicesController;
import com.bynexlabs.bankingbackendmock.security.ErrorBodyFactory;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;

/**
 * While the credit union is suspended, every request gets 403 SERVICE_SUSPENDED, sign-in included,
 * exactly as bankingbackend's filter of the same name. Besides bankingbackend's exceptions (the
 * status command and health), the mock also leaves out its fake company backend and its /mock
 * control endpoints, which stand for other servers.
 * Built in SecurityConfig, not a bean, so it isn't also registered as a plain servlet filter.
 */
public class ServiceSuspensionFilter extends OncePerRequestFilter {

    static final String SERVICE_STATUS_PATH = "/api/v1/provisioning/service-status";
    static final String SUSPENDED_MESSAGE = "This credit union's service is suspended. Contact Bynex Labs.";
    private static final String HEALTH_PATH = "/actuator/health";
    private static final String MOCK_CONTROL_PREFIX = "/mock/";

    private final ServiceStatusMockService serviceStatusService;
    private final ErrorBodyFactory errorBodyFactory;

    public ServiceSuspensionFilter(ServiceStatusMockService serviceStatusService, ErrorBodyFactory errorBodyFactory) {
        this.serviceStatusService = serviceStatusService;
        this.errorBodyFactory = errorBodyFactory;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean statusCommand = HttpMethod.PUT.matches(request.getMethod()) && SERVICE_STATUS_PATH.equals(path);
        boolean healthCheck = path.equals(HEALTH_PATH) || path.startsWith(HEALTH_PATH + "/");
        boolean otherServer = path.startsWith(MOCK_CONTROL_PREFIX)
                || Arrays.asList(CompanyDevicesController.PATHS).contains(path);
        return statusCommand || healthCheck || otherServer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!serviceStatusService.isSuspended()) {
            chain.doFilter(request, response);
            return;
        }
        errorBodyFactory.write(request, response, HttpStatus.FORBIDDEN, SUSPENDED_MESSAGE,
                ErrorCode.SERVICE_SUSPENDED);
    }
}
