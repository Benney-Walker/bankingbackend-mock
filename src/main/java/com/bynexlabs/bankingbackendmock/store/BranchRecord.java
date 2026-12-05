package com.bynexlabs.bankingbackendmock.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/** A branch held in memory (bankingbackend's branch_table). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BranchRecord {

    private UUID id;
    private String name;
    private String location;
    private boolean main;
    private LocalDateTime createdAt;
}
