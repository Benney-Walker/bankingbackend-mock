package com.bynexlabs.bankingbackendmock.store;

/** The situations seeded members are in, each one useful for testing a different answer. */
public enum MemberSeedKind {
    /** Active, first deposit made: collectors and the office can take money. */
    FUNDED,
    /** Active but no first deposit yet: a collector payment gets 409 "first deposit must be made at the office". */
    NO_FIRST_DEPOSIT,
    /** Active, savings account frozen: payments to it get 409 "is not active". */
    FROZEN_SAVINGS,
    /** Pending, KYC waiting for manual review: an administrator can approve it. */
    PENDING_REVIEW,
    /** Pending, KYC rejected: the registering staff member can upload again. */
    PENDING_REJECTED,
    /** Pending, no KYC uploaded yet. */
    PENDING_NO_KYC
}
