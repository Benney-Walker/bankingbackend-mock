package com.bynexlabs.bankingbackendmock.config;

import com.bynexlabs.bankingbackendmock.exception.ErrorCodes;
import com.bynexlabs.bankingbackendmock.security.JsonErrorWriter;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * While the credit union is suspended, every request gets 403 SERVICE_SUSPENDED, sign-in included
 * ("Company Backend doc" 4.2.5), exactly as bankingbackend's filter of the same name. Besides
 * bankingbackend's exceptions (the status command and health), the mock also leaves out its
 * fake company backend and its /mock control endpoints, which stand for other servers.
 * Built in SecurityConfig, not a bean, so it isn't also registered as a plain servlet filter.
 */
public class ServiceSuspensionFilter extends OncePerRequestFilter {

    static final String SERVICE_STATUS_PATH = "/api/provisioning/v1/service-status";
    static final String SUSPENDED_MESSAGE = "This credit union's service is suspended. Contact Bynex Labs.";
    private static final String HEALTH_PATH = "/actuator/health";
    private static final String COMPANY_PROVISIONING_PREFIX = "/api/v1/provisioning/";
    private static final String MOCK_CONTROL_PREFIX = "/mock/";
    private static final int FORBIDDEN = 403;

    private final ServiceStatusMockService serviceStatusService;
    private final JsonErrorWriter errorWriter;

    public ServiceSuspensionFilter(ServiceStatusMockService serviceStatusService, JsonErrorWriter errorWriter) {
        this.serviceStatusService = serviceStatusService;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean statusCommand = HttpMethod.PUT.matches(request.getMethod()) && SERVICE_STATUS_PATH.equals(path);
        boolean healthCheck = path.equals(HEALTH_PATH) || path.startsWith(HEALTH_PATH + "/");
        boolean otherServer = path.startsWith(COMPANY_PROVISIONING_PREFIX) || path.startsWith(MOCK_CONTROL_PREFIX);
        return statusCommand || healthCheck || otherServer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!serviceStatusService.isSuspended()) {
            chain.doFilter(request, response);
            return;
        }
        errorWriter.write(request, response, FORBIDDEN, "Forbidden", SUSPENDED_MESSAGE, ErrorCodes.SERVICE_SUSPENDED);
    }
}
