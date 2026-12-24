package com.bynexlabs.bankingbackendmock.constant;

/**
 * The company backend's error codes for the apps' setup calls (BrandSite PR #1, approved by the
 * owner on 2026-12-24). They live in that backend's own ErrorCode enum, not bankingbackend's.
 */
public enum CompanyErrorCode {
    INVALID_SETUP_CODE,
    INVALID_REGISTRATION_TOKEN,
    CREDIT_UNION_INACTIVE,
    DEVICE_ALREADY_TIED,
    INVALID_CONFIG
}
