package kz.mezun.membership;

import java.util.UUID;
import kz.mezun.organization.GenerationInfo;

public record MembershipInfo(
    UUID id,
    UUID userId,
    MembershipStatus status,
    GenerationInfo generation,
    String className,
    String mezunId,
    String rejectionReason) {}
