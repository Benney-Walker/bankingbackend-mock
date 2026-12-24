package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.constant.GL_Category;

/** One postable account of bankingbackend's working chart (V33, plus 2030 from V39). */
public record GlAccount(String code, String name, GL_Category category) {

    /** Assets and expenses grow on the debit side; the rest on the credit side. */
    public boolean debitNormal() {
        return category == GL_Category.ASSET || category == GL_Category.EXPENSE;
    }
}
